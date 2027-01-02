package com.example.model

import java.util.UUID

enum class LegalDocType(val id: String, val title: String, val icon: String, val category: String) {
    PRIVACY_POLICY("privacy_policy", "Privacy Policy", "Shield", "Core Legal"),
    TERMS_CONDITIONS("terms_conditions", "Terms & Conditions", "Assignment", "Core Legal"),
    REFUND_CANCELLATION("refund_policy", "Refund & Cancellation Policy", "CurrencyExchange", "Financial"),
    SUBSCRIPTION_TERMS("subscription_terms", "Subscription & Billing Policy", "Star", "Financial"),
    DISCLAIMER("disclaimer", "Disclaimer", "Info", "Regulatory"),
    COPYRIGHT_POLICY("copyright_policy", "Copyright / Intellectual Property", "Copyright", "Intellectual Property"),
    REPORTING_POLICY("reporting_policy", "Content / Question Reporting", "Flag", "Operational"),
    CONTACT_US("contact_us", "Contact Us", "ContactSupport", "Support"),
    FAQ("faq", "Frequently Asked Questions", "Quiz", "Support"),
    HELP_CENTER("help_center", "Help Center", "Help", "Support"),
    ABOUT_US("about_us", "About Us", "Business", "Corporate"),
    SHIPPING_DELIVERY("shipping_policy", "Shipping & Digital Delivery Policy", "LocalShipping", "Financial"),
    COOKIE_POLICY("cookie_policy", "Cookie & Tracking Policy", "Cookie", "Privacy"),
    SECURITY_COMPLIANCE("security_compliance", "Security & Data Protection Policy", "Security", "Security"),
    ACADEMIC_INTEGRITY("academic_integrity", "Academic Integrity Policy", "School", "Academic"),
    GRIEVANCE_POLICY("grievance_policy", "Grievance Redressal Policy", "Gavel", "Compliance"),
    ACCEPTABLE_USE("acceptable_use", "Acceptable Use Policy", "CheckCircle", "Core Legal"),
    DATA_DELETION("data_deletion", "Data Deletion & Retention Policy", "Delete", "Privacy"),
    THIRD_PARTY_DISCLOSURE("third_party_disclosure", "Third-Party Disclosure & SDK Governance", "Hub", "Privacy"),
    AML_FINANCIAL_POLICY("aml_financial_policy", "AML & Financial Compliance Policy", "AccountBalance", "Financial"),
    IP_INFRINGEMENT_NOTICE("ip_infringement_notice", "Intellectual Property Infringement Notice", "Gavel", "Intellectual Property"),
    EDUCATOR_PARTNER_AGREEMENT("educator_partner_agreement", "Educator & Content Partner Agreement", "Work", "Corporate"),
    STUDENT_CODE_OF_CONDUCT("student_code_of_conduct", "Student Code of Conduct", "Person", "Academic"),
    API_DEVELOPER_TERMS("api_developer_terms", "API & Developer Terms of Service", "Code", "Technical"),

    // NEW: Additional types for the 24 legal pages
    CONSUMER_PROTECTION("consumer_protection", "Consumer Rights & Protection", "Shield", "Compliance"),
    COMPLAINT_RESOLUTION("complaint_resolution", "Customer Complaint Resolution", "Gavel", "Compliance"),
    DIGITAL_CONTENT_USAGE("digital_content_usage", "Digital Content Usage Policy", "FileText", "Digital Services"),
    EDUCATIONAL_LICENSING("educational_licensing", "Educational Content Licensing Policy", "Book", "Digital Services"),
    MOCK_TEST_RULES("mock_test_rules", "Mock Test & Examination Rules", "Quiz", "Digital Services"),
    FAIR_USAGE_POLICY("fair_usage_policy", "Fair Usage Policy", "CheckCircle", "Digital Services"),
    PLATFORM_AVAILABILITY("platform_availability", "Platform Availability & Service Continuity", "Globe", "Digital Services"),
    LEGAL_NOTICES("legal_notices", "Legal Notices", "Gavel", "Legal Contact"),
    GRIEVANCE_OFFICER_DETAILS("grievance_officer_details", "Grievance Officer Details", "Person", "Legal Contact"),
    POLICY_UPDATES_REVISIONS("policy_updates_revisions", "Policy Updates & Revision History", "Clock", "Legal Contact"),
    LEGAL_COMPLIANCE_STATEMENT("legal_compliance_statement", "Legal Compliance Statement", "Shield", "Legal Contact"),
    SUBSCRIPTION_CANCELLATION("subscription_cancellation", "Subscription Cancellation Policy", "Star", "Financial"),
    PAYMENT_DISPUTE_RESOLUTION("payment_dispute_resolution", "Payment Dispute Resolution", "CurrencyExchange", "Financial"),
    REFUND_ESCALATION_PROCEDURE("refund_escalation_procedure", "Refund Escalation Procedure", "ArrowUpRight", "Financial"),
    THIRD_PARTY_SERVICES_DISCLOSURE("third_party_services_disclosure", "Third-Party Services Disclosure", "Hub", "Privacy"),
    COPYRIGHT_INTELLECTUAL_PROPERTY("copyright_intellectual_property", "Copyright & Intellectual Property Policy", "Copyright", "Intellectual Property"),
    TERMS_CONDITIONS_SECONDARY("terms_conditions_secondary", "Terms & Conditions (Secondary)", "Assignment", "Core Legal");
}

enum class LegalDocStatus(val code: String, val label: String) {
    DRAFT("DRAFT", "Draft"),
    PUBLISHED("PUBLISHED", "Published"),
    SCHEDULED("SCHEDULED", "Scheduled"),
    ARCHIVED("ARCHIVED", "Archived");

    companion object {
        fun fromCode(raw: String?): LegalDocStatus {
            return entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: DRAFT
        }
    }
}

data class LegalRevision(
    val revisionId: String = UUID.randomUUID().toString(),
    val version: String,
    val title: String,
    val content: String,
    val publishedAtMs: Long = System.currentTimeMillis(),
    val effectiveDateMs: Long = System.currentTimeMillis(),
    val adminEmail: String = "admin@learning-academy.in",
    val status: String = "PUBLISHED"
)

data class LegalDocument(
    val id: String = UUID.randomUUID().toString(),
    val type: LegalDocType,
    val title: String,
    val content: String,
    val version: String = "1.0",
    val legalStatus: LegalDocStatus = LegalDocStatus.PUBLISHED,
    val effectiveDateMs: Long = System.currentTimeMillis(),
    val scheduledPublishTimeMs: Long? = null,
    val mappedAppIds: List<String> = emptyList(), // Empty means Global (all 264 apps)
    val isEnabled: Boolean = true,
    val order: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis(),
    val bgGradientStart: String? = null,
    val bgGradientEnd: String? = null,
    val accentColorHex: String? = null,
    val iconName: String? = null,
    val isPublished: Boolean = true,
    val sectionsJson: String? = null,
    val socialLinksJson: String? = null,
    val draftContent: String? = null,
    val draftSectionsJson: String? = null,
    val draftTitle: String? = null,
    val revisionHistoryJson: String? = null
)

data class SupportFaq(
    val id: String = UUID.randomUUID().toString(),
    val question: String,
    val answer: String,
    val mappedAppIds: List<String> = emptyList(),
    val isEnabled: Boolean = true,
    val order: Int = 0
)

data class ContactInfo(
    val id: String = UUID.randomUUID().toString(),
    val appId: String,
    val supportEmail: String = "sobhadhanaraju1@gmail.com",
    val supportPhone: String = "+91 94935 12768",
    val website: String = "https://appscprep.com",
    val address: String,
    val businessName: String,
    val whatsappNumber: String? = null,
    val grievanceOfficerName: String = "Learning Academy Compliance & Grievance Officer",
    val grievanceOfficerEmail: String = "grievance@learning-academy.in",
    val grievanceOfficerPhone: String = "+91 94935 12768",
    val grievanceSubmissionInstructions: String = "Submit grievances via email with transaction ID or candidate ticket reference."
)

data class LegalAcceptanceRecord(
    val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val agreementId: String,
    val agreementTitle: String,
    val version: String,
    val acceptedAtMs: Long = System.currentTimeMillis(),
    val deviceInfo: String = "Android Device"
)

data class PrivacyConsentState(
    val userId: String = "",
    val analyticsConsent: Boolean = true,
    val marketingConsent: Boolean = false,
    val dataProcessingConsent: Boolean = true,
    val lastUpdatedMs: Long = System.currentTimeMillis(),
    val isWithdrawn: Boolean = false
)

data class LegalRequest(
    val requestId: String = UUID.randomUUID().toString(),
    val referenceNumber: String = "REQ-${(1000..9999).random()}",
    val userId: String,
    val userEmail: String,
    val requestType: String, // DATA_ACCESS, DATA_CORRECTION, DATA_DELETION, LEGAL_INQUIRY, COPYRIGHT_NOTICE
    val details: String,
    val status: String = "PENDING", // PENDING, PROCESSING, RESOLVED, REJECTED
    val createdAtMs: Long = System.currentTimeMillis(),
    val resolutionNotes: String = ""
)

data class GrievanceRecord(
    val grievanceId: String = UUID.randomUUID().toString(),
    val ticketNumber: String = "GRV-${(1000..9999).random()}",
    val userId: String,
    val complainantName: String,
    val category: String, // Billing, Academic, Privacy, Copyright, Other
    val description: String,
    val status: String = "LOGGED", // LOGGED, UNDER_REVIEW, RESOLVED
    val officerName: String = "Learning Academy Compliance Officer",
    val createdAtMs: Long = System.currentTimeMillis(),
    val resolutionNotes: String = ""
)
