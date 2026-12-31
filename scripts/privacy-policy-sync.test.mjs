import assert from 'node:assert/strict';
import fs from 'node:fs';
import test from 'node:test';
import vm from 'node:vm';

const syncScript = fs.readFileSync(
  new URL('../public/privacy-policy-sync.js', import.meta.url),
  'utf8'
);

class MockAnchor {
  constructor(attributeName) {
    this.attributeName = attributeName;
    this.textContent = '';
    this.href = '';
  }

  hasAttribute(name) {
    return name === this.attributeName;
  }
}

function createDocument() {
  const nodes = {
    appId: { content: 'andhra-pradesh-ap-dsc' },
    status: { textContent: '' },
    intro: { textContent: '', hidden: true },
    retention: { textContent: '', hidden: true },
    effectiveDate: { textContent: 'December 30, 2026' },
    privacyEmails: [
      new MockAnchor('data-policy-privacy-email'),
      new MockAnchor('data-policy-privacy-email')
    ],
    grievanceEmail: [new MockAnchor('data-policy-grievance-email')],
    supportPhone: [new MockAnchor('data-policy-support-phone')]
  };
  return {
    nodes,
    document: {
      querySelector(selector) {
        return {
          'meta[name="learning-academy-app-id"]': nodes.appId,
          '[data-policy-sync-status]': nodes.status,
          '[data-policy-custom-intro]': nodes.intro,
          '[data-policy-custom-retention]': nodes.retention,
          '[data-policy-effective-date]': nodes.effectiveDate
        }[selector] || null;
      },
      querySelectorAll(selector) {
        return {
          '[data-policy-privacy-email]': nodes.privacyEmails,
          '[data-policy-grievance-email]': nodes.grievanceEmail,
          '[data-policy-support-phone]': nodes.supportPhone,
          '[data-policy-effective-date]': [nodes.effectiveDate]
        }[selector] || [];
      }
    }
  };
}

async function runSync(policyResponse) {
  const { document, nodes } = createDocument();
  vm.runInNewContext(syncScript, {
    document,
    HTMLAnchorElement: MockAnchor,
    fetch: async (url, options) => {
      assert.equal(url, '/api/privacy-policy-overrides/andhra-pradesh-ap-dsc');
      assert.equal(options.cache, 'no-store');
      return policyResponse;
    },
    console: { error() {} },
    encodeURIComponent,
    Date,
    Number
  });
  await new Promise((resolve) => setTimeout(resolve, 0));
  return nodes;
}

test('applies published policy overrides as text and updates contact links', async () => {
  const nodes = await runSync({
    ok: true,
    async json() {
      return {
        appId: 'andhra-pradesh-ap-dsc',
        isPublished: true,
        updatedAtMs: 1_800_000_000_000,
        customIntro: '<script>not markup</script>',
        customRetentionNote: 'Published retention detail',
        privacyEmail: 'privacy@example.test',
        grievanceEmail: 'grievance@example.test',
        supportPhone: '+91 94935 12768'
      };
    }
  });

  assert.equal(nodes.intro.textContent, '<script>not markup</script>');
  assert.equal(nodes.intro.hidden, false);
  assert.equal(nodes.retention.textContent, 'Published retention detail');
  assert.equal(nodes.privacyEmails[0].href, 'mailto:privacy@example.test');
  assert.equal(nodes.grievanceEmail[0].href, 'mailto:grievance@example.test');
  assert.equal(nodes.supportPhone[0].href, 'tel:+919493512768');
  assert.equal(nodes.status.textContent, 'Latest published policy update loaded.');
  assert.notEqual(nodes.effectiveDate.textContent, 'December 30, 2026');
});

test('reports synchronization failures instead of silently implying a current policy', async () => {
  const nodes = await runSync({ ok: false, status: 503 });
  assert.match(nodes.status.textContent, /could not be verified/);
});
