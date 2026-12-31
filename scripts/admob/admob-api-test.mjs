import { authenticate } from '@google-cloud/local-auth';
import { google } from 'googleapis';
import fs from 'node:fs';
import path from 'node:path';

const CREDENTIALS = path.join(
  process.env.USERPROFILE,
  '.config',
  'learning-academy-admob',
  'credentials.json'
);

const PUBLISHER_ID = 'pub-3955274649048436';

const SCOPE = [
  'https://www.googleapis.com/auth/admob.readonly'
];

async function main() {
  console.log('\nLEARNING ACADEMY ADMOB API TEST');
  console.log('================================');

  if (!fs.existsSync(CREDENTIALS)) {
    throw new Error('credentials.json not found: ' + CREDENTIALS);
  }

  console.log('\n[1] Starting Google OAuth...');

  const auth = await authenticate({
    scopes: SCOPE,
    keyfilePath: CREDENTIALS
  });

  console.log('[SUCCESS] Google OAuth authentication completed.');

  console.log('\n[2] Connecting to AdMob API...');

  const response = await auth.request({
    url: 'https://admob.googleapis.com/v1beta/accounts'
  });

  const accounts = response.data.account || [];

  console.log('[SUCCESS] AdMob API connection established.');

  const account = accounts.find(
    item => item.publisherId === PUBLISHER_ID
  );

  if (!account) {
    console.log('\nAvailable accounts:');
    console.log(JSON.stringify(accounts, null, 2));
    throw new Error('Expected AdMob publisher account not found.');
  }

  console.log('\n[3] Publisher Account Verified');
  console.log('Publisher ID:', account.publisherId);
  console.log('Account Name:', account.name);

  console.log('\n[4] Reading existing AdMob Apps...');

  const appsResponse = await auth.request({
    url: `https://admob.googleapis.com/v1beta/accounts/${account.name.split('/').pop()}/apps`,
    params: { pageSize: 20000 }
  });

  const apps = appsResponse.data.apps || [];

  console.log('AdMob Apps Found:', apps.length);

  console.log('\n[5] Reading existing Ad Units...');

  const unitsResponse = await auth.request({
    url: `https://admob.googleapis.com/v1beta/accounts/${account.name.split('/').pop()}/adUnits`,
    params: { pageSize: 20000 }
  });

  const units = unitsResponse.data.adUnits || [];

  console.log('Ad Units Found:', units.length);

  const report = {
    checkedAt: new Date().toISOString(),
    publisherId: account.publisherId,
    apiConnection: 'SUCCESS',
    oauthAuthentication: 'SUCCESS',
    totalAdmobApps: apps.length,
    totalAdUnits: units.length,
    apps,
    adUnits: units
  };

  const output = 'reports/admob/admob-api-audit.json';

  fs.mkdirSync('reports/admob', { recursive: true });

  fs.writeFileSync(
    output,
    JSON.stringify(report, null, 2),
    'utf8'
  );

  console.log('\n================================');
  console.log('ADMOB API TEST COMPLETED');
  console.log('================================');
  console.log('OAuth: SUCCESS');
  console.log('Publisher: VERIFIED');
  console.log('Apps: ' + apps.length);
  console.log('Ad Units: ' + units.length);
  console.log('Report: ' + output);
  console.log('\nREAD-ONLY TEST: No AdMob settings changed.');
}

main().catch(error => {
  console.error('\nADMOB API TEST FAILED');

  console.error(
    error.response?.data || error.message
  );

  process.exitCode = 1;
});
