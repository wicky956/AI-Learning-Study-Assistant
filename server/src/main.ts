import { DynamoDBClient } from '@aws-sdk/client-dynamodb';
import { GetParameterCommand, SSMClient } from '@aws-sdk/client-ssm';
import { JWT } from 'google-auth-library';
import { openAi } from './ai.ts';
import { type App, createApp } from './app.ts';
import { type CheckIntegrity, playIntegrity } from './integrity.ts';
import { dynamoLimits } from './limits.ts';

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

async function secret(name: string): Promise<string> {
  const { Parameter } = await parameters.send(new GetParameterCommand({ Name: name, WithDecryption: true }));
  if (!Parameter?.Value) throw new Error(`Parameter ${name} is empty`);
  return Parameter.Value.trim();
}

async function integrityCheck(): Promise<CheckIntegrity> {
  // Test builds do not come from Google Play and always fail the check. While it is off,
  // SETS_PER_DAY_TOTAL is the only thing that protects the AI budget.
  if (process.env.INTEGRITY_CHECK === 'off') {
    console.warn('The Play Integrity check is off');
    return async () => {};
  }
  const packageName = setting('ANDROID_PACKAGE');
  const account = JSON.parse(await secret('/exampace/google-service-account'));
  const google = new JWT({
    email: account.client_email,
    key: account.private_key,
    scopes: ['https://www.googleapis.com/auth/playintegrity'],
  });
  return playIntegrity(packageName, async (token) => {
    const response = await google.request<{ tokenPayloadExternal: unknown }>({
      url: `https://playintegrity.googleapis.com/v1/${packageName}:decodeIntegrityToken`,
      method: 'POST',
      data: { integrity_token: token },
    });
    return response.data.tokenPayloadExternal;
  });
}

async function start(): Promise<App> {
  return createApp({
    makeMaterial: openAi(await secret('/exampace/openai-api-key'), setting('OPENAI_MODEL')),
    limits: dynamoLimits(new DynamoDBClient(), setting('USAGE_TABLE'), count('SETS_PER_MONTH'), count('SETS_PER_DAY_TOTAL')),
    checkIntegrity: await integrityCheck(),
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
