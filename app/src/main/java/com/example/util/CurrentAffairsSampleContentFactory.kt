package com.example.util

import com.example.model.CurrentAffair
import com.example.model.ImportantFactItem
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMagazineContent
import com.example.model.MonthlyMagazineSection
import com.example.model.MonthlyMcqSetModel
import com.example.model.MonthlyPosterItem
import com.example.model.Question

/**
 * Generates realistic APPSC Group-2 exam-oriented sample/test content across all Current Affairs
 * modules (Monthly Posters, Independent Magazines, Articles across multiple categories,
 * Month-wise Important Facts, Complete 10-Question MCQ Sets with 4 options + explanations,
 * Quick Study notes, and Independent Monthly PDFs).
 *
 * CRITICAL GOVERNANCE:
 * - Every generated record is explicitly tagged with `isSampleContent = true` and starts
 *   UNPUBLISHED (`status = "DRAFT"`, `isActive = false`) so it is NEVER visible on user
 *   screens until an Admin explicitly verifies and publishes it via the Admin Panel.
 */
object CurrentAffairsSampleContentFactory {

    data class SamplePackBundle(
        val editions: List<MonthlyCurrentAffairsModel>,
        val articles: List<CurrentAffair>
    )

    fun buildUnpublishedAppscGroup2SamplePack(appId: String): SamplePackBundle {
        val normalizedAppId = appId.ifBlank { "appsc-group2" }
        val novEdition = buildNovember2026SampleEdition(normalizedAppId)
        val octEdition = buildOctober2026SampleEdition(normalizedAppId)
        val articles = buildNovember2026SampleArticles(normalizedAppId) +
            buildOctober2026SampleArticles(normalizedAppId)
        return SamplePackBundle(
            editions = listOf(novEdition, octEdition),
            articles = articles
        )
    }

    /**
     * Converts an unpublished (or draft) edition + its month articles into a published or
     * unpublished/archived state when Admin explicitly verifies and clicks Publish / Unpublish / Archive.
     */
    fun applyEditionLifecycle(
        edition: MonthlyCurrentAffairsModel,
        publish: Boolean,
        archive: Boolean = false
    ): MonthlyCurrentAffairsModel {
        val targetStatus = when {
            archive -> "ARCHIVED"
            publish -> "PUBLISHED"
            else -> "DRAFT"
        }
        return edition.copy(
            isActive = publish && !archive,
            isArchived = archive,
            posters = edition.posters.map { it.copy(status = targetStatus, updatedAt = System.currentTimeMillis()) },
            magazine = edition.magazine?.copy(status = targetStatus, updatedAt = System.currentTimeMillis()),
            factItems = edition.factItems.map { it.copy(status = targetStatus, updatedAt = System.currentTimeMillis()) },
            pdfStatus = targetStatus,
            quickStudyStatus = targetStatus,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun buildNovember2026SampleEdition(appId: String): MonthlyCurrentAffairsModel {
        val editionId = "sample-ca-november-2026-$appId"
        val setId = "sample-set-nov-2026-1-$appId"
        val now = System.currentTimeMillis()

        val questions = listOf(
            Question(
                id = "sample-q-nov-1-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which greenfield deep-water port in Andhra Pradesh recently commissioned its Phase-I container terminal under the Maritime Amrit Kaal Vision?",
                options = mapOf(
                    "A" to "Machilipatnam Port",
                    "B" to "Ramayapatnam Port",
                    "C" to "Mulapeta Port",
                    "D" to "Kakinada Gateway Port"
                ),
                correctOption = "B",
                explanation = "Ramayapatnam Port in SPSR Nellore district was prioritized for early Phase-I commissioning to handle bulk and container cargo along the east coast.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("AP Current Affairs", "Infrastructure")
            ),
            Question(
                id = "sample-q-nov-2-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Under the National Green Hydrogen Mission, which coastal city of Andhra Pradesh was selected for a dedicated Green Hydrogen & Ammonia Export Hub?",
                options = mapOf(
                    "A" to "Visakhapatnam",
                    "B" to "Rajahmundry",
                    "C" to "Ongole",
                    "D" to "Tirupati"
                ),
                correctOption = "A",
                explanation = "Visakhapatnam (Pudimadaka cluster) was designated as a major Green Hydrogen Hub leveraging coastal access, renewable power corridors, and port logistics.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("AP Current Affairs", "Environment")
            ),
            Question(
                id = "sample-q-nov-3-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "What is the primary mandate of the 16th Finance Commission constituted under Article 280 of the Constitution of India?",
                options = mapOf(
                    "A" to "Formulating monetary policy repo rates",
                    "B" to "Recommending tax devolution and grants-in-aid for 2026–2031",
                    "C" to "Auditing public sector undertakings",
                    "D" to "Setting GST compensation cess rates permanently"
                ),
                correctOption = "B",
                explanation = "The 16th Finance Commission recommends vertical and horizontal devolution of central taxes and grants-in-aid to states for the five-year award period starting April 1, 2026.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("Economy", "Polity")
            ),
            Question(
                id = "sample-q-nov-4-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which Indian launch vehicle is designated to carry the uncrewed Gaganyaan orbital flight test module from Sriharikota?",
                options = mapOf(
                    "A" to "PSLV-XL",
                    "B" to "SSLV-D3",
                    "C" to "HLVM3 (Human-Rated LVM3)",
                    "D" to "GSLV Mk-II"
                ),
                correctOption = "C",
                explanation = "ISRO's Human-Rated Launch Vehicle Mark-3 (HLVM3), equipped with the Crew Escape System, launches from Satish Dhawan Space Centre, Sriharikota.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("Science & Technology", "AP Current Affairs")
            ),
            Question(
                id = "sample-q-nov-5-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which wetland ecosystem in Andhra Pradesh is recognized under the Ramsar Convention and serves as a key freshwater sanctuary between the Krishna and Godavari deltas?",
                options = mapOf(
                    "A" to "Pulicat Lagoon",
                    "B" to "Kolleru Lake",
                    "C" to "Kambalakonda Reservoir",
                    "D" to "Somasila Backwaters"
                ),
                correctOption = "B",
                explanation = "Kolleru Lake is Andhra Pradesh's Ramsar-designated freshwater wetland located between the Krishna and Godavari river basins and is vital for migratory birds.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("Environment", "AP Current Affairs")
            ),
            Question(
                id = "sample-q-nov-6-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which index published by NITI Aayog benchmarks Indian states on logistics ease, export readiness, and trade infrastructure?",
                options = mapOf(
                    "A" to "Export Preparedness Index (EPI)",
                    "B" to "Consumer Price Index",
                    "C" to "Index of Industrial Production",
                    "D" to "Financial Stability Index"
                ),
                correctOption = "A",
                explanation = "NITI Aayog's Export Preparedness Index evaluates states across Policy, Business Ecosystem, Export Ecosystem, and Export Performance pillars.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("Economy", "National")
            ),
            Question(
                id = "sample-q-nov-7-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "The IndiaAI Mission aims primarily to strengthen which foundational pillar of India's digital public infrastructure?",
                options = mapOf(
                    "A" to "Submarine optical cable laying only",
                    "B" to "Sovereign GPU compute capacity, indigenous foundation models, and datasets",
                    "C" to "Replacing UPI with cryptocurrency ledgers",
                    "D" to "Privatizing telecom spectrum auctions"
                ),
                correctOption = "B",
                explanation = "IndiaAI focuses on expanding national GPU compute access, curating non-personal datasets (AIKosh), developing indigenous LLMs, and promoting safe AI adoption.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("Science & Technology", "National")
            ),
            Question(
                id = "sample-q-nov-8-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which industrial corridor node in Andhra Pradesh links Kopparthy (Kadapa) and Orvakal (Kurnool) for electronics and EV manufacturing?",
                options = mapOf(
                    "A" to "Delhi-Mumbai Industrial Corridor",
                    "B" to "Visakhapatnam-Chennai & Hyderabad-Bengaluru Industrial Corridors",
                    "C" to "Amritsar-Kolkata Industrial Corridor",
                    "D" to "East-West Dedicated Freight Corridor"
                ),
                correctOption = "B",
                explanation = "Kopparthy (VCIC) and Orvakal (HBIC) are NICDC-approved plug-and-play industrial smart city nodes accelerating Rayalaseema manufacturing.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("AP Current Affairs", "Economy")
            ),
            Question(
                id = "sample-q-nov-9-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "What is the key objective of the MISHTI scheme implemented across India's coastal states including Andhra Pradesh?",
                options = mapOf(
                    "A" to "Subsidizing sugar mill modernization",
                    "B" to "Mangrove plantation and coastal habitat restoration",
                    "C" to "High-speed inland waterway dredging",
                    "D" to "Micro-irrigation in arid deserts"
                ),
                correctOption = "B",
                explanation = "MISHTI (Mangrove Initiative for Shoreline Habitats & Tangible Incomes) promotes mangrove restoration along coastlines such as Coringa and Krishna estuaries.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("Environment", "Schemes")
            ),
            Question(
                id = "sample-q-nov-10-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which statutory framework governs the Reserve Bank of India's flexible inflation targeting band of 4% (+/- 2%)?",
                options = mapOf(
                    "A" to "Banking Regulation Act, 1949",
                    "B" to "Amended Reserve Bank of India Act, 1934 (Section 45ZA)",
                    "C" to "SEBI Act, 1992",
                    "D" to "FEMA, 1999"
                ),
                correctOption = "B",
                explanation = "Section 45ZA of the RBI Act, 1934 mandates the Central Government, in consultation with RBI, to determine the inflation target once every five years.",
                setName = "Set 1",
                difficulty = "Hard",
                tags = listOf("Economy", "National")
            )
        )

        return MonthlyCurrentAffairsModel(
            id = editionId,
            appId = appId,
            mappedAppIds = listOf(appId),
            month = "November",
            year = "2026",
            title = "November 2026 Current Affairs [SAMPLE]",
            isActive = false,
            isArchived = false,
            isSampleContent = true,
            publishedDate = "2026-11-18",
            startDate = "2026-01-01",
            endDate = "9999-12-31",
            posterBannerText = "APPSC Group-2 High-Yield Monthly Digest • Sample Edition",
            posterThemeColorHex = "#059669",
            posters = listOf(
                MonthlyPosterItem(
                    id = "sample-poster-nov-1-$appId",
                    title = "November 2026 APPSC Group-2 Special Magazine",
                    caption = "AP Maritime Corridors, 16th Finance Commission & IndiaAI Briefing",
                    month = "November",
                    year = "2026",
                    displayOrder = 0,
                    status = "DRAFT",
                    themeColorHex = "#059669",
                    createdAt = now,
                    updatedAt = now
                )
            ),
            magazine = MonthlyMagazineContent(
                id = "sample-mag-nov-2026-$appId",
                title = "November 2026 Analytical Magazine [SAMPLE]",
                subtitle = "APPSC Group-2 Prelims & Mains Integrated Issue",
                magazinePdfUrl = "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf",
                editorialSummary = "## November 2026 Cover Briefing\nThis sample issue synthesizes Andhra Pradesh coastal infrastructure milestones, 16th Finance Commission fiscal federalism debates, and ISRO's Sriharikota mission roadmap for APPSC Group-2 aspirants.",
                sections = listOf(
                    MonthlyMagazineSection(
                        id = "sample-sec-nov-1",
                        heading = "Andhra Pradesh Blue Economy & Port-Led Industrialization",
                        body = "Ramayapatnam, Machilipatnam, and Mulapeta ports anchor Andhra Pradesh's port-led industrial growth strategy alongside VCIC and HBIC smart industrial nodes.",
                        displayOrder = 0
                    ),
                    MonthlyMagazineSection(
                        id = "sample-sec-nov-2",
                        heading = "Science, Space & Sovereign AI Milestones",
                        body = "Sriharikota's HLVM3 readiness tests and IndiaAI's sovereign GPU compute initiative form high-probability questions for Group-2 Science & Technology Paper II.",
                        displayOrder = 1
                    )
                ),
                status = "DRAFT",
                publishedDate = "2026-11-18",
                updatedAt = now
            ),
            pdfUrl = "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf",
            pdfTitle = "November 2026 Monthly Compilation PDF [SAMPLE]",
            pdfFileSizeBytes = 2_450_000L,
            pdfStatus = "DRAFT",
            pdfPublishedDate = "2026-11-18",
            factItems = listOf(
                ImportantFactItem(
                    id = "sample-fact-nov-1-$appId",
                    title = "Pudimadaka Green Hydrogen Hub",
                    text = "NTPC Green Energy and AP Government advance India's first large-scale coastal Green Hydrogen Hub near Visakhapatnam.",
                    details = "The project targets multi-gigawatt electrolyser manufacturing, green ammonia exports, and renewable grid integration under the National Green Hydrogen Mission.",
                    category = "AP Current Affairs",
                    isHighlighted = true,
                    source = "AP Energy Department & MNRE",
                    month = "November",
                    year = "2026",
                    displayOrder = 0,
                    status = "DRAFT"
                ),
                ImportantFactItem(
                    id = "sample-fact-nov-2-$appId",
                    title = "Coringa Mangrove Restoration under MISHTI",
                    text = "Enhanced coastal mangrove belts in Kakinada and Krishna estuaries strengthen cyclone resilience and blue-carbon sequestration.",
                    details = "Coringa Wildlife Sanctuary holds India's second-largest stretch of mangroves after the Sundarbans and supports smooth-coated otters and fishing cats.",
                    category = "Environment",
                    isHighlighted = true,
                    source = "MoEFCC Coastal Bulletin",
                    month = "November",
                    year = "2026",
                    displayOrder = 1,
                    status = "DRAFT"
                ),
                ImportantFactItem(
                    id = "sample-fact-nov-3-$appId",
                    title = "Kopparthy & Orvakal NICDC Industrial Nodes",
                    text = "Two flagship plug-and-play industrial smart cities in Rayalaseema accelerate electronics, solar, and EV component ecosystems.",
                    details = "Approved under the National Industrial Corridor Development Programme (NICDC) to create balanced regional growth across Kadapa and Kurnool districts.",
                    category = "Economy",
                    isHighlighted = false,
                    source = "DPIIT / NICDC Release",
                    month = "November",
                    year = "2026",
                    displayOrder = 2,
                    status = "DRAFT"
                ),
                ImportantFactItem(
                    id = "sample-fact-nov-4-$appId",
                    title = "ISRO HLVM3 Orbital Qualification",
                    text = "Satish Dhawan Space Centre, Sriharikota completes integrated stage checks for human-rated launch operations.",
                    details = "Tests validate crew escape avionics, environmental control life support systems, and recovery protocols in the Bay of Bengal.",
                    category = "Science & Technology",
                    isHighlighted = false,
                    source = "ISRO Press Note",
                    month = "November",
                    year = "2026",
                    displayOrder = 3,
                    status = "DRAFT"
                )
            ),
            sets = listOf(
                MonthlyMcqSetModel(
                    id = setId,
                    title = "Set 1 • Nov High-Yield",
                    month = "November",
                    year = "2026",
                    questions = questions
                )
            ),
            quickStudySummary = "November 2026 rapid revision covers AP port-led corridors (Ramayapatnam, Kopparthy, Orvakal), 16th Finance Commission devolution terms, HLVM3 Sriharikota tests, and MISHTI mangrove conservation.",
            quickStudyNotes = listOf(
                "Ramayapatnam Port (Nellore) & Pudimadaka Green Hydrogen Hub (Visakhapatnam) anchor AP's coastal growth.",
                "16th Finance Commission (Article 280) award period runs from April 1, 2026 to March 31, 2031.",
                "Kolleru Lake (freshwater Ramsar site) lies between the Krishna and Godavari deltas.",
                "RBI flexible inflation targeting band of 4% (+/- 2%) is anchored in Section 45ZA of the RBI Act, 1934."
            ),
            quickStudyStatus = "DRAFT",
            displayOrder = 0,
            updatedAt = now
        )
    }

    private fun buildOctober2026SampleEdition(appId: String): MonthlyCurrentAffairsModel {
        val editionId = "sample-ca-october-2026-$appId"
        val setId = "sample-set-oct-2026-1-$appId"
        val now = System.currentTimeMillis() - 10_000L

        val questions = listOf(
            Question(
                id = "sample-q-oct-1-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Polavaram Multipurpose Irrigation Project is constructed across which major river of Andhra Pradesh?",
                options = mapOf(
                    "A" to "Krishna River",
                    "B" to "Godavari River",
                    "C" to "Penna River",
                    "D" to "Vamsadhara River"
                ),
                correctOption = "B",
                explanation = "Polavaram is a National Project built across the Godavari River in Eluru / Alluri Sitharama Raju region to support irrigation, hydropower, and Godavari–Krishna interlinking.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("AP Current Affairs")
            ),
            Question(
                id = "sample-q-oct-2-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which Indian initiative integrates digital health records through a 14-digit unique health identifier for citizens?",
                options = mapOf(
                    "A" to "Ayushman Bharat Digital Mission (ABDM)",
                    "B" to "PM-KISAN Samman Nidhi",
                    "C" to "Jal Jeevan Mission",
                    "D" to "SVAMITVA Scheme"
                ),
                correctOption = "A",
                explanation = "ABDM issues the Ayushman Bharat Health Account (ABHA) 14-digit ID enabling interoperable digital health records across hospitals and clinics.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("National", "Schemes")
            ),
            Question(
                id = "sample-q-oct-3-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which agro-climatic export commodity of Andhra Pradesh holds a Geographical Indication (GI) tag and is renowned globally for its pungency and colour?",
                options = mapOf(
                    "A" to "Guntur Sannam Chilli",
                    "B" to "Darjeeling Orthodox Tea",
                    "C" to "Kashmir Saffron",
                    "D" to "Malabar Pepper"
                ),
                correctOption = "A",
                explanation = "Guntur Sannam Chilli (S4 variety) is a celebrated GI-tagged spice crop of Andhra Pradesh accounting for a major share of India's chilli exports.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("AP Current Affairs", "Economy")
            ),
            Question(
                id = "sample-q-oct-4-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "The National Quantum Mission focuses on building intermediate-scale quantum computers using which four thematic hubs?",
                options = mapOf(
                    "A" to "Quantum Computing, Communications, Sensing & Metrology, and Materials",
                    "B" to "Robotics, Drones, 3D Printing, and Textiles",
                    "C" to "Coal Gasification, Thermal Power, Hydro, and Wind",
                    "D" to "Biotech, Fisheries, Horticulture, and Dairy"
                ),
                correctOption = "A",
                explanation = "DST's National Quantum Mission established four Thematic Hubs (T-Hubs) covering Quantum Computing, Quantum Communication, Quantum Sensing & Metrology, and Quantum Materials & Devices.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("Science & Technology")
            ),
            Question(
                id = "sample-q-oct-5-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which Article of the Indian Constitution provides for the Goods and Services Tax (GST) Council as a federal decision-making body?",
                options = mapOf(
                    "A" to "Article 246",
                    "B" to "Article 279A",
                    "C" to "Article 282",
                    "D" to "Article 300A"
                ),
                correctOption = "B",
                explanation = "Inserted by the 101st Constitutional Amendment Act, 2016, Article 279A establishes the GST Council chaired by the Union Finance Minister.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("Economy", "Polity")
            ),
            Question(
                id = "sample-q-oct-6-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which Eastern Ghats biosphere reserve in Andhra Pradesh is famous for Red Sanders (Pterocarpus santalinus) endemism?",
                options = mapOf(
                    "A" to "Seshachalam Hills Biosphere Reserve",
                    "B" to "Nilgiri Biosphere Reserve",
                    "C" to "Similipal Biosphere Reserve",
                    "D" to "Agasthyamalai Biosphere Reserve"
                ),
                correctOption = "A",
                explanation = "Seshachalam Hills Biosphere Reserve spanning Tirupati and Annamayya/Kadapa hills is the prime endemic habitat of Red Sanders.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("Environment", "AP Current Affairs")
            ),
            Question(
                id = "sample-q-oct-7-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "What does the PM-Surya Ghar: Muft Bijli Yojana primarily promote across Indian households?",
                options = mapOf(
                    "A" to "Rooftop solar photovoltaic installations with direct subsidy support",
                    "B" to "Free LPG cylinders for rural cooperatives",
                    "C" to "Diesel generator replacement in factories",
                    "D" to "Underground metro electrification"
                ),
                correctOption = "A",
                explanation = "PM-Surya Ghar targets 1 crore residential rooftop solar installations offering up to 300 units of free electricity monthly and capital subsidies.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("Environment", "National")
            ),
            Question(
                id = "sample-q-oct-8-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which digital payment rail developed by NPCI enables instant cross-border remittances with partner nations like Singapore and UAE?",
                options = mapOf(
                    "A" to "NEFT Batch Clearing",
                    "B" to "Unified Payments Interface (UPI) Global Linkage",
                    "C" to "MICR Cheque Truncation",
                    "D" to "RTGS Domestic Corridor"
                ),
                correctOption = "B",
                explanation = "NPCI International (NIPL) links UPI with international fast-payment systems such as Singapore's PayNow and UAE's AANI for low-cost real-time remittances.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("Economy", "Science & Technology")
            ),
            Question(
                id = "sample-q-oct-9-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which constitutional amendment lowered the voting age in India from 21 years to 18 years?",
                options = mapOf(
                    "A" to "42nd Amendment Act",
                    "B" to "61st Amendment Act, 1988",
                    "C" to "73rd Amendment Act",
                    "D" to "86th Amendment Act"
                ),
                correctOption = "B",
                explanation = "The 61st Constitutional Amendment Act, 1988 amended Article 326 to lower the voting age for Lok Sabha and State Assembly elections from 21 to 18 years.",
                setName = "Set 1",
                difficulty = "Easy",
                tags = listOf("National", "Polity")
            ),
            Question(
                id = "sample-q-oct-10-$appId",
                appId = appId,
                subjectId = "subj-current-affairs",
                unitId = editionId,
                topicId = setId,
                subtopic = "Set 1",
                questionText = "Which renewable energy storage technology is being aggressively deployed across Kurnool and Anantapur districts of Andhra Pradesh?",
                options = mapOf(
                    "A" to "Pumped Storage Hydropower (PSP) integrated with Solar & Wind",
                    "B" to "Geothermal steam turbines",
                    "C" to "Tidal barrage locks",
                    "D" to "Biomass coal co-firing exclusively"
                ),
                correctOption = "A",
                explanation = "Andhra Pradesh's Pinnapuram (Kurnool) integrated renewable energy storage project pioneers round-the-clock power by pairing Pumped Storage Hydropower with solar and wind.",
                setName = "Set 1",
                difficulty = "Medium",
                tags = listOf("AP Current Affairs", "Environment")
            )
        )

        return MonthlyCurrentAffairsModel(
            id = editionId,
            appId = appId,
            mappedAppIds = listOf(appId),
            month = "October",
            year = "2026",
            title = "October 2026 Current Affairs [SAMPLE]",
            isActive = false,
            isArchived = false,
            isSampleContent = true,
            publishedDate = "2026-10-28",
            startDate = "2026-01-01",
            endDate = "9999-12-31",
            posterBannerText = "October 2026 APPSC Group-2 Digest • Sample Edition",
            posterThemeColorHex = "#C58B2A",
            posters = listOf(
                MonthlyPosterItem(
                    id = "sample-poster-oct-1-$appId",
                    title = "October 2026 APPSC Group-2 Foundation Magazine",
                    caption = "Polavaram Progress, Pinnapuram Pumped Storage & National Quantum Mission",
                    month = "October",
                    year = "2026",
                    displayOrder = 0,
                    status = "DRAFT",
                    themeColorHex = "#C58B2A",
                    createdAt = now,
                    updatedAt = now
                )
            ),
            magazine = MonthlyMagazineContent(
                id = "sample-mag-oct-2026-$appId",
                title = "October 2026 Editorial Magazine [SAMPLE]",
                subtitle = "Economy, Ecology & Governance Digest",
                magazinePdfUrl = "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf",
                editorialSummary = "## October 2026 Cover Story\nComprehensive analysis of Andhra Pradesh's Pumped Storage Renewable Energy leadership, Polavaram irrigation engineering progress, and India's National Quantum Mission hubs.",
                sections = listOf(
                    MonthlyMagazineSection(
                        id = "sample-sec-oct-1",
                        heading = "Round-the-Clock Green Energy in Rayalaseema",
                        body = "Pinnapuram's integrated Solar-Wind-Pumped Storage Hydropower model positions Andhra Pradesh as India's grid-scale clean energy balancing leader.",
                        displayOrder = 0
                    ),
                    MonthlyMagazineSection(
                        id = "sample-sec-oct-2",
                        heading = "National Quantum Mission & Digital Health Stack",
                        body = "Four Thematic Quantum Hubs and interoperable ABDM health IDs redefine India's scientific and welfare delivery capabilities.",
                        displayOrder = 1
                    )
                ),
                status = "DRAFT",
                publishedDate = "2026-10-28",
                updatedAt = now
            ),
            pdfUrl = "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf",
            pdfTitle = "October 2026 Monthly Compilation PDF [SAMPLE]",
            pdfFileSizeBytes = 2_180_000L,
            pdfStatus = "DRAFT",
            pdfPublishedDate = "2026-10-28",
            factItems = listOf(
                ImportantFactItem(
                    id = "sample-fact-oct-1-$appId",
                    title = "Pinnapuram Integrated Pumped Storage Project",
                    text = "World-scale integrated solar, wind, and pumped storage hydropower complex in Kurnool delivers dispatchable clean energy.",
                    details = "Enables round-the-clock (RTC) renewable electricity supply to industrial and state distribution grids.",
                    category = "AP Current Affairs",
                    isHighlighted = true,
                    source = "AP New & Renewable Energy Development Corp",
                    month = "October",
                    year = "2026",
                    displayOrder = 0,
                    status = "DRAFT"
                ),
                ImportantFactItem(
                    id = "sample-fact-oct-2-$appId",
                    title = "Seshachalam Red Sanders Conservation Drive",
                    text = "Drone surveillance and community forest protection bolster endemic Red Sanders conservation across Seshachalam Hills.",
                    details = "Seshachalam is Andhra Pradesh's first Biosphere Reserve, designated in 2010 under the Man and the Biosphere framework.",
                    category = "Environment",
                    isHighlighted = true,
                    source = "AP Forest Department",
                    month = "October",
                    year = "2026",
                    displayOrder = 1,
                    status = "DRAFT"
                ),
                ImportantFactItem(
                    id = "sample-fact-oct-3-$appId",
                    title = "Four Thematic Hubs under National Quantum Mission",
                    text = "Premier IITs and IISc lead India's four National Quantum Mission T-Hubs spanning computing, communications, sensing, and materials.",
                    details = "Backed by Department of Science & Technology to nurture deep-tech quantum startups and secure cryptography.",
                    category = "Science & Technology",
                    isHighlighted = false,
                    source = "DST Press Release",
                    month = "October",
                    year = "2026",
                    displayOrder = 2,
                    status = "DRAFT"
                )
            ),
            sets = listOf(
                MonthlyMcqSetModel(
                    id = setId,
                    title = "Set 1 • Oct Foundation",
                    month = "October",
                    year = "2026",
                    questions = questions
                )
            ),
            quickStudySummary = "October 2026 revision highlights Polavaram (Godavari), Pinnapuram pumped storage (Kurnool), Seshachalam Biosphere Reserve, GST Council (Article 279A), and the National Quantum Mission.",
            quickStudyNotes = listOf(
                "Polavaram National Project spans the Godavari River and links Godavari water to Krishna basin.",
                "Guntur Sannam Chilli is an iconic GI-tagged export spice of Andhra Pradesh.",
                "Article 279A (101st Amendment) establishes the federal GST Council.",
                "ABDM provides a 14-digit unique ABHA digital health ID."
            ),
            quickStudyStatus = "DRAFT",
            displayOrder = 1,
            updatedAt = now
        )
    }

    private fun buildNovember2026SampleArticles(appId: String): List<CurrentAffair> {
        val baseTime = System.currentTimeMillis()
        return listOf(
            CurrentAffair(
                id = "sample-art-nov-1-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "November",
                year = "2026",
                category = "AP Current Affairs",
                title = "Andhra Pradesh Port-Led Industrial Policy & Ramayapatnam Cargo Milestone",
                summary = "How new deep-water ports and VCIC/HBIC industrial nodes reshape Andhra Pradesh's maritime export competitiveness.",
                content = "## Strategic Maritime Push\nAndhra Pradesh has the second-longest coastline in India (~974 km), making port-led industrialization a core pillar of Vision 2047.\n\n• **Ramayapatnam Port** in SPSR Nellore expands container and bulk cargo capacity.\n• **Kopparthy (Kadapa)** and **Orvakal (Kurnool)** provide plug-and-play industrial ecosystems.\n\n> Exam Note: Connect port infrastructure with industrial corridors (VCIC, CBIC, HBIC) for APPSC Group-2 Economy Paper.",
                keyPoints = listOf(
                    "Andhra Pradesh coastline length is approximately 974 km across coastal districts.",
                    "Ramayapatnam, Machilipatnam, and Mulapeta expand state-led port capacity.",
                    "Kopparthy and Orvakal are flagship NICDC industrial smart city nodes."
                ),
                explanation = "High-yield topic for APPSC Group-2 Mains Paper II (AP Economy & Infrastructure Development).",
                publishedDate = "2026-11-18",
                readTimeMinutes = 4,
                status = "DRAFT",
                tags = listOf("AP Economy", "Ports", "VCIC", "Sample"),
                authorName = "APPSC Editorial Desk",
                isFeatured = true,
                isSampleContent = true,
                updatedAt = baseTime
            ),
            CurrentAffair(
                id = "sample-art-nov-2-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "November",
                year = "2026",
                category = "Economy",
                title = "16th Finance Commission Consultations: Fiscal Federalism & State Devolution",
                summary = "Key devolution criteria, disaster management grants, and Andhra Pradesh's fiscal memoranda before the 16th Finance Commission.",
                content = "## Constitutional Mandate\nConstituted under **Article 280**, the 16th Finance Commission recommends tax sharing between the Union and States for the 2026–2031 period.\n\n• **Vertical Devolution**: Share of net proceeds of Union taxes allocated to states.\n• **Horizontal Distribution**: Weightages for income distance, demographic performance, forest & ecology, and tax effort.\n\n> Focus on how Special Assistance for Capital Investment complements Finance Commission grants.",
                keyPoints = listOf(
                    "Constituted under Article 280 of the Constitution of India.",
                    "Recommendations cover the 5-year award period from April 1, 2026 to March 31, 2031.",
                    "Evaluates vertical devolution, horizontal equity, and local body grants."
                ),
                explanation = "Essential for APPSC Group-2 Indian Economy & Public Finance syllabus.",
                publishedDate = "2026-11-15",
                readTimeMinutes = 5,
                status = "DRAFT",
                tags = listOf("Finance Commission", "Article 280", "Fiscal Policy", "Sample"),
                authorName = "APPSC Editorial Desk",
                isSampleContent = true,
                updatedAt = baseTime - 1000L
            ),
            CurrentAffair(
                id = "sample-art-nov-3-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "November",
                year = "2026",
                category = "Science & Technology",
                title = "IndiaAI Sovereign Compute & ISRO HLVM3 Readiness from Sriharikota",
                summary = "India scales national GPU compute clusters while ISRO advances human-rated orbital launch readiness at SDSC SHAR.",
                content = "## Dual Frontiers in Indian Deep-Tech\nIndia is simultaneously accelerating sovereign Artificial Intelligence infrastructure and human spaceflight capabilities.\n\n• **IndiaAI Mission** builds shared GPU compute capacity and curated open datasets (AIKosh) for researchers and startups.\n• **HLVM3 at Sriharikota** integrates enhanced Crew Escape System reliability for uncrewed Gaganyaan trials.",
                keyPoints = listOf(
                    "IndiaAI supports sovereign GPU compute, indigenous models, and startup financing.",
                    "HLVM3 is ISRO's Human-Rated Launch Vehicle Mark-3 launching from Sriharikota, AP.",
                    "High relevance for Group-2 Science & Technology Paper II."
                ),
                explanation = "Directly aligned with Space Technology and Emerging IT sections of APPSC Group-2.",
                publishedDate = "2026-11-12",
                readTimeMinutes = 4,
                status = "DRAFT",
                tags = listOf("ISRO", "Sriharikota", "IndiaAI", "Sample"),
                authorName = "Science Desk",
                isSampleContent = true,
                updatedAt = baseTime - 2000L
            ),
            CurrentAffair(
                id = "sample-art-nov-4-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "November",
                year = "2026",
                category = "Environment",
                title = "Coringa Mangrove Belt & Pudimadaka Green Hydrogen Transition",
                summary = "Balancing coastal ecological restoration under MISHTI with green ammonia industrial corridors along Andhra Pradesh's coast.",
                content = "## Coastal Resilience Meets Clean Energy\nAndhra Pradesh's coastal zone showcases dual climate leadership through nature-based mangrove buffers and green hydrogen hubs.\n\n• **MISHTI** expands mangrove plantations in Coringa and Krishna estuarine regions.\n• **Pudimadaka Green Hydrogen Hub** accelerates industrial decarbonization and clean fuel exports.",
                keyPoints = listOf(
                    "Coringa Wildlife Sanctuary hosts India's second-largest mangrove ecosystem.",
                    "MISHTI stands for Mangrove Initiative for Shoreline Habitats & Tangible Incomes.",
                    "Pudimadaka near Visakhapatnam anchors coastal green hydrogen production."
                ),
                explanation = "Important for Environment, Biodiversity, and Climate Change questions in Group-2.",
                publishedDate = "2026-11-08",
                readTimeMinutes = 3,
                status = "DRAFT",
                tags = listOf("Mangroves", "MISHTI", "Green Hydrogen", "Sample"),
                authorName = "Environment Desk",
                isSampleContent = true,
                updatedAt = baseTime - 3000L
            ),
            CurrentAffair(
                id = "sample-art-nov-5-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "November",
                year = "2026",
                category = "National",
                title = "NITI Aayog Export Preparedness & National Logistics Efficiency Reforms",
                summary = "How PM Gati Shakti multimodal integration lowers logistics costs and boosts state-level merchandise exports.",
                content = "## Multimodal Logistics Transformation\nUnder **PM Gati Shakti**, national master planning synchronizes railways, highways, ports, and inland logistics parks.\n\n• Coastal states like Andhra Pradesh benefit from direct port-rail connectivity.\n• NITI Aayog's **Export Preparedness Index** tracks policy, ecosystem, and export performance.",
                keyPoints = listOf(
                    "PM Gati Shakti integrates 16 ministries on a unified GIS infrastructure portal.",
                    "Export Preparedness Index is released by NITI Aayog.",
                    "Lower logistics cost enhances MSME and agricultural export competitiveness."
                ),
                explanation = "Frequently tested in National Policies & Economic Geography.",
                publishedDate = "2026-11-03",
                readTimeMinutes = 3,
                status = "DRAFT",
                tags = listOf("NITI Aayog", "PM Gati Shakti", "Exports", "Sample"),
                authorName = "National Policy Desk",
                isSampleContent = true,
                updatedAt = baseTime - 4000L
            )
        )
    }

    private fun buildOctober2026SampleArticles(appId: String): List<CurrentAffair> {
        val baseTime = System.currentTimeMillis() - 50_000L
        return listOf(
            CurrentAffair(
                id = "sample-art-oct-1-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "October",
                year = "2026",
                category = "AP Current Affairs",
                title = "Polavaram National Project & Godavari–Krishna Basin Water Security",
                summary = "Engineering milestones on the Polavaram diaphragm wall and its long-term impact on Andhra Pradesh irrigation and drinking water.",
                content = "## Lifeline of Andhra Pradesh\nDeclared a National Project under the **AP Reorganisation Act, 2014**, Polavaram is designed to irrigate over 7.2 lakh acres and generate 960 MW of hydropower.\n\n• Facilitates inter-basin water transfer from the Godavari to the Krishna river system.\n• Supports industrial and municipal water supply for Visakhapatnam.",
                keyPoints = listOf(
                    "Built across the Godavari River; accorded National Project status under Section 90 of AP Reorganisation Act, 2014.",
                    "Installed hydropower capacity is 960 MW.",
                    "Strengthens drought mitigation across coastal and Rayalaseema links."
                ),
                explanation = "Core AP Current Affairs & AP Reorganisation Act exam topic.",
                publishedDate = "2026-10-27",
                readTimeMinutes = 4,
                status = "DRAFT",
                tags = listOf("Polavaram", "Godavari", "AP Irrigation", "Sample"),
                authorName = "APPSC Editorial Desk",
                isFeatured = true,
                isSampleContent = true,
                updatedAt = baseTime
            ),
            CurrentAffair(
                id = "sample-art-oct-2-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "October",
                year = "2026",
                category = "Environment",
                title = "Pinnapuram Pumped Storage & Seshachalam Biosphere Protection",
                summary = "How Andhra Pradesh combines round-the-clock pumped hydro storage in Kurnool with biodiversity safeguards in the Eastern Ghats.",
                content = "## Clean Grid & Ecological Conservation\nAndhra Pradesh leads India's renewable energy storage roadmap while protecting fragile Eastern Ghats ecosystems.\n\n• **Pinnapuram (Kurnool)** integrates solar, wind, and pumped storage hydropower.\n• **Seshachalam Biosphere Reserve** protects endemic Red Sanders (*Pterocarpus santalinus*).",
                keyPoints = listOf(
                    "Pinnapuram is a flagship integrated renewable energy + pumped storage project in Kurnool.",
                    "Seshachalam Hills became Andhra Pradesh's first Biosphere Reserve in 2010.",
                    "Red Sanders is endemic to the southern Eastern Ghats."
                ),
                explanation = "Vital for AP Geography, Energy, and Environment sections.",
                publishedDate = "2026-10-21",
                readTimeMinutes = 4,
                status = "DRAFT",
                tags = listOf("Pumped Storage", "Seshachalam", "Red Sanders", "Sample"),
                authorName = "Environment Desk",
                isSampleContent = true,
                updatedAt = baseTime - 1000L
            ),
            CurrentAffair(
                id = "sample-art-oct-3-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "October",
                year = "2026",
                category = "Economy",
                title = "UPI Global Expansion & GST Council Federal Revenue Trends",
                summary = "Cross-border fast payment corridors led by NPCI International and resilient indirect tax buoyancy under Article 279A.",
                content = "## Digital Finance & Indirect Tax Architecture\nIndia's Digital Public Infrastructure continues to expand globally while GST collections reinforce state fiscal capacity.\n\n• **UPI International** connects Indian travelers and diaspora across Singapore, UAE, France, Mauritius, and Sri Lanka.\n• **GST Council (Article 279A)** harmonizes rate rationalization and compliance.",
                keyPoints = listOf(
                    "NPCI International Payments Limited (NIPL) drives UPI global acceptance.",
                    "GST Council was inserted by the 101st Constitutional Amendment Act, 2016.",
                    "Digital payments strengthen formalization and financial inclusion."
                ),
                explanation = "High probability for Indian Economy & Banking MCQs.",
                publishedDate = "2026-10-16",
                readTimeMinutes = 3,
                status = "DRAFT",
                tags = listOf("UPI", "GST Council", "NPCI", "Sample"),
                authorName = "Economy Desk",
                isSampleContent = true,
                updatedAt = baseTime - 2000L
            ),
            CurrentAffair(
                id = "sample-art-oct-4-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "October",
                year = "2026",
                category = "Science & Technology",
                title = "National Quantum Mission Hubs: Computing, Cryptography & Sensing",
                summary = "Four Thematic Hubs accelerate India's indigenous quantum processors, satellite-based QKD security, and precision atomic clocks.",
                content = "## India's Quantum Leap\nImplemented by the Department of Science & Technology (DST), the **National Quantum Mission** establishes four national Thematic Hubs:\n\n• Quantum Computing\n• Quantum Communication (QKD)\n• Quantum Sensing & Metrology\n• Quantum Materials & Devices",
                keyPoints = listOf(
                    "Implemented by the Department of Science and Technology (DST).",
                    "Focuses on 50–1000 physical qubit intermediate-scale quantum computers.",
                    "Enhances sovereign encryption and precision navigation."
                ),
                explanation = "Key Science & Technology mission for APPSC Group-2 Prelims & Mains.",
                publishedDate = "2026-10-11",
                readTimeMinutes = 3,
                status = "DRAFT",
                tags = listOf("Quantum Mission", "DST", "Deep Tech", "Sample"),
                authorName = "Science Desk",
                isSampleContent = true,
                updatedAt = baseTime - 3000L
            ),
            CurrentAffair(
                id = "sample-art-oct-5-$appId",
                appId = appId,
                mappedAppIds = listOf(appId),
                month = "October",
                year = "2026",
                category = "National",
                title = "Ayushman Bharat Digital Mission & PM-Surya Ghar Rooftop Adoption",
                summary = "Expanding interoperable ABHA health IDs alongside household rooftop solar subsidies across urban and rural India.",
                content = "## Citizen-Centric Governance Milestones\nTwo flagship national schemes continue rapid scale-up across states:\n\n• **ABDM** creates a 14-digit ABHA health identifier linking diagnostics, prescriptions, and hospital records with citizen consent.\n• **PM-Surya Ghar: Muft Bijli Yojana** incentivizes residential rooftop solar panels with direct benefit transfer subsidies.",
                keyPoints = listOf(
                    "ABHA is a 14-digit unique digital health identifier under ABDM.",
                    "PM-Surya Ghar targets 1 crore households for rooftop solar adoption.",
                    "Both schemes exemplify Digital Public Infrastructure and clean welfare delivery."
                ),
                explanation = "High-yield welfare schemes for APPSC Group-2 General Studies.",
                publishedDate = "2026-10-05",
                readTimeMinutes = 3,
                status = "DRAFT",
                tags = listOf("ABDM", "PM-Surya Ghar", "National Schemes", "Sample"),
                authorName = "National Policy Desk",
                isSampleContent = true,
                updatedAt = baseTime - 4000L
            )
        )
    }
}
