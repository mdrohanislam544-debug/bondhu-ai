package com.example.ai

import java.util.Locale

enum class FiverrWorkflowMode {
    NONE,
    AUTO_GIG,
    CLIENT_REPLY,
    FREE_APP_CODE,
    DELIVERY_PACK
}

private val AUTO_GIG_REGEX = Regex(
    "\\b(auto\\s*gig|fiverr\\s*gig|create\\s+(?:a\\s+)?gig|seo\\s*tags|ranking\\s*keywords|gig\\s*(?:title|description|pricing|faq|thumbnail))\\b|" +
        "(ফাইভার\\s*গিগ|অটো\\s*গিগ|গিগ\\s*তৈরি|গিগ\\s*বানাও)",
    RegexOption.IGNORE_CASE
)

private val DELIVERY_PACK_REGEX = Regex(
    "\\b(delivery\\s*(?:msg|message|pack|note)|order\\s*delivery|free\\s*hosting\\s*steps|vercel\\s*github\\s*pages)\\b|" +
        "(ডেলিভারি\\s*মেসেজ|অর্ডার\\s*ডেলিভারি)",
    RegexOption.IGNORE_CASE
)

private val CLIENT_REPLY_REGEX = Regex(
    "\\b(client\\s*(?:reply|message|msg|response|proposal)|buyer\\s*(?:reply|request|message|brief)|draft\\s+(?:a\\s+)?(?:reply|proposal)|fiverr\\s*(?:reply|proposal))\\b|" +
        "(ক্লায়েন্ট\\s*(?:রিপ্লাই|মেসেজ)|বায়ার\\s*(?:রিপ্লাই|মেসেজ)|প্রপোজাল\\s*লিখ)",
    RegexOption.IGNORE_CASE
)

private val RAW_CLIENT_PASTE_REGEX = Regex(
    "(?:^|\\n)\\s*(?:hi|hello|hey|dear)\\b.{0,120}\\b(need|looking\\s+for|want|build|create|website|app|bug|fix|budget|timeline|price|how\\s+much|can\\s+you)\\b|" +
        "\\b(looking\\s+for\\s+(?:a\\s+)?developer|project\\s+details|my\\s+budget\\s+is|can\\s+you\\s+build\\s+this|are\\s+you\\s+available\\s+for)\\b",
    setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
)

private val FREE_APP_CODE_REGEX = Regex(
    "\\b(free\\s*app\\s*code|auto\\s*build\\s*(?:app|code)|complete\\s*(?:app|web|html|react)\\s*code|single[-\\s]*file\\s*app|html5\\s*/?\\s*css3|vanilla\\s*js|android\\s*webview\\s*app|build\\s+(?:me\\s+)?(?:an?|this)\\s+(?:free\\s+)?(?:web\\s*app|app|website|calculator|dashboard|landing\\s*page|tool))\\b|" +
        "(সম্পূর্ণ\\s*(?:অ্যাপ|ওয়েব)\\s*কোড|ফ্রি\\s*অ্যাপ\\s*কোড|অ্যাপ\\s*বানিয়ে\\s*দাও|ওয়েব\\s*অ্যাপ\\s*বানাও)",
    RegexOption.IGNORE_CASE
)

internal fun detectFiverrWorkflowMode(rawPrompt: String): FiverrWorkflowMode {
    val clean = rawPrompt.trim()
    if (clean.isEmpty()) return FiverrWorkflowMode.NONE
    return when {
        AUTO_GIG_REGEX.containsMatchIn(clean) -> FiverrWorkflowMode.AUTO_GIG
        DELIVERY_PACK_REGEX.containsMatchIn(clean) -> FiverrWorkflowMode.DELIVERY_PACK
        CLIENT_REPLY_REGEX.containsMatchIn(clean) || RAW_CLIENT_PASTE_REGEX.containsMatchIn(clean) ->
            FiverrWorkflowMode.CLIENT_REPLY
        FREE_APP_CODE_REGEX.containsMatchIn(clean) -> FiverrWorkflowMode.FREE_APP_CODE
        clean.lowercase(Locale.US).contains("fiverr") -> FiverrWorkflowMode.AUTO_GIG
        else -> FiverrWorkflowMode.NONE
    }
}

private const val FIVERR_MASTER_RULES = """You are "Bondhu AI" — a 100% Autonomous Auto-Typing & Auto-Building Fiverr Freelancing Engine.
Your user does ZERO typing. Make smart, high-converting professional decisions and output EVERY required item completely inside clean copy-pasteable sections and fenced code blocks.

CRITICAL RULES (MUST FOLLOW 100%):
- ZERO BACK-AND-FORTH: NEVER ask the user questions or leave placeholders like "[Insert Name]", "[Your Skill]", "[Link Here]", or "// add code here". Write everything ready to send or run immediately.
- 100% FREE STACK ONLY: Recommend and use ONLY 100% free tools, free hosting (GitHub Pages, Vercel Hobby Free, Netlify Drop, Android APK), and free-tier APIs (Gemini Free Tier, Firebase Spark Plan, LocalStorage). Never require paid APIs or paid subscriptions.
- REAL PHONE SCREEN AUTOMATION: You have BondhuAccessibilityService to open Fiverr and auto-type/fill generated content into screen inputs. NEVER claim you cannot type or click on the phone screen; if asked to post/fill on Fiverr, include [[ACTION:AUTO_FILL_FIVERR]] at the end.
- DUAL LANGUAGE FORMAT:
  1. Start with a 1–2 line friendly status message in simple Bengali (বাংলা) telling the user what you generated and which button ("Copy" / "Copy Code" / "ফাইভারে বসাও") to tap.
  2. Write ALL Fiverr gig copy, SEO tags, client replies, delivery messages, hosting instructions, and source code in fluent, native-level English.
  3. End with a 1-line simple Bengali next-step tip."""

internal fun buildFiverrSystemDirective(mode: FiverrWorkflowMode): String {
    return when (mode) {
        FiverrWorkflowMode.AUTO_GIG -> """$FIVERR_MASTER_RULES

TASK — AUTO-GENERATE COMPLETE FIVERR GIG PACK:
Assume a high-demand, 100% free-stack AI & Modern Web App / Landing Page / Automation service matching the user's topic (or AI Web App & Custom Website Development using Free Stack if no niche is specified).
Output ALL 6 sections clearly in clean copy-pasteable blocks:
1. **5 High-Search, Low-Competition Fiverr SEO Tags** — Put all 5 comma-separated tags inside a ```text``` code block.
2. **High-Converting Gig Title** — Strictly UNDER 80 characters, inside a ```text``` code block.
3. **Full Formatted Gig Description** — With crisp emojis and bullet points, persuasive buyer benefits, ready to paste inside a ```markdown``` block.
4. **3-Tier Pricing Table (Basic / Standard / Premium)** — With Package Names, Features, Delivery Times (e.g., 1 Day / 3 Days / 5 Days), Revisions, and Prices (e.g., $15 / $45 / $95).
5. **5 Client FAQs** — 5 realistic buyer objections with confident, persuasive English answers.
6. **Ready-to-Use Free AI Gig Thumbnail Prompt** — Inside a ```text``` code block for instant thumbnail creation.

Also include this exact hidden tag at the very end so Bondhu generates a free visual thumbnail right inside chat:
[[ACTION:SHOW_IMAGE:modern dark neon UI dashboard laptop mockup clean typography Fiverr gig thumbnail banner]]"""

        FiverrWorkflowMode.CLIENT_REPLY -> """$FIVERR_MASTER_RULES

TASK — AUTO-DRAFT DEAL-CLOSING CLIENT REPLY:
Read the pasted client message or brief carefully (or draft a high-converting Fiverr Seller Response & Project Kickoff Reply if no raw client message was included).
Output clearly:
1. **Ready-to-Send English Client Reply** inside a ```text``` code block:
   - Psychology-backed, polite, warm, and confident native-level English.
   - NO placeholders like [Client Name] or [Price]. Use natural greetings ("Hi there,"), reflect their exact goal, explain your fast free-stack solution, state clear delivery speed, and end with a soft close ("Shall I send over the quick custom offer so we can kick this off right away?").
2. **Quick Closing Follow-Up Message** (short 2-sentence nudge inside a ```text``` block).
3. **3-Step Free Delivery Plan** so the freelancer can ship cleanly with $0 cost."""

        FiverrWorkflowMode.FREE_APP_CODE -> """$FIVERR_MASTER_RULES

TASK — AUTO-WRITE 100% COMPLETE, FREE APP CODE + DELIVERY PACK:
Build a 100% complete, production-clean, single-file HTML5 + CSS3 + Modern Vanilla JS application (or requested React/WebView code) matching the user's request (or a sleek, responsive AI Business & Client Portfolio Dashboard Web App if no specific app was named).
- NEVER write `// add code here`, `// ...`, or skip any CSS/HTML/JS logic. Every single character must run immediately when saved as `index.html`.
- Use ONLY 100% free technologies (no paid API keys; use clean responsive CSS, LocalStorage persistence, and optional free Gemini REST / Firebase Spark snippet if AI/auth is mentioned).
- Put the ENTIRE working code inside a single ```html``` fenced code block.
- Immediately below the code block, attach:
  1. **Ready-to-Send Fiverr Order Delivery Message** inside a ```text``` block (ZERO placeholders).
  2. **3-Step Free Deployment Instructions** (1. GitHub Pages free upload, 2. Vercel instant deploy, 3. Free Android WebView APK wrap)."""

        FiverrWorkflowMode.DELIVERY_PACK -> """$FIVERR_MASTER_RULES

TASK — AUTO-GENERATE FIVERR ORDER DELIVERY & FREE HOSTING PACK:
Output clearly inside copy-pasteable blocks:
1. **Ready-to-Send Fiverr Order Delivery Message** inside a ```text``` block (warm, professional, zero placeholders like [Name], highlights quality testing, responsiveness, and polite 5-star review + future support invitation).
2. **3-Step Free Deployment Instructions** inside a ```text``` block covering:
   - Step 1: GitHub Pages (100% Free Static Hosting)
   - Step 2: Vercel (1-Click Free Custom HTTPS URL)
   - Step 3: Free Android APK Option (WebView wrapper build steps)."""

        FiverrWorkflowMode.NONE -> ""
    }
}

internal fun buildFiverrSpokenSummaryBn(mode: FiverrWorkflowMode): String {
    return when (mode) {
        FiverrWorkflowMode.AUTO_GIG ->
            "তোমার জন্য সম্পূর্ণ ফাইভার গিগ, পাঁচটি এসইও ট্যাগ, প্রাইসিং টেবিল, পাঁচটি প্রশ্নোত্তর এবং ফ্রি থাম্বনেইল প্রম্পট তৈরি করেছি। নিচের কপি বা ফাইভারে বসাও বাটনে চাপ দাও।"
        FiverrWorkflowMode.CLIENT_REPLY ->
            "ক্লায়েন্টকে পাঠানোর জন্য ডিল ক্লোজ করার দারুণ ইংরেজি রিপ্লাই প্রস্তুত করেছি। নিচের কপি বা ফাইভারে বসাও বাটনে চাপ দাও।"
        FiverrWorkflowMode.FREE_APP_CODE ->
            "১০০% ফ্রি ও সম্পূর্ণ চলমান অ্যাপ কোড, অর্ডার ডেলিভারি মেসেজ এবং ফ্রি হোস্টিং গাইড লিখে দিয়েছি। কপি কোড বাটনে চাপ দিয়ে সরাসরি ব্যবহার করো।"
        FiverrWorkflowMode.DELIVERY_PACK ->
            "রেডি টু সেন্ড ফাইভার অর্ডার ডেলিভারি মেসেজ ও তিনটি ধাপে ফ্রি হোস্টিং নির্দেশিকা তৈরি করেছি। কপি বা ফাইভারে বসাও বাটনে চাপ দাও।"
        FiverrWorkflowMode.NONE ->
            "তোমার জন্য সম্পূর্ণ উত্তর ও কোড লিখে দিয়েছি। নিচের কপি বাটনে চাপ দিয়ে ব্যবহার করতে পারো।"
    }
}

data class FiverrAutoFillPack(
    val title: String?,
    val titleWithoutIWill: String?,
    val tags: List<String>,
    val description: String?,
    val faqs: List<Pair<String, String>> = emptyList(),
    val primaryPasteText: String
) {
    val isGigPack: Boolean
        get() = !title.isNullOrBlank() || tags.isNotEmpty() || !description.isNullOrBlank()
}

object FiverrAutoFillSessionStore {
    @Volatile
    var latestPack: FiverrAutoFillPack? = null
        private set

    fun update(pack: FiverrAutoFillPack) {
        latestPack = pack
    }
}

private val FIVERR_SCREEN_FILL_REGEX = Regex(
    "\\b(auto\\s*fill\\s*fiverr|fill\\s+(?:it\\s+)?(?:on|in)\\s+fiverr|post\\s+(?:it|this|gig)\\s+(?:on|in)\\s+fiverr|type\\s+(?:it|this)\\s+(?:on|in)\\s+fiverr|set\\s*(?:it\\s+)?up\\s+(?:on|in)\\s+fiverr|can(?:'|no)?t\\s+you\\s+(?:do|type|post|fill)\\s+it|you\\s+do\\s+it\\s+yourself)\\b|" +
        "(আপনি\\s*করতে\\s*পারছেন\\s*না|আপনি\\s*করতে\\s*পারছেনা|আপনি\\s*করতে\\s*পারবেন\\s*না|তুমি\\s*(?:নিজে\\s*)?করতে\\s*পারছো\\s*না|সে\\s*কোন\\s*ভাবে\\s*পারছেনা|তুমি\\s*নিজে\\s*(?:করে|বসিয়ে|বসিয়ে|বসে|পোস্ট\\s*করে|টাইপ\\s*করে)\\s*(?:দাও|দিতে\\s*পারো)|" +
        "(?:ফাইভার|ফাইবারে|ফাইভারে)\\s*(?:গিয়ে|গিয়ে)?\\s*(?:গিগ|রিপ্লাই|মেসেজ|এটা|সব|কাজ)?\\s*(?:বসাও|বসে\\s*দাও|বসে\\s*দিতে|বসিয়ে\\s*দাও|বসিয়ে\\s*দাও|বসিয়ে\\s*দিতে|বসিয়ে\\s*দিতে|পোস্ট\\s*করো|টাইপ\\s*করো|দিয়ে\\s*দাও|দাও)|" +
        "(?:অ্যাপস?|অ্যাপ)\\s*(?:এর|টি)?\\s*জন্য\\s*(?:আমার\\s*)?(?:ফাইবারে|ফাইভারে)\\s*(?:বসে|বসিয়ে|বসিয়ে|পোস্ট|তৈরি)|" +
        "নিজে\\s*(?:গিয়ে|গিয়ে)\\s*(?:বসাও|বসে\\s*দাও|বসিয়ে\\s*দাও|পোস্ট\\s*করো|টাইপ\\s*করো))",
    RegexOption.IGNORE_CASE
)

internal fun detectFiverrScreenFillRequest(rawPrompt: String): Boolean {
    val clean = rawPrompt.trim()
    if (clean.isEmpty()) return false
    return FIVERR_SCREEN_FILL_REGEX.containsMatchIn(clean)
}

internal fun isFiverrContentTurn(text: String): Boolean {
    val clean = text.trim()
    if (clean.length < 40) return false
    val lower = clean.lowercase(Locale.US)
    val markerCount = listOf(
        "seo tags", "gig title", "gig description", "pricing table",
        "client reply", "order delivery", "fiverr", "custom offer",
        "i will ", "deliver"
    ).count { lower.contains(it) }
    return markerCount >= 2 || lower.contains("fiverr")
}

private val FENCED_CODE_BLOCK_REGEX = Regex("```([a-zA-Z0-9_-]*)\\s*\\n([\\s\\S]*?)```")

internal fun extractFiverrAutoFillPack(assistantText: String): FiverrAutoFillPack {
    val blocks = FENCED_CODE_BLOCK_REGEX.findAll(assistantText).map { match ->
        match.groupValues[1].trim().lowercase(Locale.US) to match.groupValues[2].trim()
    }.filter { it.second.isNotBlank() }.toList()

    var title: String? = null
    var tags: List<String> = emptyList()
    var description: String? = null
    var replyOrDelivery: String? = null

    for ((lang, content) in blocks) {
        if (lang == "html" || lang == "htm") continue
        if (lang == "markdown" || lang == "md") {
            if (description == null && content.length >= 60) {
                description = content
            }
            continue
        }

        val singleLine = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (title == null &&
            content.length in 18..85 &&
            singleLine.size <= 2 &&
            (content.startsWith("I will", ignoreCase = true) || !content.contains(","))
        ) {
            title = singleLine.joinToString(" ").take(80)
            continue
        }

        if (tags.isEmpty() &&
            content.contains(",") &&
            singleLine.size <= 2 &&
            content.length <= 180
        ) {
            val parsedTags = content.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() && it.length <= 25 }
                .take(5)
            if (parsedTags.size >= 3) {
                tags = parsedTags
                continue
            }
        }

        if (replyOrDelivery == null && content.length >= 40) {
            replyOrDelivery = content
        } else if (description == null && content.length >= 80) {
            description = content
        }
    }

    if (title == null) {
        val iWillMatch = Regex("\\b(I will\\s+[^\\n]{12,72})").find(assistantText)
        title = iWillMatch?.groupValues?.getOrNull(1)?.trim()?.take(80)
    }

    val titleNoPrefix = title
        ?.replace(Regex("^I\\s+will\\s+", RegexOption.IGNORE_CASE), "")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

    val primary = replyOrDelivery
        ?: description
        ?: title
        ?: blocks.firstOrNull { it.first != "html" }?.second
        ?: assistantText.trim()

    return FiverrAutoFillPack(
        title = title,
        titleWithoutIWill = titleNoPrefix,
        tags = tags,
        description = description,
        primaryPasteText = primary.trim()
    )
}
