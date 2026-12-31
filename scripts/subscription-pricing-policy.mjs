export const PLAN_IDS = ["1_month", "3_months", "6_months", "12_months"];

export const PRICING_TIERS = {
  "Tier 1": {
    description:
      "UPSC and state civil services, PSC Group 1/Class 1, and senior officer examinations",
    prices: [399, 1099, 1999, 3299],
    listPrices: [399, 1197, 2394, 4788],
  },
  "Tier 2": {
    description:
      "PSC Group 2/Group B and equivalent departmental or enforcement officer examinations",
    prices: [299, 799, 1499, 2499],
    listPrices: [299, 897, 1794, 3588],
  },
  "Tier 3": {
    description:
      "Group 3/4, SSC/railway, teaching eligibility, and comparable recruitment examinations",
    prices: [199, 549, 999, 1699],
    listPrices: [199, 597, 1194, 2388],
  },
  "Tier 4": {
    description:
      "Constable, forest guard/watcher, Group D/MTS, and other basic entry-level recruitment examinations",
    prices: [149, 399, 699, 1199],
    listPrices: [149, 447, 894, 1788],
  },
};

const TIER_1_APP_IDS = new Set([
  "andhra-pradesh-appsc-group-1",
  "telangana-tgpsc-group-1",
  "karnataka-kpsc-group-a",
  "tamil-nadu-tnpsc-group-1",
  "gujarat-gpsc-class-1",
  "rajasthan-rpsc-ras",
  "uttar-pradesh-uppsc-pcs",
  "bihar-bpsc-cce",
  "odisha-opsc-ocs",
  "west-bengal-wbpsc-wbcs",
  "madhya-pradesh-mppsc-state-service",
  "madhya-pradesh-mpesb-group-1",
  "chhattisgarh-cgpsc-state-service",
  "jharkhand-jpsc-civil-services",
  "haryana-hpsc-hcs",
  "punjab-ppsc-pcs",
  "himachal-pradesh-hppsc-hpas",
  "uttarakhand-ukpsc-pcs",
  "assam-apsc-cce",
  "arunachal-pradesh-appsc-civil-services",
  "manipur-manipur-psc",
  "meghalaya-meghalaya-psc",
  "mizoram-mizoram-psc",
  "nagaland-npsc",
  "tripura-tpsc",
  "sikkim-spsc",
  "goa-gpsc",
  "central-upsc-upsc-civil-services",
]);

const TIER_2_APP_IDS = new Set([
  "andhra-pradesh-appsc-group-2",
  "telangana-tgpsc-group-2",
  "tamil-nadu-tnpsc-group-2",
  "gujarat-gpsc-class-2",
  "karnataka-kpsc-group-b",
  "maharashtra-mpsc-group-b",
  "madhya-pradesh-mpesb-group-2",
  "uttar-pradesh-uppsc-ro-aro",
  "madhya-pradesh-mppsc-forest-service",
  "andhra-pradesh-ap-panchayat-secretary",
  "karnataka-karnataka-forest-officer",
  "andhra-pradesh-ap-forest-section-officer",
  "telangana-telangana-forest-section-officer",
  "odisha-odisha-forest-ranger",
  "assam-assam-forest-ranger",
  "kerala-kerala-excise-officer",
  "central-other-central-epfo",
]);

const TIER_4_APP_IDS = new Set([
  "andhra-pradesh-ap-forest-beat-officer",
  "telangana-telangana-forest-beat-officer",
]);

const TIER_2_PATTERN =
  /(?:group[- ]?(?:2|ii)\b|group[- ]b\b|class[- ]2\b|police[- ]si\b|police[- ]sub.?inspector\b|rpf[- ]si\b|sub.?inspector\b|forest[- ](?:ranger|officer|section[- ]officer)\b|excise[- ]officer\b|panchayat[- ]development[- ]officer\b|uppsc[- ]ro[- ]aro\b|gujarat[- ]psi\b|central[- ]other[- ]central[- ]epfo\b)/i;

const TIER_4_PATTERN =
  /(?:constable\b|head[- ]constable\b|forest[- ](?:guard|watcher|beat[- ]officer)\b|group[- ]d\b|ssc[- ]mts\b|rpf[- ]constable\b|10th[- ]level\b|plus[- ]two\b|\bldc\b|\blgs\b|junior[- ]assistant\b|postal[- ]assistant\b)/i;

export function classifyPricingTier(app) {
  const id = String(app?.id || "").trim();
  const evidence = `${id} ${String(app?.name || "")}`;
  if (TIER_1_APP_IDS.has(id)) return "Tier 1";
  if (TIER_2_APP_IDS.has(id) || TIER_2_PATTERN.test(evidence)) return "Tier 2";
  if (TIER_4_APP_IDS.has(id) || TIER_4_PATTERN.test(evidence)) return "Tier 4";
  return "Tier 3";
}

export function getExamCategory(app, tier = classifyPricingTier(app)) {
  const id = String(app?.id || "").trim();
  const evidence = `${id} ${String(app?.name || "")}`;
  if (/upsc.*civil-services/i.test(id)) return "National civil services";
  if (tier === "Tier 1") {
    if (/group[- ]?1|class[- ]?1/i.test(evidence)) return "State PSC Group 1/Class 1 services";
    if (/group[- ]?a\b/i.test(evidence)) return "State PSC Group A executive services";
    return "State civil services and senior PSC recruitment";
  }
  if (tier === "Tier 2") {
    if (/group[- ]?(?:2|ii)\b/i.test(evidence)) return "State PSC Group 2 officer examination";
    if (/group[- ]b\b|class[- ]2\b/i.test(evidence)) return "Group B/Class 2 officer recruitment";
    if (/police[- ]si\b|sub.?inspector\b|rpf[- ]si\b|gujarat[- ]psi\b/i.test(evidence)) {
      return "Police Sub-Inspector officer recruitment";
    }
    if (/forest[- ](?:ranger|officer|section[- ]officer)\b/i.test(evidence)) {
      return "Forest officer and ranger recruitment";
    }
    if (/epfo/i.test(evidence)) return "Central EPFO recruitment";
    if (/excise[- ]officer|panchayat[- ]development[- ]officer|uppsc[- ]ro[- ]aro/i.test(evidence)) {
      return "Departmental officer and review-service recruitment";
    }
  }
  if (tier === "Tier 4") {
    if (/constable|head[- ]constable/i.test(evidence)) return "Police and security constable recruitment";
    if (/forest[- ](?:guard|watcher|beat[- ]officer)/i.test(evidence)) {
      return "Forest guard, watcher, and field-entry recruitment";
    }
    if (/group[- ]d|ssc[- ]mts|rpf[- ]constable|postal[- ]assistant|junior[- ]assistant|\bldc\b|\blgs\b|10th[- ]level|plus[- ]two/i.test(evidence)) {
      return "Basic clerical, Group D, MTS, and entry-level recruitment";
    }
  }
  if (/group[- ]?[34]\b|group[- ](?:3|4)\b/i.test(evidence)) {
    return "State PSC Group 3/4 recruitment";
  }
  if (/ssc|rrb|railway/i.test(evidence)) return "Central SSC and railway recruitment";
  if (/teacher|tet\b|tait\b|trb\b|stet\b/i.test(evidence)) {
    return "Teaching eligibility and teacher recruitment";
  }
  if (/police|forest/i.test(evidence)) return "State specialist and public-service recruitment";
  return "State/central staff-selection and specialist recruitment";
}

export function getPlanPricing(tier, planId) {
  const planIndex = PLAN_IDS.indexOf(planId);
  const tierPricing = PRICING_TIERS[tier];
  if (planIndex < 0 || !tierPricing) {
    throw new Error(`Unsupported pricing tier/plan mapping: ${tier}/${planId}`);
  }
  return {
    priceInr: tierPricing.prices[planIndex],
    listPriceInr: tierPricing.listPrices[planIndex],
  };
}
