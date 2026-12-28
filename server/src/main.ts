import { Firestore } from '@google-cloud/firestore';
import { GoogleAuth } from 'google-auth-library';
import { openAi } from './ai.ts';
import { createApp } from './app.ts';
import { playIntegrity, type CheckIntegrity } from './integrity.ts';
import { firestoreLimits } from './limits.ts';

function setting(name: string, fallback?: string): string {
  const value = process.env[name]?.trim() || fallback;
  if (!value) throw new Error(`Set ${name}`);
  return value;
}

function count(name: string, fallback: string): number {
  const value = Number(setting(name, fallback));
  if (!Number.isInteger(value) || value < 0) throw new Error(`${name} must be a whole number`);
  return value;
}

function integrityCheck(): CheckIntegrity {
  // Test builds do not come from Google Play and always fail the check. While it is off,
  // SETS_PER_DAY_TOTAL is the only thing that protects the AI budget.
  if (process.env.INTEGRITY_CHECK === 'off') {
    console.warn('The Play Integrity check is off');
    return async () => {};
  }
  const packageName = setting('ANDROID_PACKAGE', 'app.exampace');
  const auth = new GoogleAuth({ scopes: 'https://www.googleapis.com/auth/playintegrity' });
  return playIntegrity(packageName, async (token) => {
    const response = await auth.request<{ tokenPayloadExternal: unknown }>({
      url: `https://playintegrity.googleapis.com/v1/${packageName}:decodeIntegrityToken`,
      method: 'POST',
      data: { integrity_token: token },
    });
    return response.data.tokenPayloadExternal;
  });
}

const port = Number(setting('PORT', '8080'));
createApp({
  makeMaterial: openAi(setting('OPENAI_API_KEY'), setting('OPENAI_MODEL', 'gpt-6-luna')),
  limits: firestoreLimits(new Firestore(), count('SETS_PER_MONTH', '3'), count('SETS_PER_DAY_TOTAL', '100')),
  checkIntegrity: integrityCheck(),
}).listen(port, () => console.log(`Listening on ${port}`));
