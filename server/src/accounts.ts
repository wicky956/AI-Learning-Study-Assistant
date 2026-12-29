import { createHash, randomBytes } from 'node:crypto';
import { DeleteItemCommand, type DynamoDBClient, GetItemCommand, UpdateItemCommand } from '@aws-sdk/client-dynamodb';
import { DeleteObjectCommand, GetObjectCommand, HeadObjectCommand, PutObjectCommand, type S3Client } from '@aws-sdk/client-s3';
import { OAuth2Client } from 'google-auth-library';
import { UserError } from './errors.ts';

/** Who signed in, as Google says. */
export interface Identity {
  id: string;
  email: string;
}

/** Throws unless Google made this token for our app, and for this phone. */
export type CheckSignIn = (idToken: string, deviceId: string) => Promise<Identity>;

/** The saved progress of one account. The server keeps it as it comes and never reads it. */
export interface Progress {
  data: string;
  /** Changes with every save, so that a phone notices a save from another phone. */
  revision: string;
}

/**
 * A session is the account's code, a dot and a secret. Only a hash of the secret is stored, together
 * with the account, so deleting the account ends its sessions on every phone.
 */
export interface Accounts {
  signIn(identity: Identity): Promise<{ account: string; session: string; saved?: { revision: string; savedAt: string } }>;
  /** The account of a session, or undefined when the session has ended. */
  find(session: string): Promise<string | undefined>;
  /** Replaces the save with revision `base`, or anything when `replace` is set. Returns undefined when another phone saved in between. */
  save(account: string, data: string, base: string | undefined, replace: boolean): Promise<string | undefined>;
  load(account: string): Promise<Progress | undefined>;
  signOut(session: string): Promise<void>;
  remove(account: string): Promise<void>;
}

const NOT_SIGNED_IN = "Google couldn't confirm your account. Please try again.";
/** Also in template.yaml, where the saved files expire. */
const KEEP_SECONDS = 730 * 86_400;

const sha256 = (text: string) => createHash('sha256').update(text).digest('hex');

export function googleSignIn(clientId: string): CheckSignIn {
  const google = new OAuth2Client();
  return async (idToken, deviceId) => {
    let person;
    try {
      person = (await google.verifyIdToken({ idToken, audience: clientId })).getPayload();
    } catch (error) {
      console.warn('Sign-in refused', error instanceof Error ? error.message.slice(0, 80) : '');
      throw new UserError(401, NOT_SIGNED_IN);
    }
    if (!person?.sub || person.nonce !== deviceId) throw new UserError(401, NOT_SIGNED_IN);
    return { id: person.sub, email: person.email ?? '' };
  };
}

/** For test builds: "test-" and a name is an account. Real Google accounts work too, once there is a client ID. */
export function testSignIn(google: CheckSignIn | undefined): CheckSignIn {
  return async (idToken, deviceId) => {
    if (/^test-[a-z0-9]{1,30}$/.test(idToken)) return { id: idToken, email: `${idToken}@example.com` };
    if (!google) throw new UserError(401, NOT_SIGNED_IN);
    return google(idToken, deviceId);
  };
}

export const noSignIn: CheckSignIn = async () => {
  throw new UserError(503, "Saving progress isn't ready yet. Please try again later.");
};

export function awsAccounts(db: DynamoDBClient, table: string, files: S3Client, bucket: string): Accounts {
  const expiresAt = () => ({ N: String(Math.floor(Date.now() / 1000) + KEEP_SECONDS) });
  const file = (account: string) => ({ Bucket: bucket, Key: account });
  const status = (error: any): number | undefined => error?.$metadata?.httpStatusCode;

  function split(session: string) {
    const [, account, secret] = /^([0-9a-f]{64})\.([\w-]{43})$/.exec(session) ?? [];
    return account && secret ? { account, hash: sha256(secret) } : undefined;
  }

  async function saved(account: string) {
    try {
      const head = await files.send(new HeadObjectCommand(file(account)));
      return { revision: head.ETag!, savedAt: head.LastModified!.toISOString() };
    } catch (error) {
      if (status(error) === 404) return undefined;
      throw error;
    }
  }

  async function put(account: string, data: string, condition: { IfMatch?: string; IfNoneMatch?: string }): Promise<string> {
    const answer = await files.send(new PutObjectCommand({ ...file(account), Body: data, ContentType: 'text/plain', ...condition }));
    return answer.ETag!;
  }

  return {
    async signIn({ id, email }) {
      const account = sha256(`learnstead-account:${id}`);
      const secret = randomBytes(32).toString('base64url');
      await db.send(
        new UpdateItemCommand({
          TableName: table,
          Key: { id: { S: account } },
          // The coded email address is only for delete-account.sh, when someone asks for it by email.
          UpdateExpression: 'SET email = :email, expiresAt = :expiresAt ADD sessions :session',
          ExpressionAttributeValues: {
            ':email': { S: sha256(email.trim().toLowerCase()) },
            ':expiresAt': expiresAt(),
            ':session': { SS: [sha256(secret)] },
          },
        }),
      );
      return { account, session: `${account}.${secret}`, saved: await saved(account) };
    },

    async find(session) {
      const parts = split(session);
      if (!parts) return undefined;
      const { Item } = await db.send(new GetItemCommand({ TableName: table, Key: { id: { S: parts.account } }, ConsistentRead: true }));
      return Item?.sessions?.SS?.includes(parts.hash) ? parts.account : undefined;
    },

    async save(account, data, base, replace) {
      let revision: string;
      try {
        revision = await put(account, data, replace ? {} : base ? { IfMatch: base } : { IfNoneMatch: '*' });
      } catch (error) {
        if (status(error) === 412 || status(error) === 409) return undefined;
        // The old save is gone, so there is nothing that this one could overwrite.
        if (status(error) !== 404) throw error;
        revision = await put(account, data, {});
      }
      await db.send(
        new UpdateItemCommand({
          TableName: table,
          Key: { id: { S: account } },
          UpdateExpression: 'SET expiresAt = :expiresAt',
          ConditionExpression: 'attribute_exists(id)',
          ExpressionAttributeValues: { ':expiresAt': expiresAt() },
        }),
      );
      return revision;
    },

    async load(account) {
      try {
        const answer = await files.send(new GetObjectCommand(file(account)));
        return { data: await answer.Body!.transformToString(), revision: answer.ETag! };
      } catch (error) {
        if (status(error) === 404) return undefined;
        throw error;
      }
    },

    async signOut(session) {
      const parts = split(session);
      if (!parts) return;
      await db.send(
        new UpdateItemCommand({
          TableName: table,
          Key: { id: { S: parts.account } },
          UpdateExpression: 'DELETE sessions :session',
          ConditionExpression: 'attribute_exists(id)',
          ExpressionAttributeValues: { ':session': { SS: [parts.hash] } },
        }),
      ).catch((error) => {
        if (error?.name !== 'ConditionalCheckFailedException') throw error;
      });
    },

    async remove(account) {
      // The sessions end first, so that no other phone can save again.
      await db.send(new DeleteItemCommand({ TableName: table, Key: { id: { S: account } } }));
      await files.send(new DeleteObjectCommand(file(account)));
    },
  };
}
