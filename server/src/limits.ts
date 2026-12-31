import { ConditionalCheckFailedException, type DynamoDBClient, GetItemCommand, UpdateItemCommand } from '@aws-sdk/client-dynamodb';
import { UserError } from './errors.ts';

/**
 * `paths` are topic lists, `topics` are lessons the AI writes, and `extras` are short lessons about mistakes.
 * `papers` are written tests and own papers together, `gradings` are the answers to written tests, and `saves` are saves of the progress.
 */
export type Kind = 'sets' | 'replies' | 'exams' | 'reports' | 'paths' | 'tests' | 'topics' | 'extras' | 'solves' | 'papers' | 'gradings' | 'podcasts' | 'saves';

export interface User {
  /** The phone, or the purchase for Pro, so that Pro limits hold across the student's phones. */
  id: string;
  pro: boolean;
  /** The Google account of a free user who signed in. Every use counts for it as well. */
  account?: string;
}

export interface Limits {
  /**
   * Counts one use before it happens, and throws when a limit is reached. The returned function
   * gives it back to the student. The daily total keeps it, because failed work can cost money too.
   */
  reserve(kind: Kind, user: User): Promise<() => Promise<void>>;
  /** Adds the replies earned with a rewarded ad. Works once a day and ten times a month for each phone. */
  addBonusReplies(user: User): Promise<void>;
  /** What a phone has used so far also counts for the account that signs in on it. */
  link(phone: string, account: string): Promise<void>;
}

/** Most uses by all phones together in one day. They cap the AI bill. Free and Pro have their own, so free users never stop someone who pays. */
export type DailyTotals = Record<'free' | 'pro', Record<Kind, number>>;

const FREE: Record<Kind, number> = { sets: 3, replies: 10, exams: 1, reports: 60, paths: 2, tests: 0, topics: 2, extras: 0, solves: 5, papers: 2, gradings: 4, podcasts: 1, saves: 1500 };
const PRO: Record<Kind, number> = { sets: 20, replies: 200, exams: 20, reports: 60, paths: 10, tests: 10, topics: 30, extras: 30, solves: 100, papers: 40, gradings: 80, podcasts: 20, saves: 1500 };
const NAMES: Record<Kind, string> = {
  sets: 'study sets',
  replies: 'tutor replies',
  exams: 'practice exams',
  reports: 'reports',
  paths: 'topic lists',
  tests: 'start tests',
  topics: 'AI lessons',
  extras: 'extra lessons',
  solves: 'solved questions',
  papers: 'written tests',
  gradings: 'graded tests',
  podcasts: 'podcasts',
  saves: 'saves',
};
/** What free users get once and not each month, with the name of one. The app gives a topic list and a lesson to each of the two free subjects. */
const SAMPLES: Partial<Record<Kind, string>> = { exams: 'practice exam', paths: 'topic list', topics: 'AI lesson', podcasts: 'podcast' };
export const BONUS_REPLIES = 5;
/** Rewarded ads that count in one month. */
const BONUSES_A_MONTH = 10;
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

  /** Sets a count, unless it is higher already. */
  async function raise(id: string, used: string, expiresAt: number): Promise<void> {
    try {
      await db.send(
        new UpdateItemCommand({
          TableName: table,
          Key: { id: { S: id } },
          UpdateExpression: 'SET used = :used, expiresAt = :expiresAt',
          ConditionExpression: 'attribute_not_exists(used) OR used < :used',
          ExpressionAttributeValues: { ':used': { N: used }, ':expiresAt': { N: String(expiresAt) } },
        }),
      );
    } catch (error) {
      if (!(error instanceof ConditionalCheckFailedException)) throw error;
    }
  }

  const owners = (user: User) => (user.account ? [user.id, user.account] : [user.id]);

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
      const all = owners(user).map((id) => `${name}_${kind}_${id}`);
      const limit = (user.pro ? PRO : FREE)[kind];

      if (limit === 0) throw new UserError(403, `Pro includes ${NAMES[kind]}.`);
      const counted: string[] = [];
      const giveBack = async () => {
        for (const own of counted) await add(own, -1, limit, seconds);
      };
      for (const own of all) {
        if (await add(own, 1, limit, seconds)) {
          counted.push(own);
          continue;
        }
        await giveBack();
        if (!nextMonth) throw new UserError(429, `You have used your free ${SAMPLES[kind]}${limit > 1 ? 's' : ''}. Pro includes ${PRO[kind]} a month.`);
        const reset = nextMonth.toLocaleDateString('en-US', { month: 'long', day: 'numeric', timeZone: 'UTC' });
        throw new UserError(429, `You have used all ${limit} ${NAMES[kind]} for this month. You get more on ${reset}.`);
      }
      const day = now().toISOString().slice(0, 10);
      const plan = user.pro ? 'pro' : 'free';
      if (!(await add(`${day}_total_${plan}_${kind}`, 1, totals[plan][kind], seconds))) {
        await giveBack();
        throw new UserError(429, 'Learnstead is very busy today. Please try again tomorrow.');
      }
      return giveBack;
    },

    async addBonusReplies(user) {
      const { name, expiresAt } = period('replies', user);
      const day = now().toISOString().slice(0, 10);
      const counted: string[] = [];
      for (const id of owners(user)) {
        for (const [own, limit, message] of [
          [`${day}_bonus_${id}`, 1, 'You can get extra replies once a day. Try again tomorrow.'],
          [`${name}_bonuses_${id}`, BONUSES_A_MONTH, 'You have used all extra replies for this month.'],
        ] as const) {
          if (await add(own, 1, limit, expiresAt)) {
            counted.push(own);
            continue;
          }
          for (const done of counted) await add(done, -1, limit, expiresAt);
          throw new UserError(429, message);
        }
      }
      // The count goes down, which leaves room for more replies.
      for (const id of owners(user)) await add(`${name}_replies_${id}`, -BONUS_REPLIES, 0, expiresAt);
    },

    async link(phone, account) {
      const free = { id: phone, pro: false };
      const kinds = (Object.keys(FREE) as Kind[]).filter((kind) => FREE[kind] > 0 && kind !== 'saves' && kind !== 'reports');
      await Promise.all(
        kinds.map(async (kind) => {
          const { name, expiresAt } = period(kind, free);
          const { Item } = await db.send(new GetItemCommand({ TableName: table, Key: { id: { S: `${name}_${kind}_${phone}` } } }));
          if (Item?.used?.N) await raise(`${name}_${kind}_${account}`, Item.used.N, Math.floor(expiresAt));
        }),
      );
    },
  };
}
