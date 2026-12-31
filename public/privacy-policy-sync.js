(() => {
  const appId = document.querySelector('meta[name="learning-academy-app-id"]')?.content;
  const status = document.querySelector("[data-policy-sync-status]");

  function setText(selector, value) {
    if (!value) return;
    document.querySelectorAll(selector).forEach((element) => {
      element.textContent = value;
      if (element instanceof HTMLAnchorElement) {
        const isPhone = element.hasAttribute("data-policy-support-phone");
        element.href = `${isPhone ? "tel:" : "mailto:"}${isPhone ? value.replace(/[^\d+]/g, "") : value}`;
      }
    });
  }

  function showText(selector, value) {
    const element = document.querySelector(selector);
    if (!element || !value) return;
    element.textContent = value;
    element.hidden = false;
  }

  function report(message) {
    if (status) status.textContent = message;
  }

  async function synchronizePublishedPolicy() {
    if (!appId || !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(appId)) {
      report("The published policy could not be verified because this page has no valid app identifier.");
      return;
    }

    try {
      const response = await fetch(
        `/api/privacy-policy-overrides/${encodeURIComponent(appId)}`,
        { headers: { Accept: "application/json" }, cache: "no-store" }
      );
      if (!response.ok) throw new Error(`Policy update request returned HTTP ${response.status}.`);

      const policy = await response.json();
      if (
        policy.appId !== appId ||
        typeof policy.isPublished !== "boolean" ||
        typeof policy.customIntro !== "string" ||
        typeof policy.customRetentionNote !== "string"
      ) {
        throw new Error("Policy update response did not match the expected app and fields.");
      }

      if (policy.isPublished) {
        showText("[data-policy-custom-intro]", policy.customIntro);
        showText("[data-policy-custom-retention]", policy.customRetentionNote);
        setText("[data-policy-privacy-email]", policy.privacyEmail);
        setText("[data-policy-grievance-email]", policy.grievanceEmail);
        setText("[data-policy-support-phone]", policy.supportPhone);

        if (Number.isFinite(policy.updatedAtMs) && policy.updatedAtMs > 0) {
          const date = new Date(policy.updatedAtMs);
          if (!Number.isNaN(date.getTime())) {
            setText("[data-policy-effective-date]", date.toLocaleDateString("en-US", {
              year: "numeric",
              month: "long",
              day: "numeric"
            }));
          }
        }
        report("Latest published policy update loaded.");
      } else {
        report("No Admin Panel customization is published; the current app policy is displayed.");
      }
    } catch (error) {
      console.error("Could not synchronize the latest published privacy-policy update.", error);
      report("The latest published update could not be verified. The deployed policy text is shown.");
    }
  }

  synchronizePublishedPolicy();
})();
