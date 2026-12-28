import { randomUUID } from 'node:crypto';
import { type DynamoDBClient, PutItemCommand } from '@aws-sdk/client-dynamodb';
import type { Report } from './requests.ts';

export type SaveReport = (report: Report) => Promise<void>;

const KEEP_SECONDS = 365 * 86_400;

/** Keeps a report for 12 months, without anything that names the student or the phone. */
export function dynamoReports(db: DynamoDBClient, table: string): SaveReport {
  return async ({ kind, text, sourcePage }) => {
    const now = new Date();
    await db.send(
      new PutItemCommand({
        TableName: table,
        Item: {
          id: { S: randomUUID() },
          day: { S: now.toISOString().slice(0, 10) },
          kind: { S: kind },
          text: { S: text },
          ...(sourcePage && { sourcePage: { N: String(sourcePage) } }),
          expiresAt: { N: String(Math.floor(now.getTime() / 1000) + KEEP_SECONDS) },
        },
      }),
    );
  };
}
