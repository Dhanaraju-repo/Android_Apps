import { authenticate } from '@google-cloud/local-auth';
import fs from 'node:fs';
import path from 'node:path';

const credentials = path.join(
  process.env.USERPROFILE,
  '.config',
  'learning-academy-admob',
  'credentials.json'
);

const scope = [
  'https://www.googleapis.com/auth/admob.readonly',
  'https://www.googleapis.com/auth/admob.monetization'
];

async function main() {
  console.log('ADMOB MONETIZATION SCOPE TEST');

  const auth = await authenticate({
    scopes: scope,
    keyfilePath: credentials
  });

  console.log('OAuth Monetization Scope: AUTHENTICATED');

  const response = await auth.request({
    url: 'https://admob.googleapis.com/v1beta/accounts'
  });

  console.log('AdMob API:', response.status === 200 ? 'SUCCESS' : 'FAILED');

  console.log('Publisher Accounts:');

  for (const account of response.data.account || []) {
    console.log(account.publisherId);
  }

  console.log('\nREAD-ONLY TEST COMPLETED.');
  console.log('No Apps or Ad Units created.');
}

main().catch(error => {
  console.error('FAILED:', error.response?.data || error.message);
  process.exitCode = 1;
});

