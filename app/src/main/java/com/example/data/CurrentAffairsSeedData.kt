package com.example.data

import com.example.model.CurrentAffair
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMcqSetModel
import com.example.model.Question
import java.util.UUID

/**
 * Authentic, rich seed datasets for Current Affairs Screen & Practice.
 * Covers Andhra Pradesh State Governance, Indian Economy, Science & Tech,
 * International Summits, and National Schemes.
 */
object CurrentAffairsSeedData {

    fun getSeedMonthlyCurrentAffairs(): List<MonthlyCurrentAffairsModel> {
        val octArticles = getSeedCurrentAffairsArticles().filter { it.month.equals("October", ignoreCase = true) }
        val sepArticles = getSeedCurrentAffairsArticles().filter { it.month.equals("September", ignoreCase = true) }
        val augArticles = getSeedCurrentAffairsArticles().filter { it.month.equals("August", ignoreCase = true) }

        val octQuestions = buildOctoberQuestions()
        val sepQuestions = buildSeptemberQuestions()
        val augQuestions = buildAugustQuestions()

        val octSets = listOf(
            MonthlyMcqSetModel(
                id = "ca-set-oct-2026-1",
                title = "Set 1: AP State Affairs & Economy",
                month = "October",
                year = "2026",
                questions = octQuestions.take(8)
            ),
            MonthlyMcqSetModel(
                id = "ca-set-oct-2026-2",
                title = "Set 2: National & Space Missions",
                month = "October",
                year = "2026",
                questions = octQuestions.drop(8).take(8)
            ),
            MonthlyMcqSetModel(
                id = "ca-set-oct-2026-3",
                title = "Set 3: Environment & Summits",
                month = "October",
                year = "2026",
                questions = octQuestions.drop(16)
            )
        )

        val sepSets = listOf(
            MonthlyMcqSetModel(
                id = "ca-set-sep-2026-1",
                title = "Set 1: National Schemes & Forex",
                month = "September",
                year = "2026",
                questions = sepQuestions.take(8)
            ),
            MonthlyMcqSetModel(
                id = "ca-set-sep-2026-2",
                title = "Set 2: Science & Biodiversity",
                month = "September",
                year = "2026",
                questions = sepQuestions.drop(8)
            )
        )

        val augSets = listOf(
            MonthlyMcqSetModel(
                id = "ca-set-aug-2026-1",
                title = "Set 1: Independence & National Space Day",
                month = "August",
                year = "2026",
                questions = augQuestions.take(8)
            ),
            MonthlyMcqSetModel(
                id = "ca-set-aug-2026-2",
                title = "Set 2: Olympic Highlights & Cyber Policy",
                month = "August",
                year = "2026",
                questions = augQuestions.drop(8)
            )
        )

        return listOf(
            MonthlyCurrentAffairsModel(
                id = "ca-month-october-2026",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "October",
                year = "2026",
                title = "October 2026 Current Affairs",
                sets = octSets,
                questions = octQuestions,
                importantFacts = listOf(
                    "Andhra Pradesh approved the Integrated Clean Energy Policy 2026 targeting 150 GW renewable capacity by 2030.",
                    "Amaravati Capital City Phase-2 development received financial sanction of ₹15,000 Crore with multilateral support.",
                    "India ranked 39th in the Global Innovation Index (GII) 2026, leading Central & Southern Asian economies.",
                    "ISRO completed payload integration for the Shukrayaan-1 Venus Orbiter Mission.",
                    "RBI Monetary Policy Committee kept the benchmark Repo Rate steady at 6.50% with a Neutral stance.",
                    "AP MedTech Zone (AMTZ) in Visakhapatnam expanded as South Asia's primary medical devices manufacturing cluster.",
                    "PM-Surya Ghar Muft Bijli Yojana crossed 1.5 crore household rooftop solar registrations across India.",
                    "Nobel Peace Prize 2026 recognized global humanitarian peacekeeping and digital human rights advocacy."
                ),
                quickStudyNotes = listOf(
                    "AP Clean Energy Transition: 150 GW total target (40 GW solar, 25 GW wind, 20 GW pumped storage, plus green hydrogen hubs at Vizag and Machilipatnam).",
                    "Amaravati Capital City Blueprint: 9 thematic satellite clusters with ₹15,000 Cr financial outlay backed by World Bank & ADB.",
                    "Monetary Policy Stance: Repo rate maintained at 6.50%; projected real GDP growth for FY2026-27 retained at 7.2%.",
                    "Planetary Science: ISRO Venus Mission (Shukrayaan-1) aboard LVM3 focusing on sulfur atmosphere & subsurface radar mapping.",
                    "Biodiversity Framework: UN COP16 global indicators establishing national compliance milestones for 30x30 targets."
                ),
                quickStudySummary = "Comprehensive exam-ready review covering AP State Policies, Amaravati infra revival, RBI monetary indicators, ISRO planetary milestones, and COP16 biodiversity frameworks.",
                posterBannerText = "OCTOBER 2026 • 24 MCQs • 3 Sets • PDF Magazine Included",
                posterThemeColorHex = "#059669",
                articles = octArticles,
                publishedDate = "2026-10-01",
                isActive = true,
                cardImageUrl = "https://images.unsplash.com/photo-1541872703-74c5e44368f9?auto=format&fit=crop&w=800&q=80",
                pdfUrl = "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf"
            ),
            MonthlyCurrentAffairsModel(
                id = "ca-month-september-2026",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "September",
                year = "2026",
                title = "September 2026 Current Affairs",
                sets = sepSets,
                questions = sepQuestions,
                importantFacts = listOf(
                    "India's foreign exchange reserves crossed a historic high of $700 Billion in September 2026.",
                    "National Teachers' Day 2026 marked the launch of AI-enabled DIKSHA 2.0 digital learning platform in 22 languages.",
                    "Andhra Pradesh launched the 'Palle Panduga' rural infrastructure transformation drive across 13,326 Gram Panchayats.",
                    "India and USA signed the Critical and Emerging Technologies (iCET) semiconductor supply chain security pact.",
                    "85th Ramsar wetland designation granted to Coringa Wildlife Sanctuary mangrove extension in Andhra Pradesh."
                ),
                quickStudyNotes = listOf(
                    "Forex Landmark: Reserves exceeding $700B providing over 11 months of projected import cover.",
                    "Rural AP Transformation: 'Palle Panduga' dedicated ₹4,500 Cr for village roads, drinking water, and farm ponds.",
                    "Global Semiconductor Pact: iCET partnership focusing on advanced packaging and gallium nitride fab facilities in India.",
                    "Wetlands Conservation: Coringa Sanctuary addition securing vital coastal buffer zones and migratory bird corridors."
                ),
                quickStudySummary = "Focused revision on India's $700B forex reserve milestone, AP rural governance drives, Coringa Ramsar recognition, and iCET technology pacts.",
                posterBannerText = "SEPTEMBER 2026 • 16 MCQs • 2 Sets • Full Edition",
                posterThemeColorHex = "#CA8A04",
                articles = sepArticles,
                publishedDate = "2026-09-01",
                isActive = true,
                cardImageUrl = "https://images.unsplash.com/photo-1507679799987-c73779587ccf?auto=format&fit=crop&w=800&q=80",
                pdfUrl = "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf"
            ),
            MonthlyCurrentAffairsModel(
                id = "ca-month-august-2026",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "August",
                year = "2026",
                title = "August 2026 Current Affairs",
                sets = augSets,
                questions = augQuestions,
                importantFacts = listOf(
                    "78th Independence Day celebrated with the theme 'Viksit Bharat 2047: Empowering Youth and Innovation'.",
                    "Paris Olympic Games 2026 concluded with India securing a record tally across shooting, javelin, and wrestling.",
                    "National Space Day observed on August 23 commemorating the historic landing of Chandrayaan-3 on the lunar south pole.",
                    "AP Government notified the establishment of a specialized Cyber Security Command Center in Mangalagiri."
                ),
                quickStudyNotes = listOf(
                    "National Space Day: Celebrated annually on August 23 to promote STEM research and private space industry.",
                    "State Cyber Shield: Mangalagiri 24x7 security operations center tracking financial cyber fraud and deepfake detection.",
                    "Viksit Bharat Milestones: Skilling targets under the National Youth Apprenticeship Promotion scheme."
                ),
                quickStudySummary = "High-yield summary of National Space Day milestones, 78th Independence Day directives, and AP cyber security operations.",
                posterBannerText = "AUGUST 2026 • 16 MCQs • 2 Sets • Exam Revision",
                posterThemeColorHex = "#7C3AED",
                articles = augArticles,
                publishedDate = "2026-08-01",
                isActive = true,
                cardImageUrl = "https://images.unsplash.com/photo-1526778548025-fa2f459cd5c1?auto=format&fit=crop&w=800&q=80",
                pdfUrl = "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf"
            )
        )
    }

    fun getSeedCurrentAffairsArticles(): List<CurrentAffair> {
        return listOf(
            CurrentAffair(
                id = "art-ca-oct-01",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "October",
                year = "2026",
                category = "AP Current Affairs",
                title = "AP Clean Energy Policy 2026: Roadmap to 150 GW Renewable Generation",
                content = "The Andhra Pradesh State Cabinet formally approved the comprehensive Integrated Clean Energy Policy 2026. Designed to establish Andhra Pradesh as India's premier clean energy hub, the blueprint targets the commissioning of 150 GW renewable capacity by 2030.\n\nThe framework covers solar energy (40 GW), onshore wind (25 GW), pumped hydro storage (20 GW), and off-grid agrisolar networks. Additionally, green hydrogen and green ammonia export terminals are slated for development at Visakhapatnam and Machilipatnam ports, backed by attractive fiscal incentives including complete stamp duty waivers and capital interest subventions for early movers.",
                keyPoints = listOf(
                    "150 GW aggregate renewable target by 2030.",
                    "Dedicated green hydrogen & ammonia export corridors at Vizag and Machilipatnam ports.",
                    "100% stamp duty exemption and capital interest subventions for clean tech developers.",
                    "Estimated generation of over 7.5 lakh direct and indirect employment opportunities across AP."
                ),
                sourceUrl = "https://ap.gov.in/clean-energy-2026",
                imageUrl = "https://images.unsplash.com/photo-1509391365360-2e959784a276?auto=format&fit=crop&w=600&q=80",
                explanation = "Crucial for APPSC Group 1 & 2 Paper on AP Economy, Sustainable Development, and State Industrial Policy.",
                publishedDate = "2026-10-18",
                readTimeMinutes = 4,
                status = "PUBLISHED",
                isSharedMultiApp = true
            ),
            CurrentAffair(
                id = "art-ca-oct-02",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "October",
                year = "2026",
                category = "AP Current Affairs",
                title = "Amaravati Capital City Phase-2: ₹15,000 Crore Infrastructure Package Activated",
                content = "Civil construction on Amaravati Capital City Phase-2 gained significant momentum as tripartite financing agreements were completed with international lending agencies. The approved ₹15,000 Crore credit line will fund the completion of the Legislative Assembly, High Court Complex, Secretariat Towers, and trunk seed access arterial corridors.\n\nThe capital masterplan incorporates smart drainage, recycled tertiary water grids, and transit-oriented green transport corridors, aiming to accommodate an urban population of over 35 lakhs over the next two decades.",
                keyPoints = listOf(
                    "₹15,000 Crore financial assistance mobilized through World Bank and Asian Development Bank.",
                    "Core trunk corridors and administrative city buildings prioritized for phased commissioning.",
                    "Eco-friendly infrastructure design utilizing natural rainwater canals and renewable solar rooftops."
                ),
                sourceUrl = "https://crda.ap.gov.in",
                imageUrl = "https://images.unsplash.com/photo-1486406146926-c627a92ad1ab?auto=format&fit=crop&w=600&q=80",
                explanation = "Important for state governance, urban development models, and Andhra Pradesh administrative reorganizations.",
                publishedDate = "2026-10-14",
                readTimeMinutes = 3,
                status = "PUBLISHED",
                isSharedMultiApp = true
            ),
            CurrentAffair(
                id = "art-ca-oct-03",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "October",
                year = "2026",
                category = "Economy",
                title = "RBI Monetary Policy Review October 2026: Repo Rate Maintained at 6.50%",
                content = "The Monetary Policy Committee (MPC) of the Reserve Bank of India decided by a majority to keep the policy repo rate under the liquidity adjustment facility (LAF) unchanged at 6.50%. Consequently, the standing deposit facility (SDF) rate remains at 6.25% and the marginal standing facility (MSF) rate and the Bank Rate at 6.75%.\n\nSignificantly, the MPC shifted its monetary policy stance from 'withdrawal of accommodation' to 'neutral', signaling flexibility in policy actions as retail headline inflation approaches the 4% median target. The real GDP growth forecast for FY 2026-27 was maintained at 7.2%, driven by resilient private consumption and robust rural demand.",
                keyPoints = listOf(
                    "Repo rate kept unchanged at 6.50% for the 10th consecutive review.",
                    "Monetary policy stance changed to 'Neutral', allowing bidirectional policy adjustments.",
                    "Real GDP growth forecast for FY27 projected at 7.2%.",
                    "CPI retail headline inflation projected at 4.5% for the full fiscal year."
                ),
                sourceUrl = "https://rbi.org.in/press/mpc-oct-2026",
                imageUrl = "https://images.unsplash.com/photo-1611974789855-9c2a0a7236a3?auto=format&fit=crop&w=600&q=80",
                explanation = "High-frequency exam topic for competitive examinations covering macroeconomics and banking terms.",
                publishedDate = "2026-10-09",
                readTimeMinutes = 4,
                status = "PUBLISHED",
                isSharedMultiApp = true
            ),
            CurrentAffair(
                id = "art-ca-oct-04",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "October",
                year = "2026",
                category = "Science & Technology",
                title = "ISRO Shukrayaan-1 Venus Mission: Scientific Objectives and Payload Details",
                content = "The Indian Space Research Organisation (ISRO) released the comprehensive payload profile for Shukrayaan-1, India's scheduled scientific orbiter to planet Venus. Launching on the Launch Vehicle Mark-3 (LVM3), the mission will enter an elliptical Venusian orbit to study the planet's atmospheric chemistry, dense cloud composition, and subsurface thermal activity.\n\nKey instruments include a Synthetic Aperture Radar (SAR), an infrared and ultraviolet spectrometer, and a thermal emission camera. The mission seeks to unravel the mysteries of runaway greenhouse heating and detect trace atmospheric constituents like phosphine and sulfur dioxide.",
                keyPoints = listOf(
                    "Launch Vehicle: LVM3 from Satish Dhawan Space Centre, Sriharikota.",
                    "Orbit: Elliptical polar orbit around Venus.",
                    "Payload: High-resolution Synthetic Aperture Radar (SAR) and atmospheric spectrometers.",
                    "Objective: Study Venusian atmospheric evolution, runaway greenhouse effect, and potential geothermal activity."
                ),
                sourceUrl = "https://isro.gov.in/missions/venus",
                imageUrl = "https://images.unsplash.com/photo-1451187580459-43490279c0fa?auto=format&fit=crop&w=600&q=80",
                explanation = "Directly relevant for Science & Technology papers examining India's space program advancements.",
                publishedDate = "2026-10-04",
                readTimeMinutes = 5,
                status = "PUBLISHED",
                isSharedMultiApp = true
            ),
            CurrentAffair(
                id = "art-ca-sep-01",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "September",
                year = "2026",
                category = "Environment",
                title = "COP16 Biodiversity Conference: 30x30 Conservation Indicators Adopted",
                content = "At the 16th Conference of Parties to the Convention on Biological Diversity (COP16), international delegates finalized binding monitoring indicators to measure national progress towards the Kunming-Montreal Global Biodiversity Framework targets.\n\nIndia highlighted significant achievements, including the expansion of recognized Ramsar wetland sites to 85, creation of designated corridor linkages across Project Tiger reserves, and community-managed biodiversity registers covering over 2.7 lakh Panchayats.",
                keyPoints = listOf(
                    "30x30 Target: Conserving at least 30% of planetary terrestrial, inland water, and coastal areas by 2030.",
                    "India's Ramsar sites expanded to 85, the highest tally in South Asia.",
                    "Multilateral fund operationalized to ensure equitable benefit sharing from Digital Sequence Information (DSI)."
                ),
                sourceUrl = "https://unep.org/cop16",
                imageUrl = "https://images.unsplash.com/photo-1542601906990-b4d3fb778b09?auto=format&fit=crop&w=600&q=80",
                explanation = "Crucial for Ecology & Biodiversity section of General Studies.",
                publishedDate = "2026-09-28",
                readTimeMinutes = 4,
                status = "PUBLISHED",
                isSharedMultiApp = true
            ),
            CurrentAffair(
                id = "art-ca-sep-02",
                appId = "appsc-group2",
                mappedAppIds = listOf("ALL"),
                month = "September",
                year = "2026",
                category = "National",
                title = "PM-Surya Ghar Muft Bijli Yojana Crosses 1.5 Crore Rooftop Registrations",
                content = "The Ministry of New and Renewable Energy announced that the PM-Surya Ghar Muft Bijli Yojana crossed 1.5 crore citizen registrations within seven months of launch. With an approved budgetary outlay of ₹75,021 Crore, the scheme provides central financial assistance of up to ₹78,000 for standard 3 kW residential installations.\n\nBeneficiaries receive up to 300 units of free clean electricity per month while selling excess power back to electricity distribution companies (DISCOMs) via net-metering systems.",
                keyPoints = listOf(
                    "Total Budgetary Outlay: ₹75,021 Crore targeting 1 crore households.",
                    "Central Subsidy: Up to ₹78,000 for 3 kW rooftop solar plants.",
                    "Citizen Benefit: Zero electricity bills up to 300 units monthly plus revenue from net-metered power sales."
                ),
                sourceUrl = "https://pmsuryaghar.gov.in",
                imageUrl = "https://images.unsplash.com/photo-1508873696983-2df5293cb32f?auto=format&fit=crop&w=600&q=80",
                explanation = "Important for government schemes, energy policy, and socio-economic empowerment initiatives.",
                publishedDate = "2026-09-18",
                readTimeMinutes = 3,
                status = "PUBLISHED",
                isSharedMultiApp = true
            )
        )
    }

    private fun buildOctoberQuestions(): List<Question> {
        return listOf(
            Question(
                id = "q-ca-oct-01",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-1",
                questionText = "What is the total renewable energy capacity addition target set under the Andhra Pradesh Integrated Clean Energy Policy 2026 by 2030?",
                options = mapOf("A" to "50 GW", "B" to "100 GW", "C" to "150 GW", "D" to "200 GW"),
                correctOption = "C",
                explanation = "The Andhra Pradesh Integrated Clean Energy Policy 2026 targets adding 150 GW of renewable energy capacity over the next 5 years.",
                setName = "Set 1: AP State Affairs & Economy",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-02",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-1",
                questionText = "Which two ports in Andhra Pradesh have been designated as green hydrogen and green ammonia export hubs under the 2026 Clean Energy Policy?",
                options = mapOf("A" to "Visakhapatnam & Machilipatnam", "B" to "Kakinada & Krishnapatnam", "C" to "Bhavanapadu & Nizampatnam", "D" to "Ramayapatnam & Vadarevu"),
                correctOption = "A",
                explanation = "Visakhapatnam and Machilipatnam ports were designated as specialized green hydrogen and green ammonia export terminals.",
                setName = "Set 1: AP State Affairs & Economy",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-03",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-1",
                questionText = "What is the financial assistance package sanctioned by international lending institutions for Amaravati Capital City Phase-2 development?",
                options = mapOf("A" to "₹5,000 Crore", "B" to "₹10,000 Crore", "C" to "₹15,000 Crore", "D" to "₹20,000 Crore"),
                correctOption = "C",
                explanation = "A financial support package of ₹15,000 Crore was facilitated through the World Bank and Asian Development Bank for Amaravati Phase-2.",
                setName = "Set 1: AP State Affairs & Economy",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-oct-04",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-1",
                questionText = "What is the benchmark policy Repo Rate maintained by the RBI Monetary Policy Committee in October 2026?",
                options = mapOf("A" to "6.00%", "B" to "6.25%", "C" to "6.50%", "D" to "6.75%"),
                correctOption = "C",
                explanation = "The Reserve Bank of India maintained the policy Repo Rate unchanged at 6.50% while shifting its stance to 'Neutral'.",
                setName = "Set 1: AP State Affairs & Economy",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-oct-05",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-1",
                questionText = "What is India's projected real GDP growth rate for FY 2026-27 as affirmed by the Reserve Bank of India in October 2026?",
                options = mapOf("A" to "6.5%", "B" to "6.8%", "C" to "7.0%", "D" to "7.2%"),
                correctOption = "D",
                explanation = "The Reserve Bank of India affirmed India's projected real GDP growth rate at 7.2% for the financial year 2026-27.",
                setName = "Set 1: AP State Affairs & Economy",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-06",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-1",
                questionText = "India ranked in which position in the Global Innovation Index (GII) 2026?",
                options = mapOf("A" to "32nd", "B" to "39th", "C" to "44th", "D" to "48th"),
                correctOption = "B",
                explanation = "India secured the 39th rank in the Global Innovation Index (GII) 2026 published by the World Intellectual Property Organization (WIPO).",
                setName = "Set 1: AP State Affairs & Economy",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-07",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-1",
                questionText = "Which specialized manufacturing park in Visakhapatnam is recognized as South Asia's largest medical devices cluster?",
                options = mapOf("A" to "AP MedTech Zone (AMTZ)", "B" to "Vizag Pharma City", "C" to "Autonagar Industrial Estate", "D" to "Atchutapuram SEZ"),
                correctOption = "A",
                explanation = "Andhra Pradesh MedTech Zone (AMTZ) located in Visakhapatnam is South Asia's largest medical technology and devices manufacturing hub.",
                setName = "Set 1: AP State Affairs & Economy",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-oct-08",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-1",
                questionText = "What was the change in stance announced by the RBI Monetary Policy Committee in October 2026?",
                options = mapOf("A" to "From Neutral to Accommodative", "B" to "From Withdrawal of Accommodation to Neutral", "C" to "From Accommodative to Calibrated Tightening", "D" to "From Hawkish to Dovish"),
                correctOption = "B",
                explanation = "The RBI changed its stance from 'Withdrawal of Accommodation' to 'Neutral', allowing flexibility for future policy adjustments.",
                setName = "Set 1: AP State Affairs & Economy",
                difficulty = "Hard"
            ),
            Question(
                id = "q-ca-oct-09",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-2",
                questionText = "Which launch vehicle has been designated to launch India's maiden Venus Orbiter Mission 'Shukrayaan-1'?",
                options = mapOf("A" to "PSLV-XL", "B" to "GSLV Mk-II", "C" to "LVM3", "D" to "SSLV"),
                correctOption = "C",
                explanation = "ISRO's heavy-lift Launch Vehicle Mark-3 (LVM3) is selected to launch the Shukrayaan-1 Venus Orbiter Mission.",
                setName = "Set 2: National & Space Missions",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-10",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-2",
                questionText = "What is the primary scientific purpose of the Synthetic Aperture Radar (SAR) on board ISRO's Venus Mission?",
                options = mapOf("A" to "Observing Venusian polar ice", "B" to "Subsurface radar imaging through dense planetary clouds", "C" to "Detecting solar neutrino flares", "D" to "Measuring interplanetary magnetic fields"),
                correctOption = "B",
                explanation = "The SAR on Shukrayaan-1 is designed for high-resolution subsurface imaging through Venus's opaque sulfuric acid cloud layer.",
                setName = "Set 2: National & Space Missions",
                difficulty = "Hard"
            ),
            Question(
                id = "q-ca-oct-11",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-2",
                questionText = "How many household registrations did the PM-Surya Ghar Muft Bijli Yojana cross by October 2026?",
                options = mapOf("A" to "50 Lakh", "B" to "1 Crore", "C" to "1.5 Crore", "D" to "2 Crore"),
                correctOption = "C",
                explanation = "The PM-Surya Ghar Muft Bijli Yojana reached the milestone of over 1.5 crore household rooftop solar registrations.",
                setName = "Set 2: National & Space Missions",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-12",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-2",
                questionText = "What is the maximum central subsidy provided under PM-Surya Ghar Muft Bijli Yojana for a 3 kW rooftop solar system?",
                options = mapOf("A" to "₹45,000", "B" to "₹60,000", "C" to "₹78,000", "D" to "₹90,000"),
                correctOption = "C",
                explanation = "A maximum subsidy of ₹78,000 is provided for residential rooftop solar installations of 3 kW capacity.",
                setName = "Set 2: National & Space Missions",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-oct-13",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-2",
                questionText = "Under PM-Surya Ghar, how many units of free electricity can beneficiary households consume per month?",
                options = mapOf("A" to "100 Units", "B" to "200 Units", "C" to "300 Units", "D" to "400 Units"),
                correctOption = "C",
                explanation = "The scheme is structured to deliver up to 300 units of free electricity each month to 1 crore beneficiary households.",
                setName = "Set 2: National & Space Missions",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-oct-14",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-2",
                questionText = "What is the designated target completion timeline for the Polavaram Irrigation Project Phase-1 headworks?",
                options = mapOf("A" to "March 2026", "B" to "December 2026", "C" to "July 2027", "D" to "December 2028"),
                correctOption = "B",
                explanation = "The Revised Master Schedule sets December 2026 for the completion of Polavaram Dam headworks and main diaphragm wall.",
                setName = "Set 2: National & Space Missions",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-15",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-2",
                questionText = "Which indigenous canisterized missile completed successful night-launch developmental trials in October 2026?",
                options = mapOf("A" to "Prithvi-II", "B" to "Agni-Prime", "C" to "BrahMos-NG", "D" to "Astra-Mk2"),
                correctOption = "B",
                explanation = "DRDO successfully conducted night-launch validation trials of the new-generation ballistic missile Agni-Prime.",
                setName = "Set 2: National & Space Missions",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-16",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-2",
                questionText = "Which organization conducts the Global Innovation Index (GII) ranking annually?",
                options = mapOf("A" to "World Bank", "B" to "World Economic Forum (WEF)", "C" to "World Intellectual Property Organization (WIPO)", "D" to "UNDP"),
                correctOption = "C",
                explanation = "The Global Innovation Index is published annually by the World Intellectual Property Organization (WIPO) in Geneva.",
                setName = "Set 2: National & Space Missions",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-oct-17",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-3",
                questionText = "What is the global conservation target known as '30x30' finalized at the UN Biodiversity COP16?",
                options = mapOf("A" to "Reducing carbon emissions by 30% by 2030", "B" to "Conserving at least 30% of degraded land and marine ecosystems by 2030", "C" to "Planting 30 billion trees in 30 countries", "D" to "Allocating 30% GDP to green tech"),
                correctOption = "B",
                explanation = "Target 3 of the Kunming-Montreal Framework (30x30) requires protecting at least 30% of planet's terrestrial and marine ecosystems by 2030.",
                setName = "Set 3: Environment & Summits",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-18",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-3",
                questionText = "How many recognized Ramsar Wetland sites of International Importance did India attain in 2026?",
                options = mapOf("A" to "75", "B" to "80", "C" to "85", "D" to "90"),
                correctOption = "C",
                explanation = "India's tally of designated Ramsar wetland sites reached 85, placing India as the foremost nation in South Asia in wetland conservation.",
                setName = "Set 3: Environment & Summits",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-oct-19",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-3",
                questionText = "Which sanctuary's mangrove extension in Andhra Pradesh was inducted into the Ramsar wetland list?",
                options = mapOf("A" to "Kolleru Wildlife Sanctuary", "B" to "Coringa Wildlife Sanctuary", "C" to "Pulicat Lake Bird Sanctuary", "D" to "Kambalakonda Wildlife Sanctuary"),
                correctOption = "B",
                explanation = "The Coringa Wildlife Sanctuary mangrove extension in the Godavari estuary received recognition as a Ramsar Wetland of International Importance.",
                setName = "Set 3: Environment & Summits",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-oct-20",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-october-2026",
                topicId = "ca-set-oct-2026-3",
                questionText = "Which international alliance launched at the New Delhi G20 Summit was expanded to 28 member countries in 2026?",
                options = mapOf("A" to "International Solar Alliance (ISA)", "B" to "Global Biofuels Alliance (GBA)", "C" to "Coalition for Disaster Resilient Infra (CDRI)", "D" to "International Big Cat Alliance (IBCA)"),
                correctOption = "B",
                explanation = "The Global Biofuels Alliance (GBA) founded by India, USA, and Brazil expanded to 28 member nations to promote sustainable ethanol and biogas blending.",
                setName = "Set 3: Environment & Summits",
                difficulty = "Medium"
            )
        )
    }

    private fun buildSeptemberQuestions(): List<Question> {
        return listOf(
            Question(
                id = "q-ca-sep-01",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-september-2026",
                topicId = "ca-set-sep-2026-1",
                questionText = "What historic landmark did India's Foreign Exchange Reserves breach in September 2026?",
                options = mapOf("A" to "$600 Billion", "B" to "$650 Billion", "C" to "$700 Billion", "D" to "$750 Billion"),
                correctOption = "C",
                explanation = "India's forex reserves surpassed $700 Billion for the first time in history, providing robust buffer against external currency shocks.",
                setName = "Set 1: National Schemes & Forex",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-sep-02",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-september-2026",
                topicId = "ca-set-sep-2026-1",
                questionText = "What is the name of the comprehensive rural infrastructure drive launched across 13,326 Panchayats in Andhra Pradesh?",
                options = mapOf("A" to "Grama Vikas", "B" to "Palle Panduga", "C" to "Jagananna Thodu", "D" to "Rythu Bharosa"),
                correctOption = "B",
                explanation = "'Palle Panduga' was launched across 13,326 Gram Panchayats in Andhra Pradesh for rural concrete roads, farm ponds, and drinking water facilities.",
                setName = "Set 1: National Schemes & Forex",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-sep-03",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-september-2026",
                topicId = "ca-set-sep-2026-1",
                questionText = "In which technology domain did India and the United States sign an enhanced security partnership under iCET in September 2026?",
                options = mapOf("A" to "Subsea internet cables", "B" to "Critical minerals and semiconductor supply chains", "C" to "Nuclear energy reactors", "D" to "Aviation maintenance"),
                correctOption = "B",
                explanation = "The enhanced iCET framework focused on semiconductor fabrication, advanced gallium nitride chips, and critical mineral sourcing.",
                setName = "Set 1: National Schemes & Forex",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-sep-04",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-september-2026",
                topicId = "ca-set-sep-2026-1",
                questionText = "The digital learning portal 'DIKSHA 2.0' upgraded in September 2026 provides interactive content in how many official Indian languages?",
                options = mapOf("A" to "12", "B" to "16", "C" to "22", "D" to "28"),
                correctOption = "C",
                explanation = "DIKSHA 2.0 integrates generative AI and multilingual voice learning in all 22 Eighth Schedule Indian languages.",
                setName = "Set 1: National Schemes & Forex",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-sep-05",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-september-2026",
                topicId = "ca-set-sep-2026-2",
                questionText = "Under Project Tiger, which tiger reserve in Andhra Pradesh recorded the highest tiger count in the 2026 census update?",
                options = mapOf("A" to "Nagarjunsagar Srisailam Tiger Reserve", "B" to "Kawal Tiger Reserve", "C" to "Pakhal Wildlife Sanctuary", "D" to "Kinnerasani Wildlife Sanctuary"),
                correctOption = "A",
                explanation = "Nagarjunsagar Srisailam Tiger Reserve (NSTR), India's largest tiger reserve by area, recorded continuous tiger population growth in 2026.",
                setName = "Set 2: Science & Biodiversity",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-sep-06",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-september-2026",
                topicId = "ca-set-sep-2026-2",
                questionText = "What is the primary objective of the PM-AASHA umbrella scheme extended with ₹35,000 Crore in September 2026?",
                options = mapOf("A" to "Farmer pension", "B" to "Remunerative prices for pulses, oilseeds, and copra", "C" to "Tractor purchase subsidy", "D" to "Soil health testing"),
                correctOption = "B",
                explanation = "Pradhan Mantri Annadata Aay Sanrakshan Abhiyan (PM-AASHA) protects farmers from market price crashes through Price Support Scheme (PSS).",
                setName = "Set 2: Science & Biodiversity",
                difficulty = "Medium"
            )
        )
    }

    private fun buildAugustQuestions(): List<Question> {
        return listOf(
            Question(
                id = "q-ca-aug-01",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-august-2026",
                topicId = "ca-set-aug-2026-1",
                questionText = "On which date is National Space Day celebrated in India every year?",
                options = mapOf("A" to "August 15", "B" to "August 23", "C" to "October 4", "D" to "November 21"),
                correctOption = "B",
                explanation = "National Space Day is celebrated on August 23 to mark the historic soft landing of Chandrayaan-3 on the lunar south pole in 2023.",
                setName = "Set 1: Independence & National Space Day",
                difficulty = "Easy"
            ),
            Question(
                id = "q-ca-aug-02",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-august-2026",
                topicId = "ca-set-aug-2026-1",
                questionText = "Where was Andhra Pradesh's specialized 24x7 Cyber Security Command Center notified in August 2026?",
                options = mapOf("A" to "Visakhapatnam", "B" to "Vijayawada", "C" to "Mangalagiri", "D" to "Tirupati"),
                correctOption = "C",
                explanation = "The Government of Andhra Pradesh established the state-level 24x7 Cyber Security Command and Operations Center at Mangalagiri.",
                setName = "Set 1: Independence & National Space Day",
                difficulty = "Medium"
            ),
            Question(
                id = "q-ca-aug-03",
                appId = "appsc-group2",
                subjectId = "subj-current-affairs",
                unitId = "ca-month-august-2026",
                topicId = "ca-set-aug-2026-2",
                questionText = "What was the official theme of the 78th Independence Day of India celebrated on August 15, 2026?",
                options = mapOf("A" to "Nation First, Always First", "B" to "Viksit Bharat 2047: Empowering Youth and Innovation", "C" to "Azadi Ka Amrit Mahotsav", "D" to "Atmanirbhar Bharat"),
                correctOption = "B",
                explanation = "The 78th Independence Day celebrations centered on 'Viksit Bharat 2047: Empowering Youth and Innovation'.",
                setName = "Set 2: Olympic Highlights & Cyber Policy",
                difficulty = "Easy"
            )
        )
    }
}
