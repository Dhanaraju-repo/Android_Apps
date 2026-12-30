#!/usr/bin/env node
/**
 * Dry-run / opt-in helper to stamp `isFree: true` on questions belonging to each app's
 * first academic Subject (Option 1 server-side Freemium + VIP access model).
 *
 * SAFE BY DEFAULT: never writes to Firestore unless `--apply` is explicitly passed.
 * Never deletes any question or modifies any VIP subject.
 */
import { execSync } from "node:child_process";

const apply = process.argv.includes("--apply");
const appIdx = process.argv.indexOf("--app");
const targetApp = appIdx !== -1 && process.argv[appIdx + 1] ? process.argv[appIdx + 1].trim() : "andhra-pradesh-appsc-group-2";
const subjectIdx = process.argv.indexOf("--free-subject-id");
const explicitFreeSubjectId = subjectIdx !== -1 && process.argv[subjectIdx + 1] ? process.argv[subjectIdx + 1].trim() : "";

const token = execSync("gcloud auth print-access-token --quiet", { encoding: "utf8" }).trim();
const headers = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };
const base = "https://firestore.googleapis.com/v1/projects/android-apps-001/databases/(default)/documents";

function fval(f) {
  if (!f) return undefined;
  if ("stringValue" in f) return f.stringValue;
  if ("booleanValue" in f) return f.booleanValue;
  if ("integerValue" in f) return Number(f.integerValue);
  return undefined;
}

async function listAll(path) {
  const docs = [];
  let pageToken = "";
  while (true) {
    const r = await fetch(`${base}/${path}?pageSize=200${pageToken ? `&pageToken=${encodeURIComponent(pageToken)}` : ""}`, { headers });
    const j = await r.json();
    if (!r.ok) throw new Error(`${r.status}: ${j.error?.message}`);
    if (j.documents) docs.push(...j.documents);
    if (!j.nextPageToken) break;
    pageToken = j.nextPageToken;
  }
  return docs;
}

async function main() {
  const subjects = await listAll(`apps/${targetApp}/syllabus`);
  const academic = subjects
    .filter((d) => !d.name.endsWith("subj-current-affairs"))
    .sort((a, b) => (fval(a.fields?.displayOrder) ?? 0) - (fval(b.fields?.displayOrder) ?? 0));
  const freeSubjId = explicitFreeSubjectId || academic[0]?.name.split("/").pop() || "";
  if (!freeSubjId) throw new Error(`No academic subject found for ${targetApp}`);

  const questions = await listAll(`apps/${targetApp}/questions`);
  let toMarkFree = 0;
  let toMarkVip = 0;
  const targets = [];
  for (const q of questions) {
    const sid = fval(q.fields?.subjectId) || "";
    const curIsFree = fval(q.fields?.isFree);
    const desired = sid === freeSubjId;
    if (desired) toMarkFree++;
    else toMarkVip++;
    if (curIsFree !== desired) targets.push({ name: q.name, desired });
  }

  console.log(JSON.stringify({
    mode: apply ? "APPLY" : "DRY_RUN",
    appId: targetApp,
    freeSubjectId: freeSubjId,
    freeSubjectName: fval(academic.find((d) => d.name.endsWith(freeSubjId))?.fields?.name) || "",
    totalQuestions: questions.length,
    wouldBeFree: toMarkFree,
    wouldBeVip: toMarkVip,
    docsNeedingUpdate: targets.length,
  }, null, 2));

  if (!apply) {
    console.log("DRY-RUN complete. Pass --apply (and optionally --free-subject-id <id>) to update Firestore.");
    return;
  }

  let updated = 0;
  for (const t of targets) {
    const url = `https://firestore.googleapis.com/v1/${t.name}?updateMask.fieldPaths=isFree`;
    const r = await fetch(url, {
      method: "PATCH",
      headers,
      body: JSON.stringify({ fields: { isFree: { booleanValue: t.desired } } }),
    });
    if (!r.ok) throw new Error(`Failed patching ${t.name}: ${r.status}`);
    updated++;
  }
  console.log(`Updated ${updated} question document(s).`);
}

main().catch((e) => { console.error(e); process.exit(1); });
