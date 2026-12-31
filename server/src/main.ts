import { DynamoDBClient } from '@aws-sdk/client-dynamodb';
import { GetParameterCommand, SSMClient } from '@aws-sdk/client-ssm';
import { S3Client } from '@aws-sdk/client-s3';
import { JWT } from 'google-auth-library';
import { awsAccounts, type CheckSignIn, googleSignIn, noSignIn, testSignIn } from './accounts.ts';
import { openAi } from './ai.ts';
import { type App, createApp } from './app.ts';
import { type CheckIntegrity, playIntegrity } from './integrity.ts';
import { dynamoLimits } from './limits.ts';
import { type FindUser, testUser, userFinder } from './pro.ts';
import { dynamoReports } from './reports.ts';

function setting(name: string): string {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`Set ${name}`);
  return value;
}

function count(name: string): number {
  const value = Number(setting(name));
  if (!Number.isInteger(value) || value < 0) throw new Error(`${name} must be a whole number`);
  return value;
}

const parameters = new SSMClient();

async function secret(key: string): Promise<string> {
  const name = `/${setting('KEY_FOLDER')}/${key}`;
  const { Parameter } = await parameters.send(new GetParameterCommand({ Name: name, WithDecryption: true }));
  if (!Parameter?.Value) throw new Error(`Parameter ${name} is empty`);
  return Parameter.Value.trim();
}

/** Calls Google's APIs with the service account that Play Console trusts. */
async function googleClient() {
  const account = JSON.parse(await secret('google-service-account'));
  const google = new JWT({
    email: account.client_email,
    key: account.private_key,
    scopes: ['https://www.googleapis.com/auth/playintegrity', 'https://www.googleapis.com/auth/androidpublisher'],
  });
  return async (url: string, data?: object): Promise<any> =>
    (await google.request({ url, method: data ? 'POST' : 'GET', data })).data;
}

/** Test builds do not come from Google Play, so its checks always fail for them. While they are allowed, only the daily totals protect the AI budget. */
async function playChecks(): Promise<{ checkIntegrity: CheckIntegrity; findUser: FindUser }> {
  if (process.env.ALLOW_TEST_BUILDS === 'true') {
    console.warn('Test builds are allowed, so Google Play checks are off');
    return { checkIntegrity: async () => {}, findUser: testUser };
  }
  const app = setting('ANDROID_PACKAGE');
  const google = await googleClient();
  return {
    checkIntegrity: playIntegrity(app, async (token) => {
      const answer = await google(`https://playintegrity.googleapis.com/v1/${app}:decodeIntegrityToken`, { integrity_token: token });
      return answer.tokenPayloadExternal;
    }),
    findUser: userFinder((token) =>
      google(
        `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${app}/purchases/subscriptionsv2/tokens/${encodeURIComponent(token)}`,
      ),
    ),
  };
}

/** Without a client ID nobody can sign in, and everything else still works. */
function signInCheck(): CheckSignIn {
  const clientId = process.env.GOOGLE_CLIENT_ID?.trim();
  const google = clientId ? googleSignIn(clientId) : undefined;
  return process.env.ALLOW_TEST_BUILDS === 'true' ? testSignIn(google) : (google ?? noSignIn);
}

async function start(): Promise<App> {
  const db = new DynamoDBClient();
  /** The settings of Pro start with PRO_. */
  const totals = (plan: '' | 'PRO_') => ({
    sets: count(`${plan}SETS_PER_DAY`),
    exams: count(`${plan}EXAMS_PER_DAY`),
    replies: count(`${plan}REPLIES_PER_DAY`),
    reports: 1000,
    paths: count(`${plan}PATHS_PER_DAY`),
    tests: count(`${plan}PATHS_PER_DAY`),
    topics: count(`${plan}TOPICS_PER_DAY`),
    extras: count(`${plan}TOPICS_PER_DAY`),
    solves: count(`${plan}TOOLS_PER_DAY`),
    papers: count(`${plan}TOOLS_PER_DAY`),
    gradings: count(`${plan}TOOLS_PER_DAY`),
    podcasts: count(`${plan}TOOLS_PER_DAY`),
    saves: 20_000,
  });
  return createApp({
    ai: openAi({
      apiKey: await secret('openai-api-key'),
      model: setting('OPENAI_MODEL'),
      deepModel: setting('OPENAI_DEEP_MODEL'),
    }),
    accounts: awsAccounts(db, setting('ACCOUNTS_TABLE'), new S3Client(), setting('PROGRESS_BUCKET')),
    checkSignIn: signInCheck(),
    limits: dynamoLimits(db, setting('USAGE_TABLE'), { free: totals(''), pro: totals('PRO_') }),
    saveReport: dynamoReports(db, setting('REPORTS_TABLE')),
    contactEmail: setting('CONTACT_EMAIL'),
    ...(await playChecks()),
  });
}

let app: Promise<App> | undefined;

export const handler: App = async (event) => {
  app ??= start();
  try {
    return await (await app)(event);
  } catch (error) {
    // Starting failed, so the next request tries again.
    app = undefined;
    throw error;
  }
};
