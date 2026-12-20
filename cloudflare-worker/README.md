# Learning App Cloudflare Worker (`learning-app-api`)

Connects your Firebase project with your 3 Cloudflare R2 buckets:

| Binding | Bucket Name | Purpose | Access |
|---|---|---|---|
| `ASSETS_BUCKET` | `learning-app-assets` | Images, Posters, Card Artwork, Avatars | Public CDN (`https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev`) |
| `CONTENT_BUCKET` | `learning-app-content` | MCQ JSON packages | Cloudflare Edge CDN (`/content/<key>`) |
| `DOCUMENTS_BUCKET` | `learning-app-documents` | Study & Current Affairs PDFs | **Private R2** — Active Subscription students & Admin only (`/documents/<key>`) |

## Quick Deploy (Cloudflare Dashboard — No CLI Needed)

1. Open **Cloudflare Dashboard → Workers & Pages → `learning-app-api` → Settings → Bindings** and add 3 **R2 bucket** bindings:
   - `ASSETS_BUCKET` → `learning-app-assets`
   - `CONTENT_BUCKET` → `learning-app-content`
   - `DOCUMENTS_BUCKET` → `learning-app-documents`
2. Under **Settings → Variables and Secrets**, add these plain-text variables (same values as `wrangler.toml`):
   - `FIREBASE_PROJECT_ID` = `android-apps-001`
   - `FIRESTORE_DATABASE_ID` = `(default)`
   - `ADMIN_APP_ID` (లేదా `DEFAULT_APP_ID`) = `andhra-pradesh-appsc-group-2`
   - `PUBLIC_ASSETS_URL` = `https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev` (లేదా మీ Custom Domain / R2.dev URL)
   - `ADMIN_UID` = `` (లేదా ఖాళీగా ఉంచండి)
   - `FIREBASE_TENANT_ID` = `APPSC-Group-2-ll5o9`
   - `ADMIN_EMAILS` = `sobhadhanaraju1@gmail.com,sobhadhanaraju0@gmail.com`
3. Click **Edit code**, paste `cloudflare-worker/src/index.js`, and click **Deploy**.

## Secrets (Cloudflare Dashboard — Never Commit to Code)

Add encrypted **Secret** under **Settings → Variables and Secrets → Add → Secret**:
- `GEMINI_API_KEY` = Your Google Gemini API key (used exclusively server-side by `/api/voice/tutor`)

## Or Deploy via Wrangler CLI

```bash
cd cloudflare-worker
npx wrangler secret put GEMINI_API_KEY
npx wrangler deploy
```

## Image Upload Validation

`POST /api/upload/asset` accepts JPEG, PNG, and WebP files, verifies that the declared content type
matches the image signature, enforces the 25 MB asset limit (5 MB for profile images), and confirms
the object exists in R2 with the expected size before returning a public URL. Upload failures return
an explicit storage error instead of a success-shaped response.

Run the Worker upload checks locally with Node.js. The tests use a mocked in-memory R2 binding:

```bash
node --test test/upload.test.mjs
```

## Private PDF Uploads

Study PDFs are stored only in `DOCUMENTS_BUCKET`; upload endpoints require an authorized Firebase
Admin token. Files up to 95 MB use a single request, while larger PDFs use verified multipart uploads
up to 3 GB. The Worker verifies the stored object before reporting success. Returned `/documents/<key>`
URLs are protected Worker routes—not public R2 or Firebase download URLs—and require an authorized
Admin or an active subscription for the matching exam app.
