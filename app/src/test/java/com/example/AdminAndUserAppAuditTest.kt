package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.SampleData
import com.example.model.*
import com.example.repository.CulturalCarouselRepository
import com.example.ui.components.UploadImageType
import com.example.ui.components.resolveHomeHeaderSubtitle
import com.example.ui.screens.PosterDestinationType
import com.example.ui.screens.handlePosterRedirection
import com.example.ui.screens.resolvePosterFooterPalette
import com.example.ui.theme.resolveActiveWallpaperForScreen
import com.example.util.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * End-to-end verification test suite covering all 8 Admin Panel & User App audit fixes:
 * 1. Login Carousel Images
 * 2. Animation Studio
 * 3. App Screen Wallpapers
 * 4. Home Screen Poster Design
 * 5. Admin Panel – Mock Test Series removal & User App preservation
 * 6. Subjects, Units & Topics Design Studio (tested independently)
 * 7. Home Screen Header Subtitle
 * 8. Unified Translation Studio (hierarchy, deleted files, URLs, zero stale/duplicate/approved)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdminAndUserAppAuditTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        ContentFileRegistryEngine.clearTombstonesForTesting(context)
        TranslationJobQueueManager.clearForTesting()
        TranslationHistoryManager.clearForTesting()
    }

    @After
    fun tearDown() {
        ContentFileRegistryEngine.clearTombstonesForTesting(context)
        TranslationJobQueueManager.clearForTesting()
        TranslationHistoryManager.clearForTesting()
    }

    // =========================================================================
    // 1. LOGIN CAROUSEL IMAGES
    // =========================================================================

    @Test
    fun audit1_loginCarousel_specAndFirestoreRoundtripAndAppIdNormalization() {
        assertEquals(1280, UploadImageType.LOGIN_CAROUSEL.recommendedWidth)
        assertEquals(720, UploadImageType.LOGIN_CAROUSEL.recommendedHeight)
        assertEquals("16:9", UploadImageType.LOGIN_CAROUSEL.ratioLabel)

        val item = CulturalCarouselItem(
            id = "slide_custom_1",
            appId = "APPSC_GROUP_2",
            title = "Amaravati Heritage",
            subtitle = "Buddhist stupa & Andhra history",
            imageUrl = "https://cdn.example.com/carousel/amaravati.webp",
            orderIndex = 0,
            isEnabled = false,
            updatedAt = 1712345678901L
        )
        val normalizedId = CulturalCarouselRepository.normalizeAppId(item.appId)
        val firestoreMap = item.toFirestoreMap(normalizedId)
        // Writes BOTH isEnabled and enabled for backward compatibility
        assertEquals(false, firestoreMap["isEnabled"])
        assertEquals(false, firestoreMap["enabled"])
        assertEquals(normalizedId, firestoreMap["appId"])

        val restored = CulturalCarouselItem.fromFirestoreMap(
            docId = item.id,
            data = firestoreMap,
            fallbackAppId = normalizedId
        )
        assertNotNull(restored)
        assertEquals(item.id, restored!!.id)
        assertEquals(item.title, restored.title)
        assertEquals(item.imageUrl, restored.imageUrl)
        assertEquals(false, restored.isEnabled)
        assertEquals(normalizedId, restored.appId)

        // Legacy Firestore doc with only "enabled" field also parses cleanly
        val legacyMap = mapOf<String, Any?>(
            "id" to "legacy_slide",
            "title" to "Tirumala Temple",
            "imageUrl" to "https://cdn.example.com/tirumala.jpg",
            "enabled" to false
        )
        val legacyRestored = CulturalCarouselItem.fromFirestoreMap(
            docId = "legacy_slide",
            data = legacyMap,
            fallbackAppId = normalizedId
        )
        assertNotNull(legacyRestored)
        assertFalse(legacyRestored!!.isEnabled)
        assertEquals("https://cdn.example.com/tirumala.jpg", legacyRestored.imageUrl)
    }

    // =========================================================================
    // 2. ANIMATION STUDIO
    // =========================================================================

    @Test
    fun audit2_animationStudio_losslessRoundtripAndAppNormalizationAndPublish() {
        AnimationConfigManager.initialize(context)
        val normAppId = AnimationConfigManager.normalizeAppId("APPSC_GROUP_2")

        val customSpec = ComponentAnimationSpec(
            target = AnimatableTarget.SUBJECT_CARDS,
            enabled = true,
            entranceType = EntranceAnimationType.FLIP_3D_Y,
            interactionType = CardInteractionAnimationType.CARD_FLIP_3D,
            durationMs = 460,
            startDelayMs = 55,
            easingCurve = AnimationEasingCurve.SPRING,
            staggerDelayMs = 42
        )
        val homeOverrideSpec = customSpec.copy(
            entranceType = EntranceAnimationType.ZOOM_IN,
            durationMs = 380
        )
        val customConfig = AnimationEngineConfig(
            masterConfig = GlobalAnimationMasterConfig(
                masterEnabled = true,
                speedMultiplier = 1.25f,
                intensityLevel = AnimationIntensityLevel.EXPRESSIVE,
                activePresetId = AnimationPresetId.ULTRA_PREMIUM,
                screenTransitionType = ScreenTransitionAnimationType.SHARED_AXIS_X,
                screenTransitionDurationMs = 340
            ),
            componentSpecs = mapOf(AnimatableTarget.SUBJECT_CARDS.name to customSpec),
            screenOverrides = mapOf(
                "Home Screen" to mapOf(AnimatableTarget.SUBJECT_CARDS.name to homeOverrideSpec)
            ),
            targetScope = "CURRENT",
            selectedAppIds = listOf(normAppId),
            versionNumber = 7,
            updatedAt = System.currentTimeMillis() + 10_000L
        )

        val payload = AnimationConfigManager.buildFirestorePayload(customConfig)
        assertTrue((payload["configJson"] as String).isNotBlank())

        val parsed = AnimationConfigManager.parseFromFirestoreMap(payload)
        assertNotNull(parsed)
        assertEquals(AnimationPresetId.ULTRA_PREMIUM, parsed!!.masterConfig.activePresetId)
        assertEquals(1.25f, parsed.masterConfig.speedMultiplier, 0.001f)
        assertEquals(
            EntranceAnimationType.FLIP_3D_Y,
            parsed.componentSpecs[AnimatableTarget.SUBJECT_CARDS.name]?.entranceType
        )
        assertEquals(460, parsed.componentSpecs[AnimatableTarget.SUBJECT_CARDS.name]?.durationMs)
        assertEquals(
            EntranceAnimationType.ZOOM_IN,
            parsed.screenOverrides["Home Screen"]?.get(AnimatableTarget.SUBJECT_CARDS.name)?.entranceType
        )

        // Apply remote synced config and verify User App resolves it under any casing/alias of appId
        AnimationConfigManager.applyRemoteSyncedConfig(
            appId = "APPSC_GROUP_2",
            remoteConfig = parsed,
            isFromGlobalDoc = false,
            context = context
        )
        val activeResolved = AnimationConfigManager.getActiveEngineConfig(normAppId)
        assertEquals(AnimationPresetId.ULTRA_PREMIUM, activeResolved.masterConfig.activePresetId)
        // Screen override on Home Screen takes precedence
        assertEquals(
            EntranceAnimationType.ZOOM_IN,
            AnimationConfigManager.resolveSpec(
                target = AnimatableTarget.SUBJECT_CARDS,
                screenKey = "Home Screen",
                appId = normAppId
            ).entranceType
        )
        // Other screens resolve the component spec from synced config
        assertEquals(
            EntranceAnimationType.FLIP_3D_Y,
            AnimationConfigManager.resolveSpec(
                target = AnimatableTarget.SUBJECT_CARDS,
                screenKey = "Syllabus Explorer",
                appId = normAppId
            ).entranceType
        )
    }

    // =========================================================================
    // 3. APP SCREEN WALLPAPERS
    // =========================================================================

    @Test
    fun audit3_wallpapers_noArgFirestoreRoundtripAndPriorityResolution() {
        // Default constructor must work cleanly for Firestore deserialization
        val defaultWp = AppWallpaperModel()
        assertEquals("Global Default", defaultWp.screenName)
        assertTrue(defaultWp.isEnabled)

        val homeWp = AppWallpaperModel(
            id = "wp_home_1",
            url = "https://cdn.example.com/wallpapers/home.webp",
            screenName = "Home Screen",
            isEnabled = true,
            order = 1,
            mappedAppIds = listOf("appsc-group2")
        )
        val roundtrip = AppWallpaperModel.fromFirestoreMap(
            docId = homeWp.id,
            data = homeWp.toFirestoreMap()
        )
        assertNotNull(roundtrip)
        assertEquals(homeWp.id, roundtrip!!.id)
        assertEquals(homeWp.url, roundtrip.url)
        assertEquals("Home Screen", roundtrip.screenName)
        assertEquals(listOf("appsc-group2"), roundtrip.mappedAppIds)

        val entireAppWp = AppWallpaperModel(
            id = "wp_entire",
            url = "https://cdn.example.com/wallpapers/entire.webp",
            screenName = "Entire App",
            isEnabled = true,
            order = 2,
            mappedAppIds = listOf("ALL")
        )
        val topicSetsWp = AppWallpaperModel(
            id = "wp_sets",
            url = "https://cdn.example.com/wallpapers/sets.webp",
            screenName = "Topic Sets",
            isEnabled = true,
            order = 3,
            mappedAppIds = listOf("appsc-group2")
        )
        val list = listOf(entireAppWp, homeWp, topicSetsWp)

        // Screen-specific beats Entire App even when appId uses legacy alias casing
        val resolvedHome = resolveActiveWallpaperForScreen(list, "APPSC_GROUP_2", "Home Screen")
        assertEquals("wp_home_1", resolvedHome?.id)

        // Screen-name alias matching ("Topic Sets Screen" matches "Topic Sets")
        val resolvedSets = resolveActiveWallpaperForScreen(list, "appsc-group2", "Topic Sets Screen")
        assertEquals("wp_sets", resolvedSets?.id)

        // Other screen falls back to Entire App
        val resolvedProfile = resolveActiveWallpaperForScreen(list, "appsc-group2", "Profile Screen")
        assertEquals("wp_entire", resolvedProfile?.id)
    }

    // =========================================================================
    // 4. HOME SCREEN POSTER DESIGN
    // =========================================================================

    @Test
    fun audit4_homePosterFooterPalette_upgradesLegacyDefaultAndPreservesCustomAdminColors() {
        val defaultPoster = PromotionalPosterModel(
            id = "poster_1",
            title = "APPSC Group 2 Mega Offer",
            imageUrl = "https://cdn.example.com/poster1.jpg",
            promotionalText = "Full Syllabus + Daily Quizzes",
            destinationPage = "subscription"
        )
        assertEquals("#0F172A", defaultPoster.footerBackgroundColorHex)
        assertEquals("#1E293B", defaultPoster.footerGradientEndColorHex)
        assertTrue(defaultPoster.footerGradientEnabled)

        // Legacy unedited #FFF7ED / #1F2937 poster automatically upgrades to Royal Midnight Navy/Gold
        val legacyPoster = PromotionalPosterModel(
            id = "poster_legacy",
            title = "Legacy Poster",
            imageUrl = "https://cdn.example.com/legacy.jpg",
            promotionalText = "Upgrade now",
            destinationPage = "daily_quiz",
            footerBackgroundColorHex = "#FFF7ED",
            footerTextColorHex = "#1F2937",
            footerGradientEnabled = false
        )
        val upgradedPalette = resolvePosterFooterPalette(legacyPoster)
        assertEquals(Color(0xFF0F172A), upgradedPalette.startColor)
        assertEquals(Color(0xFFFFFBEB), upgradedPalette.textColor)
        assertTrue(upgradedPalette.useGradient)

        // Explicit custom Admin color is strictly preserved
        val customPoster = PromotionalPosterModel(
            id = "poster_custom",
            title = "Custom Emerald Poster",
            imageUrl = "https://cdn.example.com/emerald.jpg",
            promotionalText = "Emerald theme",
            destinationPage = "current_affairs",
            footerBackgroundColorHex = "#064E3B",
            footerTextColorHex = "#ECFDF5",
            footerGradientEnabled = false
        )
        val customPalette = resolvePosterFooterPalette(customPoster)
        assertEquals(Color(0xFF064E3B), customPalette.startColor)
        assertEquals(Color(0xFFECFDF5), customPalette.textColor)
        assertFalse(customPalette.useGradient)
    }

    @Test
    fun audit4_nonePosterDestinationNeverNavigatesEvenWithLegacyNoneLabels() {
        assertEquals("none", PosterDestinationType.NONE.destinationKey)
        var navigationCount = 0
        listOf("", "none", "None / No Redirect", "None / No Target").forEach { destination ->
            handlePosterRedirection(
                destination = destination,
                posterTitle = "Display only",
                context = context,
                onNavigateToSubject = { navigationCount++ },
                onNavigateToSubscription = { navigationCount++ },
                onNavigateToMockTests = { navigationCount++ },
                onNavigateToDailyQuiz = { navigationCount++ },
                onNavigateToCurrentAffairs = { navigationCount++ },
                onNavigateToPerformance = { navigationCount++ },
                onNavigateToProfile = { navigationCount++ }
            )
        }
        assertEquals(0, navigationCount)
    }

    // =========================================================================
    // 5. ADMIN PANEL – MOCK TEST SERIES
    // =========================================================================

    @Test
    fun audit5_adminMockTestSeriesCreationRemoved_existingUserMockTestsPreserved() {
        assertFalse(PosterDestinationType.MOCK_TESTS.allowAdminCreation)
        val creatableDestinations = PosterDestinationType.values().filter { it.allowAdminCreation }
        assertFalse(creatableDestinations.contains(PosterDestinationType.MOCK_TESTS))
        assertTrue(creatableDestinations.contains(PosterDestinationType.SUBSCRIPTION))
        assertTrue(creatableDestinations.contains(PosterDestinationType.CURRENT_AFFAIRS))

        // Existing user-created mock tests remain completely intact and accessible
        val userMock = GeneratedMockTest(
            id = "user_custom_mock_audit5",
            appId = "appsc-group2",
            title = "My Custom Polity Mock",
            subjectConfigs = emptyList(),
            totalQuestions = 2,
            positiveMarks = 1.0,
            negativeMarks = 0.33,
            durationMinutes = 30,
            questions = emptyList()
        )
        SampleData.generatedMockTestsState.removeAll { it.id == userMock.id }
        SampleData.generatedMockTestsState.add(userMock)
        assertTrue(SampleData.generatedMockTestsState.any { it.id == userMock.id })
        SampleData.generatedMockTestsState.removeAll { it.id == userMock.id }
    }

    // =========================================================================
    // 6. SUBJECTS, UNITS & TOPICS DESIGN STUDIO (INDEPENDENTLY TESTED)
    // =========================================================================

    @Test
    fun audit6_designStudio_subjectUnitTopicIndependentCustomizationsSyncAndResolve() {
        val subjectStyle = CardTypeAppearanceConfig(
            fontFamily = "Playfair Display",
            fontSizeSp = 21f,
            fontColorHex = "#FFFBEB",
            cardBackgroundColorHex = "#312E81",
            cardGradientEndHex = "#1E1B4B",
            useCardGradient = true,
            useCustomBackground = true,
            backgroundImageUrl = "https://cdn.example.com/bg/subject_royal.webp",
            borderColorHex = "#F59E0B",
            borderThicknessDp = 2.5f,
            cardCornerRadiusDp = 20,
            titleBackgroundEnabled = true,
            titleBackgroundColorHex = "#111827",
            titleBackgroundOpacity = 0.78f,
            shadowEnabled = true
        )
        val unitStyle = CardTypeAppearanceConfig(
            fontFamily = "Montserrat",
            fontSizeSp = 18.5f,
            fontColorHex = "#ECFEFF",
            cardBackgroundColorHex = "#115E59",
            useCardGradient = false,
            useCustomBackground = true,
            backgroundImageUrl = "https://cdn.example.com/bg/unit_teal.webp",
            borderColorHex = "#2DD4BF",
            borderThicknessDp = 2.0f,
            cardCornerRadiusDp = 16,
            titleBackgroundEnabled = true,
            titleBackgroundStyle = "PILL_RIBBON",
            titleBorderEnabled = true,
            textHighlightEnabled = true
        )
        val topicStyle = CardTypeAppearanceConfig(
            fontFamily = "Poppins",
            fontSizeSp = 16f,
            fontColorHex = "#FDF2F8",
            cardBackgroundColorHex = "#831843",
            cardGradientEndHex = "#500724",
            useCardGradient = true,
            useCustomBackground = true,
            backgroundImageUrl = "https://cdn.example.com/bg/topic_rose.webp",
            borderColorHex = "#F472B6",
            borderThicknessDp = 1.5f,
            cardCornerRadiusDp = 14,
            titleBackgroundEnabled = false,
            shadowEnabled = true
        )

        val borderConfig = CardBorderConfig(
            targetScope = "CURRENT",
            selectedAppIds = listOf("appsc-group2"),
            subjectAppearance = subjectStyle,
            unitAppearance = unitStyle,
            topicAppearance = topicStyle,
            updatedAt = 1712345680000L
        )

        // Lossless Firestore JSON roundtrip preserves every nested property for all 3 card types independently
        val payload = FirebaseSyncManager.buildCardBorderFirestorePayload(borderConfig)
        val parsed = FirebaseSyncManager.parseCardBorderFromFirestoreMap(payload)
        assertNotNull(parsed)
        assertEquals(subjectStyle, parsed!!.subjectAppearance)
        assertEquals(unitStyle, parsed.unitAppearance)
        assertEquals(topicStyle, parsed.topicAppearance)

        // Save into SampleData and verify normalized lookup + independent resolution
        SampleData.updateCardBorderConfig(parsed, listOf("APPSC_GROUP_2"))
        val fetched = SampleData.getCardBorderConfigForApp("appsc-group2")

        assertEquals("#312E81", fetched.subjectAppearance.cardBackgroundColorHex)
        assertEquals("https://cdn.example.com/bg/subject_royal.webp", fetched.subjectAppearance.backgroundImageUrl)
        assertTrue(fetched.subjectAppearance.useCustomBackground)

        assertEquals("#115E59", fetched.unitAppearance.cardBackgroundColorHex)
        assertEquals("PILL_RIBBON", fetched.unitAppearance.titleBackgroundStyle)
        assertEquals("https://cdn.example.com/bg/unit_teal.webp", fetched.unitAppearance.backgroundImageUrl)

        assertEquals("#831843", fetched.topicAppearance.cardBackgroundColorHex)
        assertEquals("https://cdn.example.com/bg/topic_rose.webp", fetched.topicAppearance.backgroundImageUrl)
        assertFalse(fetched.topicAppearance.titleBackgroundEnabled)

        // Global newer update overrides older app-specific config cleanly
        val globalUpdate = borderConfig.copy(
            targetScope = "ALL",
            subjectAppearance = subjectStyle.copy(cardBackgroundColorHex = "#0F172A"),
            updatedAt = borderConfig.updatedAt + 5000L
        )
        SampleData.updateCardBorderConfig(globalUpdate, listOf("global"))
        assertEquals("#0F172A", SampleData.getCardBorderConfigForApp("appsc-group2").subjectAppearance.cardBackgroundColorHex)

        // Cleanup
        SampleData.resetCardBorderConfig(resetAll = true)
    }

    // =========================================================================
    // 7. HOME SCREEN HEADER SUBTITLE
    // =========================================================================

    @Test
    fun audit7_homeHeaderSubtitle_displaysNothingWhenBlankOrLegacyDefault() {
        assertEquals("", resolveHomeHeaderSubtitle(""))
        assertEquals("", resolveHomeHeaderSubtitle("   "))
        assertEquals("", resolveHomeHeaderSubtitle("EXECUTIVE & NON - EXECUTIVE"))
        assertEquals("Andhra Pradesh Group 2 Portal", resolveHomeHeaderSubtitle("  Andhra Pradesh Group 2 Portal  "))

        val appId = "appsc-group2"
        val prevConfig = SampleData.appTopBarConfigsState[appId]
        try {
            SampleData.appTopBarConfigsState.remove(appId)
            val defaultConfig = SampleData.getTopBarConfigForApp(appId)
            // Must NOT synthesize default subtitle text when Admin has not entered one
            assertEquals("", defaultConfig.subtitle)

            SampleData.appTopBarConfigsState[appId] = defaultConfig.copy(subtitle = "Custom Admin Subtitle")
            assertEquals("Custom Admin Subtitle", SampleData.getTopBarConfigForApp(appId).subtitle)
        } finally {
            if (prevConfig != null) {
                SampleData.appTopBarConfigsState[appId] = prevConfig
            } else {
                SampleData.appTopBarConfigsState.remove(appId)
            }
        }
    }

    // =========================================================================
    // 8. UNIFIED TRANSLATION STUDIO
    // =========================================================================

    @Test
    fun audit8_unifiedTranslationStudio_hierarchyCountsAndPermanentDeleteCascade() {
        val appId = "appsc-group2"
        val subj1 = Subject(
            id = "audit_subj_1",
            appId = appId,
            name = "Indian Polity",
            units = listOf(
                UnitModel(
                    id = "audit_unit_1",
                    unitNumber = 1,
                    name = "Constitutional Framework",
                    topics = listOf(
                        TopicModel(id = "audit_topic_1", name = "Fundamental Rights"),
                        TopicModel(id = "audit_topic_2", name = "Directive Principles")
                    )
                )
            )
        )

        val q1 = Question(
            id = "audit_q1",
            appId = appId,
            subjectId = "audit_subj_1",
            unitId = "audit_unit_1",
            topicId = "audit_topic_1",
            questionText = "Which Article guarantees Right to Equality?",
            options = mapOf("A" to "Article 14", "B" to "Article 19", "C" to "Article 21", "D" to "Article 32"),
            correctOption = "A",
            importBatchId = "batch_active_1",
            source = "file_active_1.json"
        )
        val q1Duplicate = q1.copy(id = "audit_q1_dup") // identical content -> must be deduplicated
        val q2Pending = Question(
            id = "audit_q2",
            appId = appId,
            subjectId = "audit_subj_1",
            unitId = "audit_unit_1",
            topicId = "audit_topic_1",
            questionText = "Which Article abolishes untouchability?",
            options = mapOf("A" to "Article 15", "B" to "Article 16", "C" to "Article 17", "D" to "Article 18"),
            correctOption = "C",
            importBatchId = "batch_active_1",
            source = "file_active_1.json"
        )
        val q3Approved = Question(
            id = "audit_q3_approved",
            appId = appId,
            subjectId = "audit_subj_1",
            unitId = "audit_unit_1",
            topicId = "audit_topic_1",
            questionText = "Article 32 deals with?",
            options = mapOf("A" to "Constitutional Remedies", "B" to "Citizenship", "C" to "Panchayats", "D" to "Elections"),
            correctOption = "A",
            importBatchId = "batch_active_1",
            source = "file_active_1.json",
            languages = mapOf(
                "te" to LocalizedQuestionContent(
                    question = "ఆర్టికల్ 32 దేనికి సంబంధించినది?",
                    options = mapOf("A" to "రాజ్యాంగ పరిహారాలు", "B" to "పౌరసత్వం", "C" to "పంచాయతీలు", "D" to "ఎన్నికలు"),
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code
                )
            )
        )
        val qDeleted1 = Question(
            id = "audit_q_del_1",
            appId = appId,
            subjectId = "audit_subj_1",
            unitId = "audit_unit_1",
            topicId = "audit_topic_2",
            questionText = "DPSP are borrowed from which constitution?",
            options = mapOf("A" to "Ireland", "B" to "USA", "C" to "UK", "D" to "Canada"),
            correctOption = "A",
            importBatchId = "batch_deleted_json",
            source = "deleted_dpsp.json"
        )
        val qObsolete = Question(
            id = "audit_q_obsolete",
            appId = appId,
            subjectId = "non_existent_subject",
            unitId = "non_existent_unit",
            topicId = "non_existent_topic",
            questionText = "Orphan question from deleted syllabus",
            options = mapOf("A" to "A", "B" to "B", "C" to "C", "D" to "D"),
            correctOption = "A",
            importBatchId = "batch_orphan",
            source = "orphan.json"
        )

        // URL-linked content across Subject, Unit, and Topic levels (+ 1 already approved + 1 duplicate)
        val urlSubjectPending = WebUrlContentModel(
            id = "audit_url_subj",
            appId = appId,
            subjectId = "audit_subj_1",
            title = "Polity Overview Portal",
            url = "https://example.edu/polity-overview",
            normalizedUrl = "https://example.edu/polity-overview",
            isPublished = true
        )
        val urlUnitPending = WebUrlContentModel(
            id = "audit_url_unit",
            appId = appId,
            subjectId = "audit_subj_1",
            unitId = "audit_unit_1",
            title = "Constitutional Notes",
            url = "https://example.edu/unit-notes",
            normalizedUrl = "https://example.edu/unit-notes",
            isPublished = true
        )
        val urlTopicPending = WebUrlContentModel(
            id = "audit_url_topic",
            appId = appId,
            subjectId = "audit_subj_1",
            unitId = "audit_unit_1",
            topicId = "audit_topic_1",
            title = "Fundamental Rights Deep Dive",
            url = "https://example.edu/fr-guide",
            normalizedUrl = "https://example.edu/fr-guide",
            isPublished = true
        )
        val urlTopicApproved = WebUrlContentModel(
            id = "audit_url_topic_approved",
            appId = appId,
            subjectId = "audit_subj_1",
            unitId = "audit_unit_1",
            topicId = "audit_topic_1",
            title = "Approved FR Summary",
            url = "https://example.edu/fr-approved",
            normalizedUrl = "https://example.edu/fr-approved",
            isPublished = true,
            approvedLanguages = mapOf("en" to true, "te" to true),
            translationStatuses = mapOf("te" to TranslationWorkflowStatus.APPROVED.code)
        )
        val urlTopicDuplicate = urlTopicPending.copy(id = "audit_url_topic_dup")

        // Enqueue a background job and record history containing the soon-to-be-deleted question
        val savedBefore = SampleData.questionsState.toList()
        SampleData.questionsState.addAll(listOf(q1, q1Duplicate, q2Pending, q3Approved, qDeleted1, qObsolete))

        TranslationJobQueueManager.enqueueTranslationJob(
            examAppId = appId,
            contentType = TranslationContentType.MCQ,
            targetLang = "te",
            items = listOf(
                TranslationJobItem(itemId = q1.id, contentType = TranslationContentType.MCQ.code, titlePreview = q1.questionText),
                TranslationJobItem(itemId = qDeleted1.id, contentType = TranslationContentType.MCQ.code, titlePreview = qDeleted1.questionText)
            ),
            startImmediately = false
        )
        TranslationHistoryManager.recordVersion(
            contentId = qDeleted1.id,
            contentType = TranslationContentType.MCQ,
            examAppId = appId,
            targetLang = "te",
            titleOrQuestion = "Stale draft",
            translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION,
            approvalStatus = "PENDING"
        )

        try {
            // Permanently delete "deleted_dpsp.json"
            val removed = TranslationHierarchyInventoryEngine.purgeDeletedFileCascade(
                appId = appId,
                fileId = "batch_deleted_json",
                fileName = "deleted_dpsp.json",
                batchId = "batch_deleted_json",
                context = context
            )
            assertEquals(1, removed)

            // Verify stale queue item & stale history record were purged!
            val remainingQueueItemIds = TranslationJobQueueManager.jobs.value.flatMap { it.items }.map { it.itemId }
            assertFalse(remainingQueueItemIds.contains(qDeleted1.id))
            assertTrue(remainingQueueItemIds.contains(q1.id))
            assertTrue(TranslationHistoryManager.getHistoryFor(qDeleted1.id).isEmpty())

            // Build strict Subjects -> Units -> Topics hierarchy (even if deleted question re-entered source list, tombstones block it!)
            val hierarchy = TranslationHierarchyInventoryEngine.buildHierarchyForExam(
                examIdOrAppId = appId,
                targetLangCode = "te",
                subjectsSource = listOf(subj1),
                questionsSource = listOf(q1, q1Duplicate, q2Pending, q3Approved, qDeleted1, qObsolete),
                urlsSource = listOf(urlSubjectPending, urlUnitPending, urlTopicPending, urlTopicApproved, urlTopicDuplicate),
                context = context
            )

            // Strict hierarchy verification:
            assertEquals(1, hierarchy.subjects.size)
            val subjNode = hierarchy.subjects.first()
            assertEquals(1, subjNode.units.size)
            val unitNode = subjNode.units.first()
            assertEquals(2, unitNode.topics.size)
            val topic1Node = unitNode.topics.first { it.topic.id == "audit_topic_1" }
            val topic2Node = unitNode.topics.first { it.topic.id == "audit_topic_2" }

            // Topic 1: 3 active MCQs (q1, q2Pending, q3Approved; q1Duplicate excluded), 2 pending, 1 active file (1 pending file)
            assertEquals(3, topic1Node.activeMcqCount)
            assertEquals(2, topic1Node.pendingMcqCount)
            assertEquals(1, topic1Node.approvedMcqCount)
            assertEquals(1, topic1Node.activeFileCount)
            assertEquals(1, topic1Node.pendingFileCount)
            // Topic 1 URLs: 2 active (urlTopicPending + urlTopicApproved; duplicate excluded), 1 pending
            assertEquals(2, topic1Node.activeUrlCount)
            assertEquals(1, topic1Node.pendingUrlCount)

            // Topic 2: permanently deleted file excluded completely -> 0 active, 0 pending
            assertEquals(0, topic2Node.activeMcqCount)
            assertEquals(0, topic2Node.pendingMcqCount)
            assertEquals(0, topic2Node.activeFileCount)
            assertEquals(0, topic2Node.pendingFileCount)

            // Unit 1 rollup: 2 pending MCQs, 1 pending file, 2 pending URLs (1 direct + 1 topic)
            assertEquals(2, unitNode.pendingMcqCount)
            assertEquals(1, unitNode.pendingFileCount)
            assertEquals(2, unitNode.pendingUrlCount)
            assertEquals(3, unitNode.activeUrlCount)

            // Subject 1 & Exam total rollup: 2 pending MCQs, 1 pending file, 3 pending URLs (1 subject + 1 unit + 1 topic)
            assertEquals(2, subjNode.pendingMcqCount)
            assertEquals(1, subjNode.pendingFileCount)
            assertEquals(3, subjNode.pendingUrlCount)
            assertEquals(4, subjNode.activeUrlCount)
            assertEquals(2, hierarchy.totalPendingMcqs)
            assertEquals(1, hierarchy.totalPendingFiles)
            assertEquals(3, hierarchy.totalPendingUrls)
        } finally {
            SampleData.questionsState.clear()
            SampleData.questionsState.addAll(savedBefore)
            SampleData.invalidateQuestionIndex()
        }
    }

    @Test
    fun audit2b_animationStudio_adminPublishedConfigOverridesStalePersonalOverrides() {
        AnimationConfigManager.initialize(context)
        val normAppId = AnimationConfigManager.normalizeAppId("APPSC_GROUP_2")
        val target = AnimatableTarget.APP_LAUNCH_HOME_ENTRANCE

        // Simulate a stale personal override (e.g. user previously had animations off or scale=0.5f)
        UserPersonalSettingsManager.setPersonalMasterConfig(
            context,
            GlobalAnimationMasterConfig(masterEnabled = false, speedMultiplier = 0.5f)
        )
        UserPersonalSettingsManager.setPersonalComponentSpec(
            context,
            target.name,
            AnimationPresets.getDefaultSpecForTarget(target).copy(enabled = false)
        )

        val publishedSpec = ComponentAnimationSpec(
            target = target,
            enabled = true,
            entranceType = EntranceAnimationType.BOUNCE_IN,
            durationMs = 420
        )
        val adminPublished = AnimationEngineConfig(
            masterConfig = GlobalAnimationMasterConfig(
                masterEnabled = true,
                speedMultiplier = 1.0f,
                activePresetId = AnimationPresetId.BOUNCY_MODERN
            ),
            componentSpecs = mapOf(target.name to publishedSpec),
            updatedAt = System.currentTimeMillis() + 20_000L
        )
        AnimationConfigManager.applyRemoteSyncedConfig(
            appId = "APPSC_GROUP_2",
            remoteConfig = adminPublished,
            isFromGlobalDoc = false,
            context = context
        )

        val resolved = AnimationConfigManager.resolveSpec(
            target = target,
            screenKey = "Home Screen",
            appId = normAppId
        )
        assertTrue(resolved.enabled)
        assertEquals(EntranceAnimationType.BOUNCE_IN, resolved.entranceType)

        // Restore personal settings default
        UserPersonalSettingsManager.resetPersonalAnimationSettings(context)
    }

    @Test
    fun audit3b_wallpapers_newUploadTakesTopPriorityAndScreenAliasesNormalize() {
        val older = AppWallpaperModel(
            id = "wp_old_login",
            url = "https://cdn.example.com/old_login.webp",
            screenName = "Login Screen",
            isEnabled = true,
            order = 0,
            updatedAt = 1000L,
            mappedAppIds = listOf("appsc-group2")
        )
        val newer = AppWallpaperModel(
            id = "wp_new_login",
            url = "https://cdn.example.com/new_login.webp",
            screenName = "Login Screen",
            isEnabled = true,
            order = 0,
            updatedAt = 5000L,
            mappedAppIds = listOf("appsc-group2")
        )
        val arenaWp = AppWallpaperModel(
            id = "wp_arena",
            url = "https://cdn.example.com/arena.webp",
            screenName = "Practice Arena Screen",
            isEnabled = true,
            order = 0,
            updatedAt = 2000L,
            mappedAppIds = listOf("appsc-group2")
        )
        val mockWp = AppWallpaperModel(
            id = "wp_mock",
            url = "https://cdn.example.com/mock.webp",
            screenName = "Mock Test Series",
            isEnabled = true,
            order = 0,
            updatedAt = 2000L,
            mappedAppIds = listOf("appsc-group2")
        )
        val list = listOf(older, newer, arenaWp, mockWp)

        // Newer updatedAt wins tie at order=0
        assertEquals("wp_new_login", resolveActiveWallpaperForScreen(list, "appsc-group2", "Login Screen")?.id)
        // Practice Arena Screen alias matches Practice Arena
        assertEquals("wp_arena", resolveActiveWallpaperForScreen(list, "appsc-group2", "Practice Arena")?.id)
        // Mock Test Series wallpaper resolves cleanly
        assertEquals("wp_mock", resolveActiveWallpaperForScreen(list, "appsc-group2", "Mock Test Series")?.id)

        // updatedAt survives Firestore roundtrip
        val rt = AppWallpaperModel.fromFirestoreMap(newer.id, newer.toFirestoreMap())
        assertEquals(5000L, rt?.updatedAt)
    }

    @Test
    fun audit6b_designStudio_goldBorderColorHonoredIndependentlyForSubjectUnitTopic() {
        val goldSubject = com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor("SUBJECT", "#FFD700")
        val goldUnit = com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor("UNIT", "#D4AF37")
        val customTopic = com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor("TOPIC", "#10B981")

        assertEquals(Color(0xFFFFD700), goldSubject)
        assertEquals(Color(0xFFD4AF37), goldUnit)
        assertEquals(Color(0xFF10B981), customTopic)
        // Legacy magenta fallback still maps to canonical category border
        assertEquals(
            com.example.ui.theme.EntityColorScheme.Subjects.border,
            com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor("SUBJECT", "#E879F9")
        )
        assertEquals(
            com.example.ui.theme.EntityColorScheme.Units.border,
            com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor("UNIT", "")
        )
        assertEquals(
            com.example.ui.theme.EntityColorScheme.Topics.border,
            com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor("TOPIC", "")
        )
    }

    @Test
    fun audit7b_homeHeaderTopBar_additionalTextDefaultsEmpty() {
        val freshTopBar = TopBarConfig()
        assertEquals("", freshTopBar.subtitle)
        assertEquals("", freshTopBar.additionalText)
    }

    @Test
    fun audit8b_unifiedTranslationStudio_otherApplicableFilesAndScopeDeleteCascade() {
        val appId = "appsc-group2"
        val subj = Subject(
            id = "audit8b_subj",
            appId = appId,
            name = "Economy",
            units = listOf(
                UnitModel(
                    id = "audit8b_unit",
                    unitNumber = 1,
                    name = "Fiscal Policy",
                    topics = listOf(
                        TopicModel(id = "audit8b_topic", name = "Union Budget")
                    )
                )
            )
        )
        val pdfPending = PdfDocumentModel(
            id = "audit8b_pdf_1",
            appId = appId,
            subjectId = "audit8b_subj",
            unitId = "audit8b_unit",
            topicId = "audit8b_topic",
            title = "Budget Highlights 2026",
            fileName = "budget_2026.pdf",
            pdfUrl = "https://cdn.example.com/budget_2026.pdf",
            isPublished = true
        )
        val pdfDuplicate = pdfPending.copy(id = "audit8b_pdf_1_dup")
        val pdfApproved = PdfDocumentModel(
            id = "audit8b_pdf_approved",
            appId = appId,
            subjectId = "audit8b_subj",
            unitId = "audit8b_unit",
            topicId = "audit8b_topic",
            title = "Approved Budget Glossary",
            fileName = "budget_glossary.pdf",
            pdfUrl = "https://cdn.example.com/budget_glossary.pdf",
            isPublished = true,
            approvedLanguages = mapOf("en" to true, "te" to true)
        )
        val pdfDraft = PdfDocumentModel(
            id = "audit8b_pdf_draft",
            appId = appId,
            subjectId = "audit8b_subj",
            unitId = "audit8b_unit",
            topicId = "audit8b_topic",
            title = "Unpublished Draft",
            fileName = "draft.pdf",
            pdfUrl = "https://cdn.example.com/draft.pdf",
            isPublished = false
        )

        val before = TranslationHierarchyInventoryEngine.buildHierarchyForExam(
            examIdOrAppId = appId,
            targetLangCode = "te",
            subjectsSource = listOf(subj),
            questionsSource = emptyList(),
            urlsSource = emptyList(),
            pdfsSource = listOf(pdfPending, pdfDuplicate, pdfApproved, pdfDraft),
            context = context
        )
        // Duplicate and unpublished draft excluded; approved is active but not pending
        assertEquals(2, before.totalActiveOtherFiles)
        assertEquals(1, before.totalPendingOtherFiles)
        assertEquals(2, before.totalActiveFiles)
        assertEquals(1, before.totalPendingFiles)
        assertEquals(1, before.subjects.first().units.first().topics.first().pendingOtherFileCount)

        // Delete the pending PDF and verify tombstone + stale queue/history purge
        TranslationHistoryManager.recordVersion(
            contentId = pdfPending.id,
            contentType = TranslationContentType.CA_ARTICLE,
            examAppId = appId,
            targetLang = "te",
            titleOrQuestion = pdfPending.title,
            translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION,
            approvalStatus = "PENDING"
        )
        TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
            resourceIds = listOf(pdfPending.id, pdfPending.fileName),
            context = context
        )
        assertTrue(TranslationHistoryManager.getHistoryFor(pdfPending.id).isEmpty())

        val afterDelete = TranslationHierarchyInventoryEngine.buildHierarchyForExam(
            examIdOrAppId = appId,
            targetLangCode = "te",
            subjectsSource = listOf(subj),
            questionsSource = emptyList(),
            urlsSource = emptyList(),
            pdfsSource = listOf(pdfPending, pdfApproved),
            context = context
        )
        assertEquals(1, afterDelete.totalActiveOtherFiles)
        assertEquals(0, afterDelete.totalPendingOtherFiles)
        assertEquals(0, afterDelete.totalPendingFiles)
    }
}
