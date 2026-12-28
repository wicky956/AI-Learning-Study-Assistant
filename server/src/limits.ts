import { FieldValue, Firestore, Timestamp } from '@google-cloud/firestore';
import { UserError } from './errors.ts';

export interface Limits {
  /**
   * Counts one set before it is made, and throws when a limit is reached. The returned function
   * gives the set back to the student. The daily total keeps it, because a failed set can cost money too.
   */
  reserve(deviceId: string): Promise<() => Promise<void>>;
}

export function firestoreLimits(
  db: Firestore,
  setsPerMonth: number,
  setsPerDayInTotal: number,
  now: () => Date = () => new Date(),
): Limits {
  const usage = db.collection('usage');
  return {
    async reserve(deviceId) {
      const today = now();
      const month = today.toISOString().slice(0, 7);
      const nextMonth = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth() + 1, 1));
      const device = usage.doc(`${month}_${deviceId}`);
      // Every set updates this one document, which Firestore handles up to about one set a second.
      const total = usage.doc(`${today.toISOString().slice(0, 10)}_total`);
      // A Firestore TTL policy on expiresAt deletes old counts.
      const expiresAt = Timestamp.fromMillis(nextMonth.getTime() + 7 * 86_400_000);

      await db.runTransaction(async (transaction) => {
        const [made, madeInTotal] = (await transaction.getAll(device, total)).map((doc) => (doc.get('sets') as number) ?? 0);
        if (made >= setsPerMonth) {
          const reset = nextMonth.toLocaleDateString('en-US', { month: 'long', day: 'numeric', timeZone: 'UTC' });
          throw new UserError(
            429,
            `You have made all ${setsPerMonth} study sets for this month. You can make more from ${reset}. Your existing sets still work.`,
          );
        }
        if (madeInTotal >= setsPerDayInTotal) {
          throw new UserError(429, 'Too many study sets were made today. Please try again tomorrow.');
        }
        transaction.set(device, { sets: made + 1, expiresAt });
        transaction.set(total, { sets: madeInTotal + 1, expiresAt });
      });
      return async () => {
        await device.update({ sets: FieldValue.increment(-1) });
      };
    },
  };
}
