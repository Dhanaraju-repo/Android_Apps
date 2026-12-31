import fs from 'node:fs';
import path from 'node:path';
import { classifyAdMobEntry } from './admob-config-status.mjs';

const ROOT = process.cwd();
const CATALOG_PATH = path.join(ROOT, 'app', 'src', 'main', 'assets', 'apps_config.json');
const ADMOB_PATH = path.join(ROOT, 'app', 'admob-configs', 'admob_registry.json');
const OUT_DIR = path.join(ROOT, 'public', 'privacy');
const CSV_PATH = path.join(ROOT, 'docs', 'privacy-policy-urls-264.csv');
const REGISTRY_OUT_PATH = path.join(ROOT, 'config', 'privacy-policy-registry.json');

const BASE_URL = 'https://privacy.learning-academy.in/privacy';
const EFFECTIVE_DATE = 'December 31, 2026';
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

function resolveAdMobDisclosure(admobEntry, publisherId, duplicateIds) {
  const expectedPubDigits = /^pub-(\d{16})$/.exec(String(publisherId || '').trim())?.[1] || null;
  const classification = classifyAdMobEntry(admobEntry, expectedPubDigits, duplicateIds);
  if (!expectedPubDigits) classification.registrationStatus = 'PARTIAL';
  const registrationStatus = classification.registrationStatus;
  const adsStatus = classification.adsStatus;
  const activeFormats = [];
  if (admobEntry?.bannerUnitId) activeFormats.push('Banner');
  if (admobEntry?.interstitialUnitId) activeFormats.push('Interstitial');
  if (admobEntry?.rewardedUnitId) activeFormats.push('Rewarded');
  if (admobEntry?.nativeUnitId) activeFormats.push('Native');
  if (admobEntry?.appOpenUnitId) activeFormats.push('App Open');

  if (registrationStatus === 'CONFIGURED' && adsStatus === 'ADS_ENABLED') {
    return {
      registrationStatus,
      adsStatus,
      summary: `Google Mobile Ads (AdMob) SDK 24.5.0 is configured to serve the following ad formats in this app: ${activeFormats.join(', ') || 'configured ad units'}. Actual ad requests depend on app eligibility, consent state, and the enabled ad configuration.`,
      detail: `Active production ad requests use Google's User Messaging Platform (UMP) SDK 3.2.0 to gather consent where required (e.g., GDPR/EEA, UK, and regulated regions). Where consent is declined or non-personalized ads apply, requests carry the non-personalized ad flag (npa=1). AdMob App ID and Ad Unit IDs are strictly isolated to this application.`
    };
  }
  if (registrationStatus === 'CONFIGURED') {
    return {
      registrationStatus,
      adsStatus,
      summary: 'The AdMob App ID and required Interstitial and Rewarded Unit IDs are configured. Production ad serving is currently disabled for this app.',
      detail: 'The IDs are registered in the app configuration, but the adsEnabled flag is false. Release builds omit live AdMob IDs and do not request live advertisements until ads are explicitly enabled. UMP consent will be required before production ad requests are activated.'
    };
  }
  return {
    registrationStatus,
    adsStatus,
    summary: `The required AdMob App ID, Interstitial Unit ID, and Rewarded Unit ID are incomplete or invalid (${classification.missingRequiredIds.length} missing; ${classification.invalidRequiredIds.length} invalid). Production ads are not considered configured.`,
    detail: 'Release builds must not request live ads until all three required IDs are present, valid, unique, and mapped to this app. Banner, Native, and App Open IDs are optional.'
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
  const admob = resolveAdMobDisclosure(admobEntry, admobRegistry.publisherId, duplicateAdMobIds);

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
  <meta name="learning-academy-app-id" content="${esc(appId)}" />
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
    .policy-sync-status { color: var(--muted); font-size: 12px; margin: 0 0 12px; }
    .policy-custom-content { white-space: pre-wrap; }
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
      <a href="#information">Information</a>
      <a href="#accounts">Accounts</a>
      <a href="#billing">Billing</a>
      <a href="#advertising">Advertising</a>
      <a href="#security">Security</a>
      <a href="#retention">Retention</a>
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
        <div class="meta-item"><span>Effective / Last Updated</span><strong data-policy-effective-date>${esc(EFFECTIVE_DATE)}</strong></div>
        <div class="meta-item"><span>Policy Owner</span><strong>${esc(DEVELOPER_ENTITY)}</strong></div>
        <div class="meta-item"><span>Jurisdiction</span><strong>${esc(JURISDICTION)}</strong></div>
        <div class="meta-item"><span>App Firebase Project ID</span><strong>${esc(firebaseProject)}</strong></div>
      </div>

      <p>
        This Privacy Policy explains how <strong>${esc(DEVELOPER_ENTITY)}</strong> ("we", "us", "our") collects,
        uses, stores, shares, secures, retains, and deletes information when you use the
        <strong>${esc(appName)}</strong> Android application (package <code>${esc(pkg)}</code>) and its
        connected educational services. This page is publicly accessible without login.
      </p>
      <p class="policy-custom-content" data-policy-custom-intro hidden></p>
      <p class="policy-sync-status" role="status" aria-live="polite" data-policy-sync-status>Checking for the latest published policy update…</p>

      <div class="callout callout-mint">
        <p><strong>Our Core Commitments</strong></p>
        <p>
          We do not sell personal information to data brokers. Android subscriptions are processed through Google Play
          Billing. Advertising availability depends on the configuration of this application.
        </p>
      </div>

      <h2 id="information">1. Information Collection and Categories of Personal Data</h2>
      <p>The information processed depends on the features you use and the permissions or details you choose to provide. It may include:</p>
      <ul>
        <li><strong>Account information:</strong> Name, email address, profile image or phone number if supplied by you or your sign-in provider, Firebase Authentication user identifier, sign-in provider, and the app/tenant identifier used to keep app data associated with the relevant application.</li>
        <li><strong>Learning activity:</strong> Study preferences, selected subjects or topics, question responses, scores, bookmarks, mock-test activity, and related progress that the app stores or synchronizes to provide its learning features.</li>
        <li><strong>Purchase and subscription references:</strong> Google Play product and plan identifiers, purchase token, order reference where provided, subscription state, and entitlement-verification results. Payment credentials such as full card numbers, security codes, UPI PINs, or banking passwords are handled by Google Play and are not requested by Learning Academy for this app's subscription flow.</li>
        <li><strong>Device and service data:</strong> App version, operating-system and device details, network and diagnostic information, IP address received by service infrastructure, and App Check integrity signals where the relevant Firebase app is configured to use App Check.</li>
        <li><strong>Analytics and advertising data:</strong> Screen-view events and app/project identifiers used by Firebase Analytics when analytics collection is enabled; and, only when ads are configured and shown, information processed by Google Mobile Ads as described in Sections 6 and 7.</li>
        <li><strong>Support information:</strong> Information included in messages you choose to send us, such as your email address, app name, question, screenshot, or transaction reference. Do not send passwords, one-time codes, or payment credentials.</li>
      </ul>

      <h2 id="accounts">2. Account Registration and Authentication</h2>
      <p>
        You may use available sign-in options, including Google sign-in or email and password, to create or access an account.
        Firebase Authentication processes authentication credentials and account identifiers to verify sign-in and maintain
        account sessions. Information supplied by a sign-in provider may be used to create or update your profile. Keep your
        credentials and verification codes confidential; Learning Academy will not ask you to disclose a password or one-time code by email.
      </p>

      <h2>3. Data Usage and Processing Purposes</h2>
      <ul>
        <li>Register and authenticate your account and associate account activity with the correct application.</li>
        <li>Provide study content, practice questions, assessments, bookmarks, progress synchronization, and app preferences.</li>
        <li>Verify Google Play purchases and maintain the subscription entitlement associated with this app.</li>
        <li>Operate, maintain, troubleshoot, and protect the app and its connected services, including investigating errors, misuse, or suspected fraud.</li>
        <li>Respond to support, privacy, and account-deletion requests and meet applicable legal obligations.</li>
        <li>Measure app usage through Firebase Analytics when enabled and provide advertisements only when this app's AdMob configuration permits ad serving.</li>
      </ul>

      <h2 id="billing">4. Google Play Billing and Subscription Information</h2>
      <p>
        Android subscriptions are purchased through Google Play Billing. Google processes the payment and provides purchase
        information needed to verify the transaction and manage access. Learning Academy receives or processes subscription
        references (such as product identifiers and purchase tokens) for verification and entitlement administration; it does not
        receive your complete payment credentials through the app's Google Play Billing flow. Subscription prices, renewal terms,
        cancellation options, and refund processes are presented or administered by Google Play. Cancel a subscription separately
        in Google Play; deleting an app account does not itself cancel a Google Play subscription. See
        <a href="https://policies.google.com/privacy" target="_blank" rel="noopener noreferrer">Google's Privacy Policy</a>.
      </p>

      <h2 id="advertising">5. Advertising, Google AdMob, and Advertising Identifiers</h2>
      <div class="callout ${admob.registrationStatus === 'CONFIGURED' && admob.adsStatus === 'ADS_ENABLED' ? 'callout-mint' : 'callout-amber'}">
        <p><strong>AdMob registration: ${esc(admob.registrationStatus)}. Ad serving: ${esc(admob.adsStatus)}.</strong></p>
        <p>${esc(admob.summary)}</p>
      </div>
      <p>
        When Google Mobile Ads is configured and ads are served, Google may process advertising or device identifiers
        (including the Android Advertising ID where available), IP address, ad requests and interactions, and diagnostics to
        deliver, measure, limit, or protect advertising, subject to applicable consent choices and Google's policies. The app
        disables Google Analytics Advertising ID collection in its base manifest; this setting does not by itself disable
        identifiers that may be processed by the separate Google Mobile Ads SDK when ads are active.
      </p>
      <p>
        The app integrates Google's User Messaging Platform (UMP) with its AdMob flow. Where a consent message is required,
        your available choices are presented through that flow. Your device or Google account settings may also provide controls
        for advertising personalization. Google's information about
        <a href="https://policies.google.com/technologies/ads" target="_blank" rel="noopener noreferrer">advertising technologies</a>
        explains Google's processing.
      </p>

      <h2 id="analytics">6. Cookies, Analytics, and Tracking Technologies</h2>
      <p>
        The Android application is a native app and does not use browser cookies as its ordinary account or learning-data store.
        Firebase Analytics may record screen-view events and app/project user properties when analytics collection is enabled.
        The Google Mobile Ads SDK may use device or advertising identifiers only in connection with configured ad services as
        described above. The public policy page may be opened in an in-app web view; its synchronization request retrieves
        published policy text and does not require an advertising cookie. Device, browser, or service-provider technical logs
        may still be generated when you connect to online services.
      </p>

      <h2 id="services">7. Firebase, Cloudflare, and Other Service Providers</h2>
      <table>
        <thead>
          <tr>
            <th>Service / SDK</th>
            <th>How it is used</th>
            <th>Examples of information involved</th>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td><strong>Firebase Authentication</strong></td>
            <td>Account sign-in, authentication, and session management.</td>
            <td>Account email/name when supplied, authentication identifier, sign-in provider, and session data.</td>
          </tr>
          <tr>
            <td><strong>Cloud Firestore</strong></td>
            <td>Storage and synchronization of app-scoped profiles, learning data, and configuration.</td>
            <td>Profile details, learning activity, preferences, and subscription entitlement status.</td>
          </tr>
          <tr>
            <td><strong>Cloudflare Workers and R2</strong></td>
            <td>Backend/API operations and storage or delivery of educational assets used by app features.</td>
            <td>Request metadata, IP address, authorization information, and requested asset identifiers, as applicable to a request.</td>
          </tr>
          <tr>
            <td><strong>Firebase Analytics and App Check</strong></td>
            <td>Analytics collection is enabled by the app; App Check is initialized for configured Firebase app instances.</td>
            <td>Screen views and app/project properties; integrity attestation signals for App Check-protected services.</td>
          </tr>
          <tr>
            <td><strong>Google Play Billing</strong></td>
            <td>Purchase processing by Google and purchase verification/entitlement management by the app.</td>
            <td>Product and plan identifiers, purchase token, and subscription state.</td>
          </tr>
          <tr>
            <td><strong>Google Mobile Ads and UMP</strong></td>
            <td>Ad delivery and consent messaging only when the app's AdMob configuration enables advertising.</td>
            <td>Potential advertising/device identifiers, ad request and interaction information, and consent choices.</td>
          </tr>
        </tbody>
      </table>
      <p>
        Provider names and uses above describe the integrations present in the application; whether a provider processes data
        for a particular feature can depend on configuration and your use of that feature. The policy page itself is hosted
        through Firebase Hosting. Provider privacy terms apply to their processing.
      </p>

      <h2>8. Data Sharing and Disclosure</h2>
      <p>We disclose information only as needed for the purposes described in this Policy:</p>
      <ul>
        <li>To the service providers identified above when they process information to provide app, hosting, authentication, analytics, billing, advertising, or storage services.</li>
        <li>To competent authorities or other parties when disclosure is required by applicable law, valid legal process, or necessary to protect rights, safety, and service integrity.</li>
        <li>In connection with a business reorganization or transfer, subject to applicable law and appropriate safeguards.</li>
      </ul>
      <p>We do not sell personal information to data brokers. We do not share information for a third party's independent marketing except where you choose to interact with that third party or where applicable law permits.</p>

      <h2 id="security">9. Data Storage, Security, and Encryption</h2>
      <ul>
        <li>Data is stored on the device and in the connected Firebase and Cloudflare services according to the feature involved.</li>
        <li>Network requests to the services are made using HTTPS. Access to account-related services is managed through authentication, app-scoped data controls, and App Check where configured.</li>
        <li>Google Play, Firebase, and Cloudflare operate their own infrastructure and security controls. Their specific measures are described in their documentation and are not guarantees made by Learning Academy.</li>
      </ul>
      <p>No method of transmission or storage is completely secure. We take reasonable steps appropriate to the app and the information involved, but do not claim that any security measure eliminates all risk or that the app holds a particular security certification.</p>

      <h2 id="retention">10. Data Retention and Secure Deletion</h2>
      <p>
        We retain account and learning information while it is needed to provide the app, maintain your account, resolve
        disputes, protect the service, or meet legal obligations. Retention periods may differ by data type and provider.
        Information stored in provider backups or technical logs may remain for a limited period under the provider's
        retention and deletion processes.
      </p>
      <p data-policy-custom-retention class="policy-custom-content" hidden></p>
      <h3>Account deletion</h3>
      <p>You may request deletion using either available method:</p>
      <ol>
        <li><strong>In-app:</strong> Use the account-deletion option in the app, when available, and follow the confirmation steps.</li>
        <li><strong>By email:</strong> Contact <a data-policy-privacy-email href="mailto:${esc(PRIVACY_EMAIL)}">${esc(PRIVACY_EMAIL)}</a> from the email address associated with your account. Identify the app and state that you are requesting account and personal-data deletion. We may ask for information reasonably necessary to verify the request.</li>
      </ol>
      <p>
        Following a verified request, the app's account-deletion process removes associated account records and user-scoped
        local data that it can identify. Data that must be retained for legal, accounting, security, dispute-resolution,
        or backup purposes may be kept for the period required or permitted by law and then deleted or de-identified.
        Deletion does not automatically cancel an active Google Play subscription; cancel it separately through Google Play.
      </p>

      <h2>11. User Rights, Access, Correction, and Deletion Requests</h2>
      <p>
        Depending on your location and applicable law, you may have rights to request access to, correction of, or deletion
        of personal information, to withdraw consent where processing relies on consent, or to raise an objection or grievance.
        You may correct certain profile details in the app where those controls are available. For other requests, contact us
        using the details in Section 17 and identify the app, account email, and request. We will verify the request and respond
        within the period required by applicable law. Some requests may be limited where retention or processing is required by law.
      </p>

      <h2>12. Children's Privacy</h2>
      <p>
        This application is designed for competitive-examination candidates and is not specifically directed to children.
        We do not knowingly solicit personal information from children for child-directed services. If you are a parent or
        lawful guardian and believe that a child has provided personal information in circumstances that require action,
        contact us so that we can assess the request and take appropriate steps under applicable law.
      </p>

      <h2>13. International Data Transfers</h2>
      <p>
        Google/Firebase and Cloudflare operate services using infrastructure that may process or store information in countries
        other than the country where you use the app. The location can depend on provider, product, project configuration, and
        service operation. Any transfer subject to legal requirements will be handled in accordance with applicable law and
        the relevant provider terms. Provider documentation contains further information about their data locations and
        transfer practices.
      </p>

      <h2>14. Data Breach Management</h2>
      <p>
        If we become aware of a suspected personal-data incident involving services we control, we will assess and investigate
        it, take reasonable steps to contain and remediate it, and notify affected users or authorities where and when required
        by applicable law. Service providers may also have separate incident-response and notification obligations under their
        terms. No online service can promise that an incident will never occur.
      </p>

      <h2>15. Legal Compliance and Regulatory Requirements</h2>
      <p>
        We process information in accordance with applicable privacy, consumer-protection, and information-technology laws,
        including applicable Indian requirements, and respond to valid legal requests. The laws and rights that apply may depend
        on your location and circumstances. Nothing in this Policy limits rights that cannot lawfully be limited.
      </p>

      <h2>16. Policy Updates</h2>
      <p>
        We may revise this Policy when the app, its service providers, or legal requirements change. The latest published version
        will appear at this app's permanent policy URL. We will update the effective date when the policy text is revised. If a
        change materially affects how information is handled, we will provide any notice required by applicable law.
      </p>

      <h2 id="contact">17. Contact Information</h2>
      <p>For privacy, access, correction, deletion, or grievance requests, contact Learning Academy and identify the app and package shown above.</p>
      <div class="contact-grid">
        <div class="contact-card">
          <strong>Developer / Privacy Contact</strong><br/>
          ${esc(DEVELOPER_ENTITY)}<br/>
          Application: ${esc(appName)}<br/>
          Package: <code>${esc(pkg)}</code><br/>
          Jurisdiction: ${esc(JURISDICTION)}
        </div>
        <div class="contact-card">
          <strong>Privacy and Account Deletion</strong><br/>
          Email: <a data-policy-privacy-email href="mailto:${esc(PRIVACY_EMAIL)}">${esc(PRIVACY_EMAIL)}</a>
        </div>
        <div class="contact-card">
          <strong>Grievance and Support</strong><br/>
          Email: <a data-policy-grievance-email href="mailto:${esc(GRIEVANCE_EMAIL)}">${esc(GRIEVANCE_EMAIL)}</a><br/>
          Support phone / WhatsApp: <a data-policy-support-phone href="tel:${esc(SUPPORT_PHONE.replace(/\s+/g, ''))}">${esc(SUPPORT_PHONE)}</a>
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
  <script src="/privacy-policy-sync.js" defer></script>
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
        <td><span class="pill ${e.admobRegistrationStatus === 'CONFIGURED' ? 'pill-mint' : 'pill-amber'}">${esc(e.admobRegistrationStatus)}</span></td>
        <td><span class="pill ${e.adsStatus === 'ADS_ENABLED' ? 'pill-mint' : 'pill-amber'}">${esc(e.adsStatus)}</span></td>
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
            <tr><th>#</th><th>App Name</th><th>Package &amp; App ID</th><th>Required ID Status</th><th>Ad Serving</th><th>Policy</th></tr>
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
const admobRegistry = JSON.parse(fs.readFileSync(ADMOB_PATH, 'utf8'));
const admobById = new Map((admobRegistry.apps || []).map((a) => [a.id, a]));
const admobIdOwners = new Map();
for (const entry of admobRegistry.apps || []) {
  for (const value of [
    entry.admobAppId,
    entry.bannerUnitId,
    entry.interstitialUnitId,
    entry.rewardedUnitId,
    entry.nativeUnitId,
    entry.appOpenUnitId
  ]) {
    const id = String(value || '').trim();
    if (id) admobIdOwners.set(id, (admobIdOwners.get(id) || 0) + 1);
  }
}
const duplicateAdMobIds = new Set(
  [...admobIdOwners.entries()].filter(([, count]) => count > 1).map(([id]) => id)
);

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

  const admobDisclosure = resolveAdMobDisclosure(
    admobEntry,
    admobRegistry.publisherId,
    duplicateAdMobIds
  );
  entries.push({
    serialNumber: entries.length + 1,
    appId: app.id,
    appName: app.name,
    packageName: app.package,
    category: app.category || '',
    languages: languages.join(' + '),
    firebaseProjectId: app.firebaseProjectId || 'android-apps-001',
    admobRegistrationStatus: admobDisclosure.registrationStatus,
    adsStatus: admobDisclosure.adsStatus,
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
  'admob_registration_status',
  'ads_status',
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
      e.admobRegistrationStatus,
      e.adsStatus,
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
