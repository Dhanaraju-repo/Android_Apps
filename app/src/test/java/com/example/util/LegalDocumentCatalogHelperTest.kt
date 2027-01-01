package com.example.util

import com.example.model.LegalDocType
import com.example.model.LegalDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalDocumentCatalogHelperTest {

    private fun baseDefaults(): List<LegalDocument> =
        LegalDocumentCatalogHelper.canonicalDisplayOrder.mapIndexed { idx, type ->
            LegalDocument(
                id = "default_${type.id}",
                type = type,
                title = type.title,
                content = "Formal policy text for ${type.title}.",
                isEnabled = true,
                isPublished = true,
                mappedAppIds = emptyList(),
                order = idx
            )
        }

    @Test
    fun includesAllRequiredDistinctLegalDocumentsWithoutHelpCenter() {
        val resolved = LegalDocumentCatalogHelper.consolidateApprovedForApp(
            configuredDocs = emptyList(),
            defaultDocs = baseDefaults(),
            activeAppId = "andhra-pradesh-appsc-group-2"
        )
        assertEquals(14, resolved.size)
        assertEquals(
            LegalDocumentCatalogHelper.canonicalDisplayOrder,
            resolved.map { it.type }
        )
        assertFalse(resolved.any { it.type == com.example.model.LegalDocType.HELP_CENTER })
    }

    @Test
    fun consolidatesAliasDuplicatesWithoutLosingDistinctPolicies() {
        val dupTerms = LegalDocument(
            id = "custom_terms_secondary",
            type = LegalDocType.TERMS_CONDITIONS_SECONDARY,
            title = "Updated Terms & Conditions",
            content = "Consolidated terms text.",
            isEnabled = true,
            isPublished = true,
            lastUpdated = 5000L
        )
        val distinctCopyright = LegalDocument(
            id = "custom_copyright",
            type = LegalDocType.COPYRIGHT_POLICY,
            title = "Copyright Policy",
            content = "Distinct copyright text.",
            isEnabled = true,
            isPublished = true,
            lastUpdated = 6000L
        )
        val resolved = LegalDocumentCatalogHelper.consolidateApprovedForApp(
            configuredDocs = listOf(dupTerms, distinctCopyright),
            defaultDocs = baseDefaults(),
            activeAppId = "andhra-pradesh-appsc-group-2"
        )
        val termsCount = resolved.count { it.type == LegalDocType.TERMS_CONDITIONS }
        assertEquals(1, termsCount)
        assertEquals("Updated Terms & Conditions", resolved.first { it.type == LegalDocType.TERMS_CONDITIONS }.title)
        assertTrue(resolved.any { it.type == LegalDocType.COPYRIGHT_POLICY })
    }

    @Test
    fun enforcesAppIsolationAndHidesDisabledOrDraftDocuments() {
        val appADisabled = LegalDocument(
            id = "override_cookie_a",
            type = LegalDocType.COOKIE_POLICY,
            title = "Cookie Policy",
            content = "Hidden for app A.",
            mappedAppIds = listOf("app-a"),
            isEnabled = false,
            isPublished = true,
            lastUpdated = 9000L
        )
        val appBDraft = LegalDocument(
            id = "override_disclaimer_b",
            type = LegalDocType.DISCLAIMER,
            title = "Draft Disclaimer",
            content = "Draft for app B.",
            mappedAppIds = listOf("app-b"),
            isEnabled = true,
            isPublished = false,
            lastUpdated = 9000L
        )
        val resA = LegalDocumentCatalogHelper.consolidateApprovedForApp(
            configuredDocs = listOf(appADisabled, appBDraft),
            defaultDocs = baseDefaults(),
            activeAppId = "app-a"
        )
        assertFalse(resA.any { it.type == LegalDocType.COOKIE_POLICY })
        assertTrue(resA.any { it.type == LegalDocType.DISCLAIMER })

        val resB = LegalDocumentCatalogHelper.consolidateApprovedForApp(
            configuredDocs = listOf(appADisabled, appBDraft),
            defaultDocs = baseDefaults(),
            activeAppId = "app-b"
        )
        assertTrue(resB.any { it.type == LegalDocType.COOKIE_POLICY })
        assertFalse(resB.any { it.type == LegalDocType.DISCLAIMER })
    }

    @Test
    fun generatesUniqueDrawerIdsMatchingEachDocType() {
        val docs = LegalDocumentCatalogHelper.consolidateApprovedForApp(
            configuredDocs = emptyList(),
            defaultDocs = baseDefaults(),
            activeAppId = "andhra-pradesh-appsc-group-2"
        )
        val items = docs.mapIndexed { idx, d -> LegalDocumentCatalogHelper.toDrawerMenuItem(d, idx) }
        assertEquals(items.size, items.map { it.id }.toSet().size)
        assertTrue(items.all { it.sectionKey == "LEGAL_SUPPORT" && it.id.startsWith("legal_") })
    }
}
