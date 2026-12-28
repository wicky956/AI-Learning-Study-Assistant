import { ConditionalCheckFailedException, type DynamoDBClient, UpdateItemCommand } from '@aws-sdk/client-dynamodb';
import { UserError } from './errors.ts';

export interface Limits {
  /**
   * Counts one set before it is made, and throws when a limit is reached. The returned function
   * gives the set back to the student. The daily total keeps it, because a failed set can cost money too.
   */
  reserve(deviceId: string): Promise<() => Promise<void>>;
}

export function dynamoLimits(
  db: DynamoDBClient,
  table: string,
  setsPerMonth: number,
  setsPerDayInTotal: number,
  now: () => Date = () => new Date(),
): Limits {
  /** Adds one in a single step, so requests at the same moment cannot pass the limit together. */
  async function addOne(id: string, limit: number, expiresAt: number): Promise<boolean> {
    if (limit === 0) return false;
    try {
      await db.send(
        new UpdateItemCommand({
          TableName: table,
          Key: { id: { S: id } },
          UpdateExpression: 'ADD madeSets :one SET expiresAt = :expiresAt',
          ConditionExpression: 'attribute_not_exists(madeSets) OR madeSets < :limit',
          ExpressionAttributeValues: {
            ':one': { N: '1' },
            ':limit': { N: String(limit) },
            ':expiresAt': { N: String(expiresAt) },
          },
        }),
      );
      return true;
    } catch (error) {
      if (error instanceof ConditionalCheckFailedException) return false;
      throw error;
    }
  }

  async function giveBack(id: string) {
    await db.send(
      new UpdateItemCommand({
        TableName: table,
        Key: { id: { S: id } },
        UpdateExpression: 'ADD madeSets :minusOne',
        ExpressionAttributeValues: { ':minusOne': { N: '-1' } },
      }),
    );
  }

  return {
    async reserve(deviceId) {
      const today = now();
      const nextMonth = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth() + 1, 1));
      // DynamoDB deletes old counts after this time, in seconds.
      const expiresAt = nextMonth.getTime() / 1000 + 7 * 86_400;
      const device = `${today.toISOString().slice(0, 7)}_${deviceId}`;
      const total = `${today.toISOString().slice(0, 10)}_total`;

      if (!(await addOne(device, setsPerMonth, expiresAt))) {
        const reset = nextMonth.toLocaleDateString('en-US', { month: 'long', day: 'numeric', timeZone: 'UTC' });
        throw new UserError(
          429,
          `You have made all ${setsPerMonth} study sets for this month. You can make more from ${reset}. Your existing sets still work.`,
        );
      }
      if (!(await addOne(total, setsPerDayInTotal, expiresAt))) {
        await giveBack(device);
        throw new UserError(429, 'Too many study sets were made today. Please try again tomorrow.');
      }
      return () => giveBack(device);
    },
  };
}
