import fs from 'node:fs';
import path from 'node:path';

const ROOT = process.cwd();
const CATALOG_PATH = path.join(ROOT, 'app', 'src', 'main', 'assets', 'apps_config.json');
const ADMOB_PATH = path.join(ROOT, 'app', 'admob-configs', 'admob_registry.json');
const OUT_DIR = path.join(ROOT, 'public', 'privacy');
const CSV_PATH = path.join(ROOT, 'docs', 'privacy-policy-urls-264.csv');
const REGISTRY_OUT_PATH = path.join(ROOT, 'config', 'privacy-policy-registry.json');

const BASE_URL = 'https://privacy.learning-academy.in/privacy';
const EFFECTIVE_DATE = 'December 30, 2026';
const PRIVACY_EMAIL = 'sobhadhanaraju0@gmail.com';
const GRIEVANCE_EMAIL = 'sobhadhanaraju1@gmail.com';
const SUPPORT_PHONE = '+91 94935 12768';
const DEVELOPER_ENTITY = 'Learning Academy';
const JURISDICTION = 'Andhra Pradesh, India';

function esc(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function csvCell(value) {
  return `"${String(value ?? '').replace(/"/g, '""')}"`;
}

function resolveLanguages(app) {
  const allowed = Array.isArray(app.allowedLanguages)
    ? app.allowedLanguages.map((l) => String(l).trim()).filter((l) => l && l.toLowerCase() !== 'urdu')
    : [];
  if (allowed.length > 0) return allowed;
  const primary = String(app.primaryLanguage || '').trim();
  if (primary && primary.toLowerCase() !== 'english' && primary.toLowerCase() !== 'urdu') {
    return ['English', primary];
  }
  return ['English', 'Hindi'];
}

function resolveAdMobDisclosure(admobEntry) {
  const isRegistered = Boolean(admobEntry?.adsEnabled && admobEntry?.admobAppId);
  const activeFormats = [];
  if (admobEntry?.bannerUnitId) activeFormats.push('Banner');
  if (admobEntry?.interstitialUnitId) activeFormats.push('Interstitial');
  if (admobEntry?.rewardedUnitId) activeFormats.push('Rewarded');
  if (admobEntry?.nativeUnitId) activeFormats.push('Native');
  if (admobEntry?.appOpenUnitId) activeFormats.push('App Open');

  if (isRegistered) {
    return {
      status: admobEntry.status || 'PARTIAL',
      summary: `Google Mobile Ads (AdMob) SDK 24.5.0 is integrated and active for Free-tier users with the following configured ad formats: ${activeFormats.join(', ') || 'configured ad units'}. VIP subscribers receive a completely Ad-Free experience with zero ad requests.`,
      detail: `Active production ad requests use Google's User Messaging Platform (UMP) SDK 3.2.0 to gather consent where required (e.g., GDPR/EEA, UK, and regulated regions). Where consent is declined or non-personalized ads apply, requests carry the non-personalized ad flag (npa=1). AdMob App ID and Ad Unit IDs are strictly isolated to this application.`
    };
  }
  return {
    status: 'AWAITING_REGISTRATION',
    summary: `The Google Mobile Ads (AdMob) SDK 24.5.0 and User Messaging Platform (UMP) SDK 3.2.0 are included in the codebase for future Free-tier ad support, but production ad serving is currently DISABLED in Release builds until this application is formally registered in Google AdMob Console.`,
    detail: `While unregistered, Release builds omit the AdMob APPLICATION_ID metadata and do not initialize the Mobile Ads SDK or request live advertisements. Once activated for Free-tier users, UMP consent flows will run prior to ad requests, and active VIP subscribers will remain 100% Ad-Free.`
  };
}

function renderPolicyHtml(app, admobEntry) {
  const appId = app.id;
  const appName = app.name;
  const pkg = app.package;
  const category = app.category || 'Competitive Exam Preparation';
  const firebaseProject = app.firebaseProjectId || 'android-apps-001';
  const languages = resolveLanguages(app);
  const canonicalUrl = `${BASE_URL}/${appId}`;
  const admob = resolveAdMobDisclosure(admobEntry);

  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Privacy Policy | ${esc(appName)} | ${esc(DEVELOPER_ENTITY)}</title>
  <meta name="description" content="Official Privacy Policy for ${esc(appName)} (${esc(pkg)}), operated by ${esc(DEVELOPER_ENTITY)}. Disclosures for Firebase, Cloudflare, Google Play Billing, AdMob, data retention, and account deletion." />
  <meta name="robots" content="index, follow" />
  <link rel="canonical" href="${esc(canonicalUrl)}" />
  <meta property="og:type" content="website" />
  <meta property="og:title" content="Privacy Policy — ${esc(appName)}" />
  <meta property="og:description" content="How ${esc(DEVELOPER_ENTITY)} collects, uses, secures, retains, and deletes data for ${esc(appName)} (${esc(pkg)})." />
  <meta property="og:url" content="${esc(canonicalUrl)}" />
  <style>
    :root {
      --bg: #f6f4fb;
      --surface: #ffffff;
      --ink: #172033;
      --muted: #475569;
      --primary: #4f46e5;
      --primary-soft: #eef2ff;
      --mint-bg: #ecfdf5;
      --mint-border: #a7f3d0;
      --mint-ink: #065f46;
      --amber-bg: #fffbeb;
      --amber-border: #fde68a;
      --amber-ink: #92400e;
      --border: #e2e8f0;
    }
    * { box-sizing: border-box; }
    html { scroll-behavior: smooth; }
    body {
      margin: 0;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
      background: var(--bg);
      color: var(--ink);
      line-height: 1.7;
    }
    header {
      background: linear-gradient(135deg, #ede9fe 0%, #e0f2fe 52%, #ecfdf5 100%);
      border-bottom: 1px solid #c7d2fe;
      padding: 36px 18px 28px;
    }
    .container { max-width: 920px; margin: 0 auto; padding: 0 18px; }
    .eyebrow {
      display: inline-block;
      background: #ffffff;
      border: 1px solid #c7d2fe;
      color: #4338ca;
      font-size: 12px;
      font-weight: 700;
      letter-spacing: 0.05em;
      text-transform: uppercase;
      padding: 4px 12px;
      border-radius: 999px;
      margin-bottom: 12px;
    }
    header h1 {
      margin: 0 0 8px;
      font-size: clamp(24px, 4vw, 34px);
      line-height: 1.25;
      color: #0f172a;
    }
    header p { margin: 4px 0; color: #334155; font-size: 14.5px; }
    .nav-bar {
      background: #ffffff;
      border-bottom: 1px solid var(--border);
      padding: 10px 0;
      position: sticky;
      top: 0;
      z-index: 10;
    }
    .nav-bar .container { display: flex; flex-wrap: wrap; gap: 8px 16px; align-items: center; }
    .nav-bar a { color: #4338ca; text-decoration: none; font-size: 13px; font-weight: 600; }
    .nav-bar a:hover { text-decoration: underline; }
    main { padding: 22px 0 42px; }
    .card {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: clamp(18px, 3.5vw, 32px);
      box-shadow: 0 6px 24px rgba(15, 23, 42, 0.04);
      margin-bottom: 18px;
    }
    .meta-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
      gap: 10px;
      margin-bottom: 18px;
    }
    .meta-item {
      background: #f8fafc;
      border: 1px solid var(--border);
      border-radius: 10px;
      padding: 10px 12px;
      font-size: 13px;
    }
    .meta-item span { display: block; color: #64748b; font-size: 11px; text-transform: uppercase; letter-spacing: 0.04em; font-weight: 700; }
    .meta-item strong { color: #0f172a; word-break: break-word; }
    h2 {
      font-size: 18.5px;
      color: #1e1b4b;
      margin: 26px 0 8px;
      padding-bottom: 6px;
      border-bottom: 1px solid #eef2ff;
    }
    h3 { font-size: 15px; color: #312e81; margin: 16px 0 6px; }
    p, li { font-size: 14.5px; color: var(--muted); }
    ul, ol { padding-left: 22px; margin: 8px 0 12px; }
    li { margin-bottom: 6px; }
    .callout {
      border-radius: 12px;
      padding: 14px 16px;
      margin: 14px 0;
      font-size: 14px;
    }
    .callout-mint { background: var(--mint-bg); border: 1px solid var(--mint-border); color: var(--mint-ink); }
    .callout-mint p { color: var(--mint-ink); margin: 4px 0; }
    .callout-amber { background: var(--amber-bg); border: 1px solid var(--amber-border); color: var(--amber-ink); }
    .callout-amber p { color: var(--amber-ink); margin: 4px 0; }
    table { width: 100%; border-collapse: collapse; margin: 12px 0; font-size: 13.5px; }
    th, td { border: 1px solid var(--border); padding: 9px 10px; text-align: left; vertical-align: top; }
    th { background: var(--primary-soft); color: #1e1b4b; font-weight: 700; }
    td { color: var(--muted); }
    .contact-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
      gap: 12px;
      margin-top: 12px;
    }
    .contact-card {
      background: #f8fafc;
      border: 1px solid var(--border);
      border-radius: 12px;
      padding: 14px;
      font-size: 13.5px;
    }
    .contact-card a { color: #4338ca; font-weight: 600; text-decoration: none; word-break: break-all; }
    footer {
      background: #eef2ff;
      border-top: 1px solid #c7d2fe;
      padding: 22px 18px;
      text-align: center;
      font-size: 13px;
      color: #334155;
    }
    @media (max-width: 600px) {
      table { display: block; overflow-x: auto; }
      header { padding: 26px 14px 20px; }
    }
  </style>
</head>
<body>
  <header>
    <div class="container">
      <div class="eyebrow">${esc(DEVELOPER_ENTITY)} • Official Privacy Policy</div>
      <h1>${esc(appName)} — Privacy Policy</h1>
      <p>Package: <strong>${esc(pkg)}</strong> &bull; App ID: <strong>${esc(appId)}</strong></p>
      <p>Public Policy URL: <strong>${esc(canonicalUrl)}</strong></p>
    </div>
  </header>

  <nav class="nav-bar" aria-label="Policy Navigation">
    <div class="container">
      <a href="#data-collection">Data Collection</a>
      <a href="#sdks">SDKs &amp; Services</a>
      <a href="#billing-ads">Billing &amp; Ads</a>
      <a href="#security-retention">Security &amp; Retention</a>
      <a href="#deletion">Account Deletion</a>
      <a href="#contact">Contact</a>
      <a href="/privacy">All 264 Apps</a>
    </div>
  </nav>

  <main class="container">
    <article class="card">
      <div class="meta-grid">
        <div class="meta-item"><span>Application Name</span><strong>${esc(appName)}</strong></div>
        <div class="meta-item"><span>Package Name</span><strong>${esc(pkg)}</strong></div>
        <div class="meta-item"><span>Registry App ID</span><strong>${esc(appId)}</strong></div>
        <div class="meta-item"><span>Exam Category</span><strong>${esc(category)}</strong></div>
        <div class="meta-item"><span>Supported Languages</span><strong>${esc(languages.join(' + '))}</strong></div>
        <div class="meta-item"><span>Effective / Last Updated</span><strong>${esc(EFFECTIVE_DATE)}</strong></div>
        <div class="meta-item"><span>Policy Owner</span><strong>${esc(DEVELOPER_ENTITY)}</strong></div>
        <div class="meta-item"><span>Jurisdiction</span><strong>${esc(JURISDICTION)}</strong></div>
      </div>

      <p>
        This Privacy Policy explains how <strong>${esc(DEVELOPER_ENTITY)}</strong> ("we", "us", "our") collects,
        uses, stores, shares, secures, retains, and deletes information when you use the
        <strong>${esc(appName)}</strong> Android application (package <code>${esc(pkg)}</code>) and its
        connected educational services. This page is publicly accessible without login.
      </p>

      <div class="callout callout-mint">
        <p><strong>Our Core Commitments</strong></p>
        <p>
          We do not sell your personal information to data brokers. Android subscriptions are processed exclusively
          through Google Play Billing. VIP subscribers receive a 100% Ad-Free experience inside ${esc(appName)}.
        </p>
      </div>

      <h2 id="data-collection">1. Information We Collect</h2>
      <ul>
        <li><strong>Account &amp; Identity Data:</strong> Display name, email address, profile photo URL (if provided), Firebase Authentication UID, and app-specific tenant identifier when you sign in using Google One Tap / Google Sign-In or Email &amp; Password.</li>
        <li><strong>Learning &amp; Assessment Data:</strong> Subjects, units, topics, practice question attempts, scores, bookmarks, mock tests generated by you, and language preferences (${esc(languages.join(' / '))}).</li>
        <li><strong>Subscription &amp; Purchase References:</strong> Google Play product identifiers, base plan identifiers, purchase tokens, order IDs, activation/expiry timestamps, and entitlement verification status. We do <em>not</em> collect or store card numbers, CVVs, UPI PINs, banking passwords, or OTPs.</li>
        <li><strong>Device &amp; Technical Diagnostics:</strong> Device model, OS version, app version, network state, IP address processed by cloud infrastructure, and error logs used to maintain reliability and prevent abuse.</li>
        <li><strong>Support Communications:</strong> Details you voluntarily send when contacting support (name, registered email, app name, screenshots, or transaction references). Please never send passwords or OTPs.</li>
      </ul>

      <h2>2. How We Use Information</h2>
      <ul>
        <li>Authenticate and isolate your account for <strong>${esc(appName)}</strong>.</li>
        <li>Deliver study materials, Current Affairs articles, MCQs, PDFs, and custom mock tests.</li>
        <li>Sync your study progress, scores, bookmarks, and preferences across sessions.</li>
        <li>Verify Google Play Billing purchases and manage VIP subscription entitlements strictly for this app.</li>
        <li>Provide customer support, investigate errors, enforce security, and comply with applicable Indian law.</li>
        <li>Display policy-compliant advertisements to Free-tier users only (when ads are active for this app).</li>
      </ul>

      <h2 id="sdks">3. Third-Party SDKs &amp; Cloud Infrastructure Actually Used</h2>
      <table>
        <thead>
          <tr>
            <th>Service / SDK</th>
            <th>Purpose in ${esc(appName)}</th>
            <th>Data Processed</th>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td><strong>Firebase Authentication</strong><br/>(Central project: <code>android-apps-001</code>)</td>
            <td>Google Sign-In / One Tap and Email/Password authentication with app-scoped tenant isolation.</td>
            <td>Email, display name, auth UID, sign-in provider, session tokens.</td>
          </tr>
          <tr>
            <td><strong>Cloud Firestore</strong><br/>(App mapping: <code>${esc(firebaseProject)}</code>; central data plane: <code>android-apps-001</code>)</td>
            <td>Stores user profiles, learning progress, bookmarks, mock test history, entitlements, and published app configuration.</td>
            <td>Account profile, study activity, entitlement status, app settings.</td>
          </tr>
          <tr>
            <td><strong>Cloudflare Workers &amp; R2</strong><br/>(<code>learning-app-api</code>)</td>
            <td>Delivers authorized educational assets (PDFs, images, articles, MCQ packages) and secures server-side article fetching.</td>
            <td>IP address, request headers, auth verification tokens, requested asset metadata.</td>
          </tr>
          <tr>
            <td><strong>Firebase Analytics &amp; App Check</strong></td>
            <td>Protects backend endpoints via Play Integrity (App Check) and collects app stability/usage metrics where enabled (automatic ad-ID collection is disabled in the base manifest).</td>
            <td>App integrity attestation signals, basic technical/interaction events where enabled.</td>
          </tr>
          <tr>
            <td><strong>Google Play Billing (v8.0.0)</strong></td>
            <td>Processes Android VIP subscriptions exclusively through Google Play.</td>
            <td>Order ID, product/base plan ID, purchase token, subscription state.</td>
          </tr>
          <tr>
            <td><strong>Google Mobile Ads (AdMob v24.5.0) &amp; UMP (v3.2.0)</strong></td>
            <td>Serves ads to Free-tier users only (status: <strong>${esc(admob.status)}</strong>) and manages privacy consent where required.</td>
            <td>See Section 4 below for exact status in this app.</td>
          </tr>
          <tr>
            <td><strong>Local On-Device Storage</strong><br/>(Room DB &amp; DataStore)</td>
            <td>Caches offline study content, preferences, bookmarks, and ad frequency-cap counters on your device.</td>
            <td>Local study records, language preference, cached media, cap counters.</td>
          </tr>
        </tbody>
      </table>

      <h2 id="billing-ads">4. Google Play Billing &amp; Advertising Disclosures</h2>
      <h3>4.1 Subscriptions (Google Play Billing Only)</h3>
      <p>
        All Android subscriptions for <strong>${esc(appName)}</strong> are handled through Google Play Billing as
        prepaid plans (where configured and verified in Google Play Console). Your subscription entitlement activates
        only for <strong>${esc(appName)}</strong> and does not automatically unlock other Learning Academy apps.
        Google's privacy notice applies to payment processing:
        <a href="https://policies.google.com/privacy" target="_blank" rel="noopener noreferrer">https://policies.google.com/privacy</a>.
      </p>

      <h3>4.2 Google AdMob Status for ${esc(appName)}</h3>
      <div class="callout ${admob.status === 'AWAITING_REGISTRATION' ? 'callout-amber' : 'callout-mint'}">
        <p><strong>Current AdMob Status: ${esc(admob.status)}</strong></p>
        <p>${esc(admob.summary)}</p>
        <p>${esc(admob.detail)}</p>
      </div>
      <p>
        When ads are active for Free-tier users, Google Mobile Ads may process device identifiers, IP address,
        ad interaction data, and diagnostic information in accordance with Google's policies and your consent choices:
        <a href="https://policies.google.com/technologies/ads" target="_blank" rel="noopener noreferrer">https://policies.google.com/technologies/ads</a>.
      </p>

      <h2>5. Information Sharing &amp; Disclosure</h2>
      <p>We share data only as necessary to operate <strong>${esc(appName)}</strong>:</p>
      <ul>
        <li>With infrastructure processors listed in Section 3 (Google Firebase, Google Play, Cloudflare, and AdMob when active).</li>
        <li>With legal or regulatory authorities where required by valid law or court order.</li>
        <li>To detect, prevent, or address fraud, unauthorized access, or security incidents.</li>
      </ul>
      <p>We do <strong>not</strong> sell, rent, or trade user contact lists or personal profiles to third-party data brokers.</p>

      <h2 id="security-retention">6. Data Security &amp; Retention</h2>
      <ul>
        <li><strong>Security Measures:</strong> HTTPS/TLS transport encryption, tenant-scoped Firestore security rules, Firebase App Check (Play Integrity), server-side purchase verification, and strict separation of client apps from backend secrets.</li>
        <li><strong>Account &amp; Learning Data:</strong> Retained while your account remains active, or until you request deletion.</li>
        <li><strong>Payment &amp; Transaction Records:</strong> Retained as required for accounting, taxation, fraud prevention, refund handling, and statutory obligations.</li>
        <li><strong>Logs &amp; Backups:</strong> Retained briefly under infrastructure provider rotation schedules before overwrite or deletion.</li>
      </ul>
      <p>No online storage or transmission system can guarantee 100% absolute security, but we apply reasonable technical and organizational safeguards.</p>

      <h2 id="deletion">7. Account Deletion &amp; Data Erasure Procedures</h2>
      <p>You may delete your <strong>${esc(appName)}</strong> account and associated personal data using either method below:</p>
      <ol>
        <li><strong>In-App Account Deletion:</strong> Sign in to <strong>${esc(appName)}</strong> &rarr; open Profile / Account Settings &rarr; choose <strong>Delete Account</strong> and confirm the verification prompt.</li>
        <li><strong>Email Deletion Request:</strong> Send an email to <a href="mailto:${esc(PRIVACY_EMAIL)}?subject=${encodeURIComponent(`Account Deletion Request - ${appName} (${pkg})`)}">${esc(PRIVACY_EMAIL)}</a> with:
          <ul>
            <li>Your registered email address</li>
            <li>Application name: <strong>${esc(appName)}</strong> (<code>${esc(pkg)}</code>)</li>
            <li>A clear statement requesting deletion of your account and personal data</li>
          </ul>
        </li>
      </ol>
      <p>
        Verified deletion requests are processed within <strong>7 business days</strong> where reasonably practicable.
        Mandatory financial/tax records required by law may be retained in restricted form solely for statutory compliance.
        Note that deleting your account removes learning progress, bookmarks, and app access; cancel any active Google Play
        subscriptions separately inside the Google Play Store if applicable.
      </p>

      <h2>8. Children's Privacy &amp; User Rights</h2>
      <p>
        <strong>${esc(appName)}</strong> is an educational exam-preparation app. Users under 18 should use the app with
        appropriate parent or lawful guardian supervision. Under applicable Indian law (including the Information Technology
        Act, 2000 and applicable provisions of the Digital Personal Data Protection Act, 2023), you may request access,
        correction, deletion, withdrawal of consent, or grievance redressal by contacting us below.
      </p>

      <h2>9. Changes to This Policy</h2>
      <p>
        We may update this Privacy Policy as features, SDKs, or legal requirements evolve. Revisions will be posted at
        <code>${esc(canonicalUrl)}</code> with an updated "Effective / Last Updated" date.
      </p>

      <h2 id="contact">10. Developer Contact &amp; Grievance Officer</h2>
      <div class="contact-grid">
        <div class="contact-card">
          <strong>Developer / Data Fiduciary</strong><br/>
          ${esc(DEVELOPER_ENTITY)}<br/>
          Application: ${esc(appName)}<br/>
          Package: <code>${esc(pkg)}</code><br/>
          Jurisdiction: ${esc(JURISDICTION)}
        </div>
        <div class="contact-card">
          <strong>Privacy &amp; Account Deletion Desk</strong><br/>
          Email: <a href="mailto:${esc(PRIVACY_EMAIL)}">${esc(PRIVACY_EMAIL)}</a><br/>
          Target deletion processing: Within 7 business days
        </div>
        <div class="contact-card">
          <strong>Grievance &amp; Candidate Support</strong><br/>
          Email: <a href="mailto:${esc(GRIEVANCE_EMAIL)}">${esc(GRIEVANCE_EMAIL)}</a><br/>
          WhatsApp Support: ${esc(SUPPORT_PHONE)}<br/>
          Acknowledgement target: Within 24 hours
        </div>
      </div>
    </article>
  </main>

  <footer>
    <div class="container">
      &copy; 2025&ndash;2026 ${esc(DEVELOPER_ENTITY)} &bull; ${esc(appName)} (<code>${esc(pkg)}</code>) &bull;
      Permanent Privacy URL: ${esc(canonicalUrl)}
    </div>
  </footer>
</body>
</html>
`;
}

function renderIndexHtml(entries) {
  const rows = entries
    .map(
      (e, i) => `      <tr data-search="${esc(`${e.appName} ${e.appId} ${e.packageName} ${e.category} ${e.firebaseProjectId}`.toLowerCase())}">
        <td>${i + 1}</td>
        <td><strong>${esc(e.appName)}</strong><br/><span class="sub">${esc(e.category)}</span></td>
        <td><code>${esc(e.packageName)}</code><br/><span class="sub">${esc(e.appId)}</span></td>
        <td><span class="pill ${e.admobStatus === 'AWAITING_REGISTRATION' ? 'pill-amber' : 'pill-mint'}">${esc(e.admobStatus)}</span></td>
        <td><a href="/privacy/${esc(e.appId)}">Open Policy</a></td>
      </tr>`
    )
    .join('\n');

  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Privacy Policy Directory — All 264 Learning Academy Apps</title>
  <meta name="description" content="Official directory of permanent Privacy Policy URLs for all 264 Learning Academy Android applications." />
  <link rel="canonical" href="${esc(BASE_URL)}" />
  <style>
    * { box-sizing: border-box; }
    body { margin: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Arial, sans-serif; background: #f6f4fb; color: #172033; line-height: 1.5; }
    header { background: linear-gradient(135deg, #ede9fe, #e0f2fe, #ecfdf5); border-bottom: 1px solid #c7d2fe; padding: 30px 18px; }
    .container { max-width: 1120px; margin: 0 auto; padding: 0 16px; }
    h1 { margin: 0 0 6px; font-size: clamp(22px, 3.6vw, 32px); color: #0f172a; }
    header p { margin: 4px 0; color: #334155; font-size: 14px; }
    .card { background: #fff; border: 1px solid #e2e8f0; border-radius: 16px; padding: 18px; margin: 20px 0 36px; box-shadow: 0 6px 24px rgba(15, 23, 42, 0.04); }
    input[type="search"] { width: 100%; padding: 12px 14px; border-radius: 10px; border: 1px solid #cbd5e1; font-size: 14.5px; margin-bottom: 14px; }
    .table-wrap { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; font-size: 13.5px; }
    th, td { border-bottom: 1px solid #e2e8f0; padding: 10px 8px; text-align: left; vertical-align: middle; }
    th { background: #eef2ff; color: #1e1b4b; font-weight: 700; }
    .sub { color: #64748b; font-size: 11.5px; }
    a { color: #4338ca; font-weight: 700; text-decoration: none; white-space: nowrap; }
    a:hover { text-decoration: underline; }
    .pill { display: inline-block; padding: 2px 8px; border-radius: 999px; font-size: 11px; font-weight: 700; white-space: nowrap; }
    .pill-mint { background: #ecfdf5; color: #065f46; border: 1px solid #a7f3d0; }
    .pill-amber { background: #fffbeb; color: #92400e; border: 1px solid #fde68a; }
    footer { text-align: center; padding: 18px; font-size: 13px; color: #475569; }
  </style>
</head>
<body>
  <header>
    <div class="container">
      <h1>Learning Academy — Privacy Policy Directory</h1>
      <p>Permanent HTTPS Privacy Policy URLs for all <strong>${entries.length}</strong> Android applications. Publicly accessible without login.</p>
    </div>
  </header>
  <main class="container">
    <div class="card">
      <input id="q" type="search" placeholder="Search by app name, app ID, package name, or state..." aria-label="Search apps" />
      <div class="table-wrap">
        <table>
          <thead>
            <tr><th>#</th><th>App Name</th><th>Package &amp; App ID</th><th>AdMob Status</th><th>Policy</th></tr>
          </thead>
          <tbody id="rows">
${rows}
          </tbody>
        </table>
      </div>
    </div>
  </main>
  <footer>&copy; 2025&ndash;2026 Learning Academy &bull; ${esc(BASE_URL)}</footer>
  <script>
    (function(){
      var input = document.getElementById('q');
      var rows = document.querySelectorAll('#rows tr');
      if (!input) return;
      input.addEventListener('input', function(){
        var q = input.value.trim().toLowerCase();
        for (var i = 0; i < rows.length; i++) {
          var hay = rows[i].getAttribute('data-search') || '';
          rows[i].style.display = !q || hay.indexOf(q) !== -1 ? '' : 'none';
        }
      });
    })();
  </script>
</body>
</html>
`;
}

const catalog = JSON.parse(fs.readFileSync(CATALOG_PATH, 'utf8'));
const admob = JSON.parse(fs.readFileSync(ADMOB_PATH, 'utf8'));
const admobById = new Map((admob.apps || []).map((a) => [a.id, a]));

if (catalog.length !== 264) {
  throw new Error(`Expected exactly 264 apps in apps_config.json, found ${catalog.length}`);
}

fs.mkdirSync(OUT_DIR, { recursive: true });
fs.mkdirSync(path.dirname(CSV_PATH), { recursive: true });
fs.mkdirSync(path.dirname(REGISTRY_OUT_PATH), { recursive: true });

const seenIds = new Set();
const seenPkgs = new Set();
const entries = [];

for (const app of catalog) {
  if (!app.id || !app.name || !app.package) {
    throw new Error(`Invalid app entry: ${JSON.stringify(app)}`);
  }
  if (seenIds.has(app.id)) throw new Error(`Duplicate appId: ${app.id}`);
  if (seenPkgs.has(app.package)) throw new Error(`Duplicate package: ${app.package}`);
  seenIds.add(app.id);
  seenPkgs.add(app.package);

  const admobEntry = admobById.get(app.id) || null;
  const languages = resolveLanguages(app);
  const url = `${BASE_URL}/${app.id}`;
  const appDir = path.join(OUT_DIR, app.id);
  const htmlPath = path.join(appDir, 'index.html');
  fs.mkdirSync(appDir, { recursive: true });
  fs.writeFileSync(htmlPath, renderPolicyHtml(app, admobEntry), 'utf8');

  const admobStatus = resolveAdMobDisclosure(admobEntry).status;
  entries.push({
    serialNumber: entries.length + 1,
    appId: app.id,
    appName: app.name,
    packageName: app.package,
    category: app.category || '',
    languages: languages.join(' + '),
    firebaseProjectId: app.firebaseProjectId || 'android-apps-001',
    admobStatus,
    privacyPolicyUrl: url,
    htmlFilePath: `public/privacy/${app.id}/index.html`,
    effectiveDate: EFFECTIVE_DATE,
    privacyEmail: PRIVACY_EMAIL,
    grievanceEmail: GRIEVANCE_EMAIL,
    supportPhone: SUPPORT_PHONE
  });
}

fs.writeFileSync(path.join(OUT_DIR, 'index.html'), renderIndexHtml(entries), 'utf8');

const csvHeader = [
  'serial_number',
  'app_id',
  'app_name',
  'package_name',
  'category',
  'languages',
  'firebase_project_id',
  'admob_status',
  'privacy_policy_url',
  'html_file_path'
];
const csvLines = [csvHeader.map(csvCell).join(',')];
for (const e of entries) {
  csvLines.push(
    [
      e.serialNumber,
      e.appId,
      e.appName,
      e.packageName,
      e.category,
      e.languages,
      e.firebaseProjectId,
      e.admobStatus,
      e.privacyPolicyUrl,
      e.htmlFilePath
    ]
      .map(csvCell)
      .join(',')
  );
}
fs.writeFileSync(CSV_PATH, csvLines.join('\n') + '\n', 'utf8');

fs.writeFileSync(
  REGISTRY_OUT_PATH,
  JSON.stringify(
    {
      schemaVersion: 1,
      baseUrl: BASE_URL,
      effectiveDate: EFFECTIVE_DATE,
      developerEntity: DEVELOPER_ENTITY,
      totalApps: entries.length,
      apps: entries
    },
    null,
    2
  ) + '\n',
  'utf8'
);

console.log(
  JSON.stringify(
    {
      result: 'GENERATED',
      totalPages: entries.length,
      directoryPage: 'public/privacy/index.html',
      csvPath: 'docs/privacy-policy-urls-264.csv',
      registryJson: 'config/privacy-policy-registry.json',
      baseUrl: BASE_URL
    },
    null,
    2
  )
);
