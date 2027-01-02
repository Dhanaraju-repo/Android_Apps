"use strict";

const OVERRIDE_DOC_PREFIX = "privacy_policy_override__";
const APP_ID_RE = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

function publicText(value, maxLength) {
  return typeof value === "string" ? value.trim().slice(0, maxLength) : "";
}

function createPrivacyPolicyOverrideHandler({ db }) {
  if (!db || typeof db.collection !== "function") {
    throw new TypeError("A Firestore database instance is required.");
  }

  return async function privacyPolicyOverrideHandler(req, res) {
    res.set("Cache-Control", "no-store, max-age=0");
    res.set("X-Content-Type-Options", "nosniff");

    if (req.method !== "GET") {
      res.set("Allow", "GET").status(405).json({ error: "Method not allowed." });
      return;
    }

    const pathSegments = String(req.path || "").split("/").filter(Boolean);
    const appId = pathSegments[2] || "";
    if (
      pathSegments.length !== 3 ||
      pathSegments[0] !== "api" ||
      pathSegments[1] !== "privacy-policy-overrides" ||
      !APP_ID_RE.test(appId)
    ) {
      res.status(400).json({ error: "A valid app ID is required." });
      return;
    }

    try {
      const snapshot = await db
        .collection("global_admin_configs")
        .doc(`${OVERRIDE_DOC_PREFIX}${appId}`)
        .get();
      const data = snapshot.exists ? snapshot.data() || {} : {};
      const isPublished = data.isPublished !== false;

      res.status(200).json({
        appId,
        isPublished,
        updatedAtMs: isPublished && Number.isFinite(data.updatedAtMs)
          ? data.updatedAtMs
          : null,
        customIntro: isPublished ? publicText(data.customIntro, 4000) : "",
        customRetentionNote: isPublished ? publicText(data.customRetentionNote, 4000) : "",
        privacyEmail: isPublished ? publicText(data.privacyEmail, 320) : "",
        grievanceEmail: isPublished ? publicText(data.grievanceEmail, 320) : "",
        supportPhone: isPublished ? publicText(data.supportPhone, 40) : ""
      });
    } catch (error) {
      console.error("Unable to retrieve a published privacy-policy override.", {
        appId,
        error
      });
      res.status(503).json({ error: "The latest policy update is temporarily unavailable." });
    }
  };
}

module.exports = {
  APP_ID_RE,
  createPrivacyPolicyOverrideHandler
};
