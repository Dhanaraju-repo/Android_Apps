package com.example.data

import com.example.model.AdminNotificationModel
import com.example.model.ExamNotificationType
import com.example.model.LocalizedNotificationContent
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.util.MultilingualExamManager

/**
 * Provides verified, editorially written multilingual MCQs and localized exam notifications
 * (Telugu + English for AP/TS exams, Hindi + English for Central Govt exams) so instant
 * language switching and bilingual notifications work out of the box with zero auto-translation.
 */
object MultilingualSampleContentSeeder {

    @Volatile
    private var seeded = false

    fun seedIfNeeded(activeAppId: String) {
        if (seeded) return
        seeded = true

        val existingIds = SampleData.questionsState.map { it.id }.toHashSet()
        val bilingualQuestions = buildVerifiedMultilingualQuestions(activeAppId)
        bilingualQuestions.forEach { q ->
            if (existingIds.add(q.id)) {
                SampleData.questionsState.add(q)
            }
        }

        val existingNotifIds = SampleData.adminNotificationsState.map { it.id }.toHashSet()
        buildLocalizedExamNotifications().forEach { notif ->
            if (existingNotifIds.add(notif.id)) {
                SampleData.adminNotificationsState.add(notif)
            }
        }
    }

    fun buildVerifiedMultilingualQuestions(defaultAppId: String = "appsc-group2"): List<Question> {
        val now = System.currentTimeMillis()
        return listOf(
            Question(
                id = "APPSC_G2_00001",
                appId = defaultAppId,
                subjectId = "INDIAN_POLITY",
                unitId = "CONSTITUTION",
                topicId = "CONSTITUTIONAL_FRAMEWORK",
                setName = "Set 1",
                difficulty = "MEDIUM",
                questionText = "When did the Constitution of India come into force?",
                options = mapOf(
                    "A" to "15 August 1947",
                    "B" to "26 January 1950",
                    "C" to "26 November 1949",
                    "D" to "2 October 1950"
                ),
                correctOption = "B",
                explanation = "The Constitution of India was adopted on 26 November 1949 and came into force on 26 January 1950, celebrated as Republic Day.",
                language = "Telugu / English",
                isVerified = true,
                status = "published",
                languages = mapOf(
                    "en" to LocalizedQuestionContent(
                        question = "When did the Constitution of India come into force?",
                        options = mapOf(
                            "A" to "15 August 1947",
                            "B" to "26 January 1950",
                            "C" to "26 November 1949",
                            "D" to "2 October 1950"
                        ),
                        explanation = "The Constitution of India was adopted on 26 November 1949 and came into force on 26 January 1950, celebrated as Republic Day.",
                        isVerified = true,
                        updatedAt = now
                    ),
                    "te" to LocalizedQuestionContent(
                        question = "భారత రాజ్యాంగం ఎప్పుడు అమల్లోకి వచ్చింది?",
                        options = mapOf(
                            "A" to "15 ఆగస్టు 1947",
                            "B" to "26 జనవరి 1950",
                            "C" to "26 నవంబర్ 1949",
                            "D" to "2 అక్టోబర్ 1950"
                        ),
                        explanation = "భారత రాజ్యాంగాన్ని 26 నవంబర్ 1949న ఆమోదించారు మరియు ఇది 26 జనవరి 1950న పూర్తిగా అమల్లోకి వచ్చింది.",
                        isVerified = true,
                        updatedAt = now
                    ),
                    "hi" to LocalizedQuestionContent(
                        question = "भारत का संविधान कब लागू हुआ?",
                        options = mapOf(
                            "A" to "15 अगस्त 1947",
                            "B" to "26 जनवरी 1950",
                            "C" to "26 नवंबर 1949",
                            "D" to "2 अक्टूबर 1950"
                        ),
                        explanation = "भारतीय संविधान 26 नवंबर 1949 को अंगीकृत किया गया और 26 जनवरी 1950 को पूर्ण रूप से लागू हुआ।",
                        isVerified = true,
                        updatedAt = now
                    )
                )
            ),
            Question(
                id = "APPSC_G2_00002",
                appId = defaultAppId,
                subjectId = "INDIAN_HISTORY",
                unitId = "ANCIENT_HISTORY",
                topicId = "SATAVAHANAS",
                setName = "Set 1",
                difficulty = "MEDIUM",
                questionText = "Who was the founder of the Satavahana dynasty?",
                options = mapOf(
                    "A" to "Gautamiputra Satakarni",
                    "B" to "Simuka",
                    "C" to "Hala",
                    "D" to "Yajna Sri Satakarni"
                ),
                correctOption = "B",
                explanation = "Simuka (Srimukha) founded the Satavahana dynasty in the Deccan region after the decline of the Mauryan Empire.",
                language = "Telugu / English",
                isVerified = true,
                status = "published",
                languages = mapOf(
                    "en" to LocalizedQuestionContent(
                        question = "Who was the founder of the Satavahana dynasty?",
                        options = mapOf(
                            "A" to "Gautamiputra Satakarni",
                            "B" to "Simuka",
                            "C" to "Hala",
                            "D" to "Yajna Sri Satakarni"
                        ),
                        explanation = "Simuka (Srimukha) founded the Satavahana dynasty in the Deccan region after the decline of the Mauryan Empire.",
                        isVerified = true,
                        updatedAt = now
                    ),
                    "te" to LocalizedQuestionContent(
                        question = "శాతవాహన వంశ స్థాపకుడు ఎవరు?",
                        options = mapOf(
                            "A" to "గౌతమీపుత్ర శాతకర్ణి",
                            "B" to "శ్రీముఖుడు (సిముక)",
                            "C" to "హాలుడు",
                            "D" to "యజ్ఞశ్రీ శాతకర్ణి"
                        ),
                        explanation = "మౌర్య సామ్రాజ్య పతనం తర్వాత దక్కన్ ప్రాంతంలో శాతవాహన వంశాన్ని శ్రీముఖుడు (సిముక) స్థాపించాడు.",
                        isVerified = true,
                        updatedAt = now
                    ),
                    "hi" to LocalizedQuestionContent(
                        question = "सातवाहन वंश के संस्थापक कौन थे?",
                        options = mapOf(
                            "A" to "गौतमीपुत्र सातकर्णी",
                            "B" to "सिमुक",
                            "C" to "हाल",
                            "D" to "यज्ञश्री सातकर्णी"
                        ),
                        explanation = "मौर्य साम्राज्य के पतन के बाद दक्कन क्षेत्र में सातवाहन वंश की स्थापना सिमुक ने की थी।",
                        isVerified = true,
                        updatedAt = now
                    )
                )
            ),
            Question(
                id = "SSC_MTS_00001",
                appId = "SSC_MTS",
                subjectId = "GENERAL_KNOWLEDGE",
                unitId = "INDIAN_GEOGRAPHY",
                topicId = "RIVER_SYSTEMS",
                setName = "Set 1",
                difficulty = "EASY",
                questionText = "Which river is known as the 'Dakshin Ganga' (Ganga of the South)?",
                options = mapOf(
                    "A" to "Krishna",
                    "B" to "Kaveri",
                    "C" to "Godavari",
                    "D" to "Mahanadi"
                ),
                correctOption = "C",
                explanation = "The Godavari is the longest river in Peninsular India and is widely known as Dakshin Ganga due to its vast basin and cultural significance.",
                language = "Hindi / English",
                isVerified = true,
                status = "published",
                languages = mapOf(
                    "en" to LocalizedQuestionContent(
                        question = "Which river is known as the 'Dakshin Ganga' (Ganga of the South)?",
                        options = mapOf(
                            "A" to "Krishna",
                            "B" to "Kaveri",
                            "C" to "Godavari",
                            "D" to "Mahanadi"
                        ),
                        explanation = "The Godavari is the longest river in Peninsular India and is widely known as Dakshin Ganga due to its vast basin and cultural significance.",
                        isVerified = true,
                        updatedAt = now
                    ),
                    "hi" to LocalizedQuestionContent(
                        question = "किस नदी को 'दक्षिण गंगा' के नाम से जाना जाता है?",
                        options = mapOf(
                            "A" to "कृष्णा",
                            "B" to "कावेरी",
                            "C" to "गोदावरी",
                            "D" to "महानदी"
                        ),
                        explanation = "गोदावरी प्रायद्वीपीय भारत की सबसे लंबी नदी है और अपने विशाल बेसिन व सांस्कृतिक महत्व के कारण इसे दक्षिण गंगा कहा जाता है।",
                        isVerified = true,
                        updatedAt = now
                    ),
                    "te" to LocalizedQuestionContent(
                        question = "ఏ నదిని 'దక్షిణ గంగ' అని పిలుస్తారు?",
                        options = mapOf(
                            "A" to "కృష్ణా",
                            "B" to "కావేరి",
                            "C" to "గోదావరి",
                            "D" to "మహానది"
                        ),
                        explanation = "ద్వీపకల్ప భారతదేశంలో అత్యంత పొడవైన నది గోదావరి; దీని విశాలమైన పరీవాహక ప్రాంతం కారణంగా దీనిని దక్షిణ గంగ అంటారు.",
                        isVerified = true,
                        updatedAt = now
                    )
                )
            ),
            Question(
                id = "SSC_MTS_00002",
                appId = "SSC_MTS",
                subjectId = "GENERAL_SCIENCE",
                unitId = "PHYSICS",
                topicId = "SI_UNITS",
                setName = "Set 1",
                difficulty = "EASY",
                questionText = "What is the SI unit of electric current?",
                options = mapOf(
                    "A" to "Volt",
                    "B" to "Ohm",
                    "C" to "Ampere",
                    "D" to "Watt"
                ),
                correctOption = "C",
                explanation = "Ampere (A) is the SI base unit of electric current, named after French physicist Andre-Marie Ampere.",
                language = "Hindi / English",
                isVerified = true,
                status = "published",
                languages = mapOf(
                    "en" to LocalizedQuestionContent(
                        question = "What is the SI unit of electric current?",
                        options = mapOf(
                            "A" to "Volt",
                            "B" to "Ohm",
                            "C" to "Ampere",
                            "D" to "Watt"
                        ),
                        explanation = "Ampere (A) is the SI base unit of electric current, named after French physicist Andre-Marie Ampere.",
                        isVerified = true,
                        updatedAt = now
                    ),
                    "hi" to LocalizedQuestionContent(
                        question = "विद्युत धारा (Electric Current) का SI मात्रक क्या है?",
                        options = mapOf(
                            "A" to "वोल्ट",
                            "B" to "ओम",
                            "C" to "एम्पीयर",
                            "D" to "वाट"
                        ),
                        explanation = "विद्युत धारा का SI मूल मात्रक एम्पीयर (A) है, जिसका नाम फ्रांसीसी भौतिक विज्ञानी आंद्रे-मैरी एम्पीयर के नाम पर रखा गया है।",
                        isVerified = true,
                        updatedAt = now
                    ),
                    "te" to LocalizedQuestionContent(
                        question = "విద్యుత్ ప్రవాహానికి (Electric Current) SI ప్రమాణం ఏది?",
                        options = mapOf(
                            "A" to "వోల్ట్",
                            "B" to "ఓమ్",
                            "C" to "ఆంపియర్",
                            "D" to "వాట్"
                        ),
                        explanation = "విద్యుత్ ప్రవాహానికి SI ప్రాథమిక ప్రమాణం ఆంపియర్ (A).",
                        isVerified = true,
                        updatedAt = now
                    )
                )
            )
        )
    }

    fun buildLocalizedExamNotifications(): List<AdminNotificationModel> {
        return listOf(
            MultilingualExamManager.createLocalizedNotification(
                examId = "APPSC_GROUP_2",
                notificationType = ExamNotificationType.HALL_TICKET_RELEASED,
                localizedContent = mapOf(
                    "en" to LocalizedNotificationContent(
                        title = "APPSC Group 2 Hall Ticket Released",
                        message = "Candidates can now check exam center details and review bilingual revision sets in Telugu and English.",
                        actionText = "Open Practice Sets"
                    ),
                    "te" to LocalizedNotificationContent(
                        title = "APPSC గ్రూప్-2 హాల్ టికెట్ విడుదలైంది",
                        message = "అభ్యర్థులు పరీక్షా కేంద్రం వివరాలను తనిఖీ చేసి, తెలుగు మరియు ఇంగ్లీష్‌లో రివిజన్ MCQ సెట్లను ప్రాక్టీస్ చేయవచ్చు.",
                        actionText = "ప్రాక్టీస్ సెట్లను తెరవండి"
                    )
                )
            ),
            MultilingualExamManager.createLocalizedNotification(
                examId = "SSC_MTS",
                notificationType = ExamNotificationType.NEW_MCQ_SETS,
                localizedContent = mapOf(
                    "en" to LocalizedNotificationContent(
                        title = "SSC MTS New Bilingual MCQ Sets Published",
                        message = "Verified Hindi + English General Awareness & Polity sets are now live with instant 1-tap language switching.",
                        actionText = "Start Bilingual Practice"
                    ),
                    "hi" to LocalizedNotificationContent(
                        title = "SSC MTS नए द्विभाषी MCQ सेट प्रकाशित",
                        message = "सत्यापित हिंदी + अंग्रेजी सामान्य जागरूकता और राजव्यवस्था सेट अब तुरंत भाषा स्विचिंग के साथ उपलब्ध हैं।",
                        actionText = "अभ्यास शुरू करें"
                    )
                )
            ),
            MultilingualExamManager.createLocalizedNotification(
                examId = "AP_DSC",
                notificationType = ExamNotificationType.EXAM_DATE_ANNOUNCED,
                localizedContent = mapOf(
                    "en" to LocalizedNotificationContent(
                        title = "AP DSC Examination Schedule Announced",
                        message = "Subject-wise examination dates are confirmed. Switch seamlessly between Telugu and English while revising.",
                        actionText = "View Syllabus"
                    ),
                    "te" to LocalizedNotificationContent(
                        title = "AP DSC పరీక్ష షెడ్యూల్ ప్రకటించబడింది",
                        message = "సబ్జెక్ట్ వారీ పరీక్ష తేదీలు ఖరారయ్యాయి. రివిజన్ సమయంలో తెలుగు మరియు ఇంగ్లీష్ మధ్య సులభంగా మారండి.",
                        actionText = "సిలబస్ చూడండి"
                    )
                )
            )
        )
    }
}
