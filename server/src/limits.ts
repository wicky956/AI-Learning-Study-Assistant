import { ConditionalCheckFailedException, type DynamoDBClient, UpdateItemCommand } from '@aws-sdk/client-dynamodb';
import { UserError } from './errors.ts';

/** `paths` are topic lists, `topics` are lessons the AI writes, and `extras` are short lessons about mistakes. */
export type Kind = 'sets' | 'replies' | 'exams' | 'reports' | 'paths' | 'tests' | 'topics' | 'extras';

export interface User {
  /** The phone, or the purchase for Pro, so that Pro limits hold across the student's phones. */
  id: string;
  pro: boolean;
}

export interface Limits {
  /**
   * Counts one use before it happens, and throws when a limit is reached. The returned function
   * gives it back to the student. The daily total keeps it, because failed work can cost money too.
   */
  reserve(kind: Kind, user: User): Promise<() => Promise<void>>;
  /** Adds the replies earned with a rewarded ad. Works once a day for each phone. */
  addBonusReplies(user: User): Promise<void>;
}

/** Most uses by all phones together in one day. They cap the AI bill. */
export type DailyTotals = Record<Kind, number>;

const FREE: Record<Kind, number> = { sets: 3, replies: 10, exams: 1, reports: 60, paths: 2, tests: 0, topics: 1, extras: 0 };
const PRO: Record<Kind, number> = { sets: 20, replies: 200, exams: 20, reports: 60, paths: 10, tests: 10, topics: 30, extras: 30 };
const NAMES: Record<Kind, string> = {
  sets: 'study sets',
  replies: 'tutor replies',
  exams: 'practice exams',
  reports: 'reports',
  paths: 'topic lists',
  tests: 'start tests',
  topics: 'AI lessons',
  extras: 'extra lessons',
};
/** What free users get once and not each month, with the name of one. */
const SAMPLES: Partial<Record<Kind, string>> = { exams: 'practice exam', paths: 'topic list', topics: 'AI lesson' };
export const BONUS_REPLIES = 5;
const DAY_SECONDS = 86_400;

export function dynamoLimits(db: DynamoDBClient, table: string, totals: DailyTotals, now: () => Date = () => new Date()): Limits {
  /** Adds an amount in a single step, so requests at the same moment cannot pass the limit together. */
  async function add(id: string, amount: number, limit: number, expiresAt: number): Promise<boolean> {
    try {
      await db.send(
        new UpdateItemCommand({
          TableName: table,
          Key: { id: { S: id } },
          UpdateExpression: 'SET used = if_not_exists(used, :zero) + :amount, expiresAt = :expiresAt',
          ConditionExpression: amount > 0 ? '(attribute_not_exists(used) AND :zero < :limit) OR used < :limit' : undefined,
          ExpressionAttributeValues: {
            ':zero': { N: '0' },
            ':amount': { N: String(amount) },
            ':expiresAt': { N: String(expiresAt) },
            ...(amount > 0 && { ':limit': { N: String(limit) } }),
          },
        }),
      );
      return true;
    } catch (error) {
      if (error instanceof ConditionalCheckFailedException) return false;
      throw error;
    }
  }

  function period(kind: Kind, user: User) {
    const today = now();
    if (SAMPLES[kind] && !user.pro) return { name: 'sample', expiresAt: today.getTime() / 1000 + 400 * DAY_SECONDS };
    const nextMonth = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth() + 1, 1));
    return { name: today.toISOString().slice(0, 7), expiresAt: nextMonth.getTime() / 1000 + 7 * DAY_SECONDS, nextMonth };
  }

  return {
    async reserve(kind, user) {
      const { name, expiresAt, nextMonth } = period(kind, user);
      const seconds = Math.floor(expiresAt);
      const own = `${name}_${kind}_${user.id}`;
      const limit = (user.pro ? PRO : FREE)[kind];

      if (limit === 0) throw new UserError(403, `Pro includes ${NAMES[kind]}.`);
      if (!(await add(own, 1, limit, seconds))) {
        if (!nextMonth) throw new UserError(429, `You have used your free ${SAMPLES[kind]}${limit > 1 ? 's' : ''}. Pro includes ${PRO[kind]} a month.`);
        const reset = nextMonth.toLocaleDateString('en-US', { month: 'long', day: 'numeric', timeZone: 'UTC' });
        throw new UserError(429, `You have used all ${limit} ${NAMES[kind]} for this month. You get more on ${reset}.`);
      }
      const giveBack = async () => void (await add(own, -1, limit, seconds));
      const day = now().toISOString().slice(0, 10);
      if (!(await add(`${day}_total_${kind}`, 1, totals[kind], seconds))) {
        await giveBack();
        throw new UserError(429, 'Learnstead is very busy today. Please try again tomorrow.');
      }
      return giveBack;
    },

    async addBonusReplies(user) {
      const { name, expiresAt } = period('replies', user);
      const day = now().toISOString().slice(0, 10);
      if (!(await add(`${day}_bonus_${user.id}`, 1, 1, expiresAt))) {
        throw new UserError(429, 'You can get extra replies once a day. Try again tomorrow.');
      }
      // The count goes down, which leaves room for more replies.
      await add(`${name}_replies_${user.id}`, -BONUS_REPLIES, 0, expiresAt);
    },
  };
}
