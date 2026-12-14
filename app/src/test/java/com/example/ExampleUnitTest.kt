package com.example

import com.example.ai.ChatTurn
import com.example.ai.FiverrWorkflowMode
import com.example.ai.GEMINI_TEXT_MODEL_CANDIDATES
import com.example.ai.GEMMA_TEXT_MODEL_CANDIDATES
import com.example.ai.OfflineBrainEngine
import com.example.ai.OfflineMathParser
import com.example.ai.buildAiHordeGeneratePayloadJson
import com.example.ai.buildAiHordeTextPayloadJson
import com.example.ai.buildCompactPersonaPromptForGemma
import com.example.ai.buildFiverrSpokenSummaryBn
import com.example.ai.buildFiverrSystemDirective
import com.example.ai.buildMultimodalPromptForGemini
import com.example.ai.cleanAiHordeGeneratedText
import com.example.ai.detectFiverrScreenFillRequest
import com.example.ai.detectFiverrWorkflowMode
import com.example.ai.extractFiverrAutoFillPack
import com.example.ai.isChatAuthFailure
import com.example.ai.isFiverrContentTurn
import com.example.ai.isGemmaModel
import com.example.ai.isImageEditOrCombineRequest
import com.example.ai.isImageGenerationRequest
import com.example.ai.isRateLimitOrQuotaError
import com.example.ai.normalizeAlternatingHistory
import com.example.ai.parseDiscoveredChatModels
import com.example.ai.shouldRetryChatWithNextModel
import com.example.ai.shouldShiftSubjectForCompanion
import com.example.ai.shouldStopGeminiImageLoop
import com.example.data.AssistantTone
import com.example.vision.VisualInputSource
import com.example.control.AntiLoopGuard
import com.example.control.AutoReplyDecision
import com.example.control.ContactLookupHelper
import com.example.control.FriendNameMatcher
import com.example.control.MessagingAppTarget
import com.example.control.MfsPaymentHelper
import com.example.control.MfsProvider
import com.example.control.extractAlarmHourMinute
import com.example.control.extractAppOpenTarget
import com.example.control.extractChatMessageCommand
import com.example.control.extractDirectTypeCommand
import com.example.control.extractMapDestination
import com.example.control.extractMusicPlayRequest
import com.example.control.extractTalkToContactsCommand
import com.example.control.extractTimerSeconds
import com.example.control.extractYouTubeSearchQuery
import com.example.control.isReturnToBondhuCommand
import com.example.control.isWithinQuietHours
import com.example.control.matchesNaturalAppCommand
import com.example.control.resolveAutoReplyDecision
import com.example.data.AutoReplyCustomRule
import com.example.data.AutoReplyMode
import com.example.data.local.OfflineKnowledgeEntity
import com.example.ui.isCreatorQuestion
import com.example.ui.normalizeAiActions
import com.example.ui.parseAiActionTags
import com.example.ui.stripStreamingActionMarkers
import com.example.voice.CARTESIA_FEMALE_VOICE_ID
import com.example.voice.CARTESIA_LANGUAGE_BN
import com.example.voice.CARTESIA_MALE_VOICE_ID
import com.example.voice.CARTESIA_MODEL_ATTEMPTS
import com.example.voice.CARTESIA_MODEL_ID
import com.example.voice.EDGE_BN_FEMALE_VOICE
import com.example.voice.EDGE_BN_MALE_VOICE
import com.example.voice.GEMINI_FEMALE_VOICE
import com.example.voice.GEMINI_MALE_VOICE
import com.example.voice.PLACEHOLDER_CARTESIA_KEY
import com.example.voice.TtsLanguage
import com.example.voice.buildCartesiaTtsPayloadJson
import com.example.voice.buildEdgeTtsSsml
import com.example.voice.buildGeminiTtsPayloadJson
import com.example.voice.buildTtsSegments
import com.example.voice.coalesceSegmentsForSmoothPlayback
import com.example.voice.formatEdgeProsodyRate
import com.example.voice.generateEdgeMuidCookieValue
import com.example.voice.generateEdgeSecMsGec
import com.example.voice.parseHttpDateToEpochSeconds
import com.example.voice.resolveEffectiveCartesiaApiKey
import com.example.voice.sanitizeForTts
import com.example.voice.selectCartesiaVoiceId
import com.example.voice.selectEdgeBengaliVoice
import com.example.voice.shouldRetryCartesiaWithNextModel
import com.example.voice.splitIntoTtsChunks
import com.example.voice.splitTextForShortTtsUrl
import com.example.voice.wrapPcm16MonoToWav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun sanitizeForTts_stripsEmojisCodeBlocksUrlsAndMarkdownSymbols() {
        val raw = "### হ্যালো বন্ধু! 😊🎉 **কেমন আছো?**\n- প্রথম ধাপ\n~ভুল~ ```kotlin\nfun test() {}\n``` `inlineCode` [লিঙ্ক](https://example.com) https://google.com 🚀"
        val cleaned = sanitizeForTts(raw)
        assertFalse(cleaned.contains("*"))
        assertFalse(cleaned.contains("#"))
        assertFalse(cleaned.contains("~"))
        assertFalse(cleaned.contains("- "))
        assertFalse(cleaned.contains("😊"))
        assertFalse(cleaned.contains("🚀"))
        assertFalse(cleaned.contains("fun test"))
        assertFalse(cleaned.contains("https://"))
        assertTrue(cleaned.contains("হ্যালো বন্ধু!"))
        assertTrue(cleaned.contains("কেমন আছো?"))
        assertTrue(cleaned.contains("প্রথম ধাপ"))
        assertTrue(cleaned.contains("লিঙ্ক"))
        assertTrue(cleaned.contains("inlineCode"))
    }

    @Test
    fun sanitizeForTts_handlesPlainEnglish() {
        val raw = "Sure! Here is your plan: *step one*, #growth."
        assertEquals("Sure! Here is your plan: step one , growth.", sanitizeForTts(raw))
    }

    @Test
    fun splitIntoTtsChunks_splitsLongTextAlongSentenceBoundaries() {
        val longText = List(8) { "এটি একটি সুন্দর বাংলা বাক্য এবং এটি স্পষ্টভাবে শোনা যাওয়া উচিত।" }.joinToString(" ")
        val chunks = splitIntoTtsChunks(longText)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 280 })
    }

    @Test
    fun buildTtsSegments_splitsMixedBengaliAndEnglishAndAddsSentencePauses() {
        val raw = "আজ আমরা Bondhu AI নিয়ে কাজ করবো। How are you feeling today?"
        val segments = buildTtsSegments(raw)

        assertTrue(segments.any { it.language == TtsLanguage.BENGALI && it.text.contains("আজ আমরা") })
        assertTrue(segments.any { it.language == TtsLanguage.ENGLISH && it.text.contains("Bondhu AI") })
        assertTrue(segments.any { it.language == TtsLanguage.BENGALI && it.text.contains("নিয়ে কাজ করবো") && it.pauseAfterMs in 100L..120L })
        assertEquals(TtsLanguage.ENGLISH, segments.last().language)
        assertEquals(0L, segments.last().pauseAfterMs)
    }

    @Test
    fun coalesceSegmentsForSmoothPlayback_mergesInlineTokensAndHandlesMissingBengaliPack() {
        val mixed = buildTtsSegments("আজ আমরা Bondhu AI নিয়ে কাজ করবো। Ami bhalo achi.")
        val smoothWithBn = coalesceSegmentsForSmoothPlayback(
            segments = mixed,
            bengaliVoiceSupported = true,
            englishVoiceSupported = true
        )
        assertEquals(2, smoothWithBn.size)
        assertEquals(TtsLanguage.BENGALI, smoothWithBn[0].language)
        assertTrue(smoothWithBn[0].text.contains("Bondhu AI"))
        assertEquals(TtsLanguage.ENGLISH, smoothWithBn[1].language)
        assertEquals("Ami bhalo achi.", smoothWithBn[1].text)

        val fallbackNoBn = coalesceSegmentsForSmoothPlayback(
            segments = mixed,
            bengaliVoiceSupported = false,
            englishVoiceSupported = true
        )
        assertTrue(fallbackNoBn.all { it.language == TtsLanguage.ENGLISH })
    }

    @Test
    fun isImageGenerationRequest_detectsImagePromptsButSkipsWebsiteCodingPrompts() {
        assertTrue(isImageGenerationRequest("একটি সুন্দর সূর্যাস্তের ছবি তৈরি করো"))
        assertTrue(isImageGenerationRequest("একটি ছেলে ও মেয়ের সুন্দর ছবি তৈরি করেন"))
        assertTrue(isImageGenerationRequest("রয়েল বেঙ্গল টাইগারের ছবি দেখান"))
        assertTrue(isImageGenerationRequest("Generate an image of a futuristic coffee shop"))
        assertTrue(isImageGenerationRequest("Draw a peaceful sunset over Dhaka river"))
        assertTrue(isImageGenerationRequest("ekta shundor bagher chobi banao"))
        assertFalse(isImageGenerationRequest("ওয়েবসাইটের কোডে ছবি ব্যবহারের নিয়ম ও HTML কোড দাও"))
        assertFalse(isImageGenerationRequest("Write HTML code to display an image on a website"))

        assertTrue(isImageEditOrCombineRequest("এই ছবির সাথে আরেকজন যুক্ত করো", attachedCount = 1))
        assertTrue(isImageEditOrCombineRequest("দুটি ছবি একসাথে মিশিয়ে বানাও", attachedCount = 2))
        assertTrue(isImageEditOrCombineRequest("Add sunglasses and change background", attachedCount = 1))
        assertFalse(isImageEditOrCombineRequest("এই ছবিতে কী লেখা আছে?", attachedCount = 1))
        assertFalse(isImageEditOrCombineRequest("এই ছবির মানুষ যুক্ত করো", attachedCount = 0))
    }

    @Test
    fun matchesNaturalAppCommand_matchesNaturalBengaliAndEnglishAndSkipsCoding() {
        val instagramAliases = listOf("instagram", "insta", "ইনস্টাগ্রাম", "ইন্সটাগ্রাম")
        assertTrue(matchesNaturalAppCommand("open instagram", instagramAliases))
        assertTrue(matchesNaturalAppCommand("ভাইয়া ইনস্টাগ্রাম ওপেন করে দাও", instagramAliases))
        assertTrue(matchesNaturalAppCommand("instagram", instagramAliases))
        assertFalse(matchesNaturalAppCommand("write html code for instagram clone", instagramAliases))
        assertFalse(matchesNaturalAppCommand("ইনস্টাগ্রাম পোস্টের ক্যাপশন লিখে দাও", instagramAliases))
    }

    @Test
    fun isCreatorQuestion_matchesBengaliAndEnglishCreatorQueries() {
        assertTrue(isCreatorQuestion("তোমাকে কে তৈরি করেছে?"))
        assertTrue(isCreatorQuestion("কে বানিয়েছে তোমাকে"))
        assertTrue(isCreatorQuestion("Who created you?"))
        assertTrue(isCreatorQuestion("who made bondhu ai"))
        assertFalse(isCreatorQuestion("ওয়েবসাইট তৈরি করার কোড দাও"))
    }

    @Test
    fun phoneLocationAndTimeExtractors_parseBengaliAndEnglishCommands() {
        assertEquals("মিরপুর ১০", extractMapDestination("আমার গুগল লোকেশন মিরপুর ১০ সেট করে দাও"))
        assertEquals("Dhaka Airport", extractMapDestination("Set google location to Dhaka Airport"))
        assertNull(extractMapDestination("গুগল লোকেশন অন করো"))

        assertEquals(7 to 30, extractAlarmHourMinute("সকাল ৭:৩০ এর অ্যালার্ম সেট করো"))
        assertEquals(19 to 0, extractAlarmHourMinute("Set alarm for 7 pm"))
        assertEquals(300, extractTimerSeconds("৫ মিনিটের টাইমার দাও"))
    }

    @Test
    fun parseAiActionTags_extractsActionsAndCleansStreamingMarkers() {
        val raw = "আপনার ফোনের লোকেশন বন্ধ দেখাচ্ছে। আমি এটি চালু করে দিচ্ছি।\n[[ACTION:ENABLE_LOCATION]] [[ACTION:SET_MAP_LOCATION:Gulshan 1]]"
        val parsed = parseAiActionTags(raw)
        assertEquals("আপনার ফোনের লোকেশন বন্ধ দেখাচ্ছে। আমি এটি চালু করে দিচ্ছি।", parsed.cleanText)
        assertEquals(
            listOf("ENABLE_LOCATION" to null, "SET_MAP_LOCATION" to "Gulshan 1"),
            parsed.actions
        )
        assertEquals(
            "আমি ঠিক করছি।",
            stripStreamingActionMarkers("আমি ঠিক করছি। [[ACTION:ENABLE_LOC")
        )
    }

    @Test
    fun extractChatAndDirectTypeCommands_parseMessagingWorkflows() {
        val bnWa = extractChatMessageCommand("হোয়াটসঅ্যাপে করিমকে মেসেজ পাঠাও কেমন আছো")
        assertEquals(MessagingAppTarget.WHATSAPP, bnWa?.app)
        assertEquals("করিম", bnWa?.friendName)
        assertEquals("কেমন আছো", bnWa?.messageText)

        val bnMsgr = extractChatMessageCommand("মেসেঞ্জারে রাহুলকে লিখে পাঠাও আমি আসছি")
        assertEquals(MessagingAppTarget.MESSENGER, bnMsgr?.app)
        assertEquals("রাহুল", bnMsgr?.friendName)
        assertEquals("আমি আসছি", bnMsgr?.messageText)

        val enTg = extractChatMessageCommand("Send a message to Sakib on Telegram saying see you tomorrow")
        assertEquals(MessagingAppTarget.TELEGRAM, enTg?.app)
        assertEquals("Sakib", enTg?.friendName)
        assertEquals("see you tomorrow", enTg?.messageText)

        val directSend = extractDirectTypeCommand("চ্যাট বক্সে টাইপ করে পাঠাও ধন্যবাদ বন্ধু")
        assertEquals("ধন্যবাদ বন্ধু", directSend?.text)
        assertEquals(true, directSend?.sendAfter)

        val directTypeOnly = extractDirectTypeCommand("টাইপ করো হ্যালো")
        assertEquals("হ্যালো", directTypeOnly?.text)
        assertEquals(false, directTypeOnly?.sendAfter)
    }

    @Test
    fun isReturnToBondhuCommand_matchesBengaliAndEnglishReturnPhrases() {
        assertTrue(isReturnToBondhuCommand("আবার ফেরত আসো"))
        assertTrue(isReturnToBondhuCommand("ফিরে আসো"))
        assertTrue(isReturnToBondhuCommand("app interface"))
        assertTrue(isReturnToBondhuCommand("come back to bondhu"))
        assertTrue(isReturnToBondhuCommand("return to bondhu ai"))
        assertFalse(isReturnToBondhuCommand("open whatsapp"))
        assertFalse(isReturnToBondhuCommand("হোয়াটসঅ্যাপ ওপেন করো"))
    }

    @Test
    fun friendNameMatcher_matchesBengaliSpokenNamesAgainstEnglishContacts() {
        assertTrue(FriendNameMatcher.matches("Karim", "করিম"))
        assertTrue(FriendNameMatcher.matches("MD Karim Vai", "করিম"))
        assertTrue(FriendNameMatcher.matches("Rahul", "রাহুল"))
        assertTrue(FriendNameMatcher.matches("Shakib Khan", "সাকিব"))
        assertTrue(FriendNameMatcher.matches("Tanvir", "তানভীর"))
        assertTrue(FriendNameMatcher.matches("Fahim", "ফাহিম"))
        assertFalse(FriendNameMatcher.matches("Rohan", "করিম"))
    }

    @Test
    fun contactLookupHelper_normalizesBangladeshAndInternationalNumbers() {
        assertEquals("8801712345678", ContactLookupHelper.normalizeWhatsAppDigits("01712-345678"))
        assertEquals("8801812345678", ContactLookupHelper.normalizeWhatsAppDigits("+880 1812-345678"))
        assertEquals("14155552671", ContactLookupHelper.normalizeWhatsAppDigits("+1 (415) 555-2671"))

        val ttCmd = extractChatMessageCommand("টিকটকে আবিরকে মেসেজ পাঠাও কেমন আছো")
        assertEquals(MessagingAppTarget.TIKTOK, ttCmd?.app)
        assertEquals("আবির", ttCmd?.friendName)
        assertEquals("কেমন আছো", ttCmd?.messageText)
    }

    @Test
    fun antiLoopGuard_enforces10sCooldownAndBlocksEchoReplies() {
        val guard = AntiLoopGuard(cooldownMs = 10_000L)
        val senderKey = "com.whatsapp|karim"
        assertTrue(guard.shouldAllowReply(senderKey, "Kemon acho?", nowMs = 1_000L))
        guard.markReplied(senderKey, "Valo achi", nowMs = 1_000L)

        // Blocked within 10 seconds
        assertFalse(guard.shouldAllowReply(senderKey, "Ki koro?", nowMs = 5_500L))
        assertFalse(guard.shouldAllowReply(senderKey, "Ki koro?", nowMs = 10_999L))

        // Allowed at or after 10 seconds for a new message
        assertTrue(guard.shouldAllowReply(senderKey, "Ki koro?", nowMs = 11_000L))

        // Still blocked if incoming text echoes our own last sent reply
        assertFalse(guard.shouldAllowReply(senderKey, "Valo achi", nowMs = 25_000L))
    }

    @Test
    fun resolveAutoReplyDecision_handlesAllMessagesAndSpecificContactRules() {
        val rules = listOf(
            AutoReplyCustomRule(id = "1", contactName = "করিম", customReply = "আমি ৫ মিনিটে আসছি ভাই।"),
            AutoReplyCustomRule(id = "2", contactName = "Rahul", customReply = "In a meeting, call you later.")
        )

        val karimMatch = resolveAutoReplyDecision("Karim Vai", AutoReplyMode.SPECIFIC_CONTACTS, rules)
        assertEquals(AutoReplyDecision.CustomRule("আমি ৫ মিনিটে আসছি ভাই।"), karimMatch)

        val unknownInSpecific = resolveAutoReplyDecision("Unknown User", AutoReplyMode.SPECIFIC_CONTACTS, rules)
        assertEquals(AutoReplyDecision.SkipNoMatchingRule, unknownInSpecific)

        val unknownInAll = resolveAutoReplyDecision("Unknown User", AutoReplyMode.ALL_MESSAGES, rules)
        assertEquals(AutoReplyDecision.GenerateAiOrDefault, unknownInAll)

        val rahulInAll = resolveAutoReplyDecision("Rahul", AutoReplyMode.ALL_MESSAGES, rules)
        assertEquals(AutoReplyDecision.CustomRule("In a meeting, call you later."), rahulInAll)
    }

    @Test
    fun quietHoursAndPriorityContacts_behaveAccurately() {
        // Overnight window 23:00 (1380) -> 07:00 (420)
        assertTrue(isWithinQuietHours(23 * 60, 7 * 60, nowMinutes = 23 * 60 + 30))
        assertTrue(isWithinQuietHours(23 * 60, 7 * 60, nowMinutes = 2 * 60 + 15))
        assertFalse(isWithinQuietHours(23 * 60, 7 * 60, nowMinutes = 14 * 60))

        // Same-day window 13:00 (780) -> 15:00 (900)
        assertTrue(isWithinQuietHours(13 * 60, 15 * 60, nowMinutes = 14 * 60))
        assertFalse(isWithinQuietHours(13 * 60, 15 * 60, nowMinutes = 15 * 60))

        val rules = listOf(
            AutoReplyCustomRule(id = "vip", contactName = "Ma", customReply = "আসছি মা।", isPriority = true),
            AutoReplyCustomRule(id = "reg", contactName = "Karim", customReply = "ব্যস্ত আছি।", isPriority = false)
        )

        // Regular contact paused during Quiet Hours
        assertEquals(
            AutoReplyDecision.SkipQuietHours,
            resolveAutoReplyDecision("Karim", AutoReplyMode.ALL_MESSAGES, rules, isQuietHoursActive = true)
        )
        // Unknown sender paused during Quiet Hours
        assertEquals(
            AutoReplyDecision.SkipQuietHours,
            resolveAutoReplyDecision("Stranger", AutoReplyMode.ALL_MESSAGES, rules, isQuietHoursActive = true)
        )
        // Priority contact bypasses Quiet Hours
        assertEquals(
            AutoReplyDecision.CustomRule("আসছি মা।", isPriority = true),
            resolveAutoReplyDecision("Ma", AutoReplyMode.ALL_MESSAGES, rules, isQuietHoursActive = true)
        )
    }

    @Test
    fun offlineMathParser_evaluatesBengaliAndAsciiExpressions() {
        assertEquals(150.0, OfflineMathParser.tryEvaluateExpression("২৫ * ৪ + ৫০ কত") ?: 0.0, 0.001)
        assertEquals(250.0, OfflineMathParser.tryEvaluateExpression("calculate 1250 / 5") ?: 0.0, 0.001)
        assertEquals("150", OfflineMathParser.formatNumber(150.0))
        assertEquals("12.5", OfflineMathParser.formatNumber(12.5))
    }

    @Test
    fun mfsPaymentHelper_parsesBengaliAndEnglishMfsCommands() {
        val bkash = MfsPaymentHelper.parseCommand("বিকাশে করিমকে ৫০০ টাকা পাঠাও")
        assertEquals(MfsProvider.BKASH, bkash?.provider)
        assertEquals("করিম", bkash?.recipientQuery)
        assertEquals(500.0, bkash?.amount ?: 0.0, 0.001)

        val nagadPhone = MfsPaymentHelper.parseCommand("নগদে 01712345678 নম্বরে 1200 টাকা সেন্ড মানি করো")
        assertEquals(MfsProvider.NAGAD, nagadPhone?.provider)
        assertEquals("01712345678", nagadPhone?.phoneNumber)
        assertEquals(1200.0, nagadPhone?.amount ?: 0.0, 0.001)

        val rocketUssd = MfsPaymentHelper.parseCommand("রকেট ইউএসএসডি ডায়াল করো")
        assertEquals(MfsProvider.ROCKET, rocketUssd?.provider)
        assertTrue(rocketUssd?.isUssdOnly == true)

        val enPay = MfsPaymentHelper.parseCommand("bKash send 750 to Rahim")
        assertEquals(MfsProvider.BKASH, enPay?.provider)
        assertEquals("Rahim", enPay?.recipientQuery)
        assertEquals(750.0, enPay?.amount ?: 0.0, 0.001)
    }

    @Test
    fun offlineKnowledgeMatcher_findsSeededAndTaughtAnswers() {
        val items = listOf(
            OfflineKnowledgeEntity(
                id = "1",
                keywords = "emergency helpline 999 জরুরি",
                question = "জরুরি নম্বর",
                answerBn = "জাতীয় জরুরি সেবা ৯৯৯",
                answerEn = "National Emergency 999",
                isUserTaught = false
            ),
            OfflineKnowledgeEntity(
                id = "2",
                keywords = "দোকান ঠিকানা মিরপুর",
                question = "আমার দোকানের ঠিকানা",
                answerBn = "মিরপুর ১০, ঢাকা",
                answerEn = "Mirpur 10, Dhaka",
                isUserTaught = true
            )
        )
        val emergencyMatch = OfflineBrainEngine.findBestKnowledgeMatch("জরুরি 999", items)
        assertEquals("1", emergencyMatch?.id)
        val taughtMatch = OfflineBrainEngine.findBestKnowledgeMatch("আমার দোকানের ঠিকানা কোথায়", items)
        assertEquals("2", taughtMatch?.id)
    }

    @Test
    fun extractYouTubeMusicAndAppOpen_parseBanglishAndBanglaCommands() {
        assertEquals("Kesariya", extractYouTubeSearchQuery("YouTube e Kesariya chalao"))
        assertEquals("তুমি আমার গান", extractYouTubeSearchQuery("ইউটিউবে তুমি আমার গান চালাও"))
        assertEquals("bangla song", extractYouTubeSearchQuery("youtube e bangla song search koro"))
        assertEquals("bangla hit songs", extractYouTubeSearchQuery("youtube e gan chalao"))
        assertEquals("Believer", extractYouTubeSearchQuery("play Believer on YouTube"))

        assertEquals(null, extractMusicPlayRequest("gan bajao")?.songQuery)
        assertEquals(null, extractMusicPlayRequest("গান বাজাও")?.songQuery)
        assertTrue(extractMusicPlayRequest("gan bajao") != null)
        assertEquals("Shape of You", extractMusicPlayRequest("Shape of You gan bajao")?.songQuery)
        assertEquals("Kesariya", extractMusicPlayRequest("Kesariya shonao")?.songQuery)

        assertEquals("Spotify", extractAppOpenTarget("open Spotify"))
        assertEquals("Telegram", extractAppOpenTarget("Telegram kholo"))
        assertEquals("WhatsApp", extractAppOpenTarget("WhatsApp খুলে দাও"))
        assertNull(extractAppOpenTarget("open Notes"))
    }

    @Test
    fun buildMultimodalPromptForGemini_groundsCameraAndScreenVisionInBanglaAndBanglish() {
        val camPrompt = buildMultimodalPromptForGemini(
            userPrompt = "amar hate ki ache?",
            hasVisualFrame = true,
            visualSource = VisualInputSource.LIVE_CAMERA
        )
        assertTrue(camPrompt.contains("LIVE CAMERA VISION ACTIVE"))
        assertTrue(camPrompt.contains("Bangla or Banglish"))
        assertTrue(camPrompt.contains("NEVER say you cannot see through a camera"))
        assertTrue(camPrompt.contains("amar hate ki ache?"))

        val screenPrompt = buildMultimodalPromptForGemini(
            userPrompt = "screen e ki error dekhacche?",
            hasVisualFrame = true,
            visualSource = VisualInputSource.SHARE_SCREEN
        )
        assertTrue(screenPrompt.contains("LIVE SCREEN SHARE VISION ACTIVE"))
        assertTrue(screenPrompt.contains("Bangla or Banglish"))
        assertTrue(screenPrompt.contains("NEVER say you cannot see the user's screen"))

        assertEquals(
            "plain chat",
            buildMultimodalPromptForGemini("plain chat", hasVisualFrame = false, visualSource = VisualInputSource.LIVE_CAMERA)
        )
    }

    @Test
    fun cartesiaTtsHelpers_configureActiveSonicModelBengaliAndMaleFemaleVoices() {
        assertEquals("sonic-3.6", CARTESIA_MODEL_ID)
        assertEquals(CARTESIA_MALE_VOICE_ID, selectCartesiaVoiceId(preferMaleVoice = true))
        assertEquals(CARTESIA_FEMALE_VOICE_ID, selectCartesiaVoiceId(preferMaleVoice = false))

        assertEquals("", resolveEffectiveCartesiaApiKey(""))
        assertEquals("", resolveEffectiveCartesiaApiKey(PLACEHOLDER_CARTESIA_KEY))
        assertEquals("sk_car_test_key", resolveEffectiveCartesiaApiKey("  sk_car_test_key  "))

        // Sunsetted / unsupported models (410, 400, 404, 422) fall back; auth/billing (401, 402) stop immediately
        assertTrue(shouldRetryCartesiaWithNextModel(410))
        assertTrue(shouldRetryCartesiaWithNextModel(404))
        assertTrue(shouldRetryCartesiaWithNextModel(422))
        assertFalse(shouldRetryCartesiaWithNextModel(401))
        assertFalse(shouldRetryCartesiaWithNextModel(402))
        assertEquals("sonic-3.6", CARTESIA_MODEL_ATTEMPTS.first().modelId)
        assertTrue(CARTESIA_MODEL_ATTEMPTS.any { it.modelId == "sonic-3.5" })

        val femalePayload = buildCartesiaTtsPayloadJson(
            transcript = "হ্যালো বন্ধু, কেমন আছো?",
            preferMaleVoice = false
        )
        assertTrue(femalePayload.contains("\"model_id\":\"$CARTESIA_MODEL_ID\""))
        assertTrue(femalePayload.contains("\"language\":\"$CARTESIA_LANGUAGE_BN\""))
        assertTrue(femalePayload.contains("\"id\":\"$CARTESIA_FEMALE_VOICE_ID\""))
        assertTrue(femalePayload.contains("হ্যালো বন্ধু, কেমন আছো?"))

        val malePayload = buildCartesiaTtsPayloadJson(
            transcript = "আমি ভালো আছি।",
            preferMaleVoice = true
        )
        assertTrue(malePayload.contains("\"id\":\"$CARTESIA_MALE_VOICE_ID\""))
    }

    @Test
    fun extractYouTubeSearchQuery_handlesConversationalBanglaAndBanglishPhrases() {
        assertEquals(
            "চোরাবালির পিছুটানে",
            extractYouTubeSearchQuery("চোরাবালির পিছুটানে গানটি ইউটিউবে সার্চ করে দাও")
        )
        assertEquals(
            "চোরাবালির পিছুটানে",
            extractYouTubeSearchQuery("রোহান ভাই চোরাবালির পিছুটানে গানটি ইউটিউবে সার্চ করো")
        )
        assertEquals(
            "চোরাবালির পিছুটানে",
            extractYouTubeSearchQuery("ইউটিউব খুলে চোরাবালির পিছুটানে গানটি সার্চ করে দিন")
        )
        assertEquals(
            "চোরাবালির পিছুটানে",
            extractYouTubeSearchQuery("ইউটিউবে সার্চ করো চোরাবালির পিছুটানে")
        )
        assertEquals(
            "চোরাবালির পিছুটানে",
            extractYouTubeSearchQuery("youtube e চোরাবালির পিছুটানে search kore dao")
        )
    }

    @Test
    fun normalizeAiActions_collapsesYouTubeAccessibilitySearchIntoDirectSearchAction() {
        val rawActions = listOf(
            "OPEN_APP" to "YouTube",
            "CLICK_TEXT" to "Search",
            "TYPE_TEXT" to "চোরাবালির পিছুটানে",
            "CLICK_TEXT" to "চোরাবালির পিছুটানে"
        )
        val normalized = normalizeAiActions(rawActions)
        assertEquals(
            listOf("SEARCH_YOUTUBE" to "চোরাবালির পিছুটানে"),
            normalized
        )

        val nonYouTubeActions = listOf(
            "OPEN_APP" to "WhatsApp",
            "TYPE_AND_SEND" to "Kemon acho?"
        )
        assertEquals(nonYouTubeActions, normalizeAiActions(nonYouTubeActions))
    }

    @Test
    fun extractYouTubeSearchQuery_handlesSearchAndPlayPhrases() {
        assertEquals(
            "চোরাবালির পিছুটানে",
            extractYouTubeSearchQuery("ইউটিউবে গিয়ে চোরাবালির পিছুটানে গানটি সার্চ করে প্লে করো")
        )
        assertEquals(
            "Kesariya",
            extractYouTubeSearchQuery("youtube e giye Kesariya search kore play koro")
        )
    }

    @Test
    fun extractTalkToContactsCommand_parsesMultiAndSingleContactsAcrossApps() {
        assertEquals(MessagingAppTarget.IMO, MessagingAppTarget.fromAlias("ইমোতে"))
        assertEquals(MessagingAppTarget.IMO, MessagingAppTarget.fromAlias("imo"))
        assertNull(MessagingAppTarget.fromAlias("important note"))

        val userPrompt = extractTalkToContactsCommand(
            "আমি নির্দিষ্ট কয়েকজনের ব্যক্তির নাম বলব যেমন কুদ্দুস রহিম বাদশা তুমি হোয়াটসঅ্যাপে গিয়ে এদের সাথে কথা বলো"
        )
        assertEquals(MessagingAppTarget.WHATSAPP, userPrompt?.app)
        assertEquals(listOf("কুদ্দুস", "রহিম", "বাদশা"), userPrompt?.contactNames)

        val imoMulti = extractTalkToContactsCommand("ইমোতে কুদ্দুস, রহিম ও করিমের সাথে কথা বলো")
        assertEquals(MessagingAppTarget.IMO, imoMulti?.app)
        assertEquals(listOf("কুদ্দুস", "রহিম", "করিম"), imoMulti?.contactNames)

        val tgSingle = extractTalkToContactsCommand("টেলিগ্রামে বাদশার সাথে কথা বলো")
        assertEquals(MessagingAppTarget.TELEGRAM, tgSingle?.app)
        assertEquals(listOf("বাদশা"), tgSingle?.contactNames)

        val enMulti = extractTalkToContactsCommand("talk to Kuddus, Rahim and Badsha on Messenger")
        assertEquals(MessagingAppTarget.MESSENGER, enMulti?.app)
        assertEquals(listOf("Kuddus", "Rahim", "Badsha"), enMulti?.contactNames)

        // Do not hijack ordinary chat commands with assistant
        assertNull(extractTalkToContactsCommand("তুমি বাংলায় কথা বলো"))
        assertNull(extractTalkToContactsCommand("আমার সাথে কথা বলো"))
    }

    @Test
    fun resolveAutoReplyDecision_triggersAiChatForBlankCustomReplySpecificContacts() {
        val aiSpecificRules = listOf(
            AutoReplyCustomRule(id = "1", contactName = "কুদ্দুস", customReply = "", isPriority = true),
            AutoReplyCustomRule(id = "2", contactName = "রহিম", customReply = "", isPriority = true)
        )

        assertEquals(
            AutoReplyDecision.GenerateAiOrDefault,
            resolveAutoReplyDecision("কুদ্দুস", AutoReplyMode.SPECIFIC_CONTACTS, aiSpecificRules, isQuietHoursActive = false)
        )
        assertEquals(
            AutoReplyDecision.GenerateAiOrDefault,
            resolveAutoReplyDecision("Kuddus", AutoReplyMode.SPECIFIC_CONTACTS, aiSpecificRules, isQuietHoursActive = true)
        )
        assertEquals(
            AutoReplyDecision.SkipNoMatchingRule,
            resolveAutoReplyDecision("অপরিচিত ব্যক্তি", AutoReplyMode.SPECIFIC_CONTACTS, aiSpecificRules, isQuietHoursActive = false)
        )
    }

    @Test
    fun freeImageFallbackHelpers_buildValidTxt2ImgAndImg2ImgPayloadsAndDetectQuotaStops() {
        val txtPayload = buildAiHordeGeneratePayloadJson(
            prompt = "Sunset over Padma river",
            sourceImageBase64 = null
        )
        assertTrue(txtPayload.contains("\"prompt\":\"Sunset over Padma river ### "))
        assertTrue(txtPayload.contains("\"width\":512"))
        assertTrue(txtPayload.contains("\"height\":512"))
        assertFalse(txtPayload.contains("\"source_image\""))
        assertFalse(txtPayload.contains("\"source_processing\""))

        val imgPayload = buildAiHordeGeneratePayloadJson(
            prompt = "Two friends smiling together",
            sourceImageBase64 = "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
            denoisingStrength = 0.42
        )
        assertTrue(imgPayload.contains("\"source_image\":\"/9j/4AAQSkZJRg==\""))
        assertTrue(imgPayload.contains("\"source_processing\":\"img2img\""))
        assertTrue(imgPayload.contains("\"denoising_strength\":0.42"))

        assertTrue(shouldStopGeminiImageLoop("HTTP 429: Quota exceeded limit: 0"))
        assertTrue(shouldStopGeminiImageLoop("API_KEY_INVALID"))
        assertFalse(shouldStopGeminiImageLoop("HTTP 503 service temporarily overloaded"))

        assertTrue(shouldShiftSubjectForCompanion("এই ছবির পাশে আরেকজন বন্ধু যুক্ত করো"))
        assertTrue(shouldShiftSubjectForCompanion("Add a friend standing next to me"))
        assertFalse(shouldShiftSubjectForCompanion("এই ছবির ব্যাকগ্রাউন্ড বদলে দাও"))

        assertTrue(isImageEditOrCombineRequest("দুইজন একসাথে মিশাও", attachedCount = 2))
        assertTrue(isImageGenerationRequest("রাতের ঢাকার সুন্দর দৃশ্য আঁকো"))
    }

    @Test
    fun freeNeuralTtsHelpers_generateValidEdgeTokenSsmlGeminiPayloadAndWavHeader() {
        val gec = generateEdgeSecMsGec(unixSeconds = 1765230000L)
        assertEquals(64, gec.length)
        assertTrue(gec.all { it in '0'..'9' || it in 'A'..'F' })
        // 5-minute window rounding produces identical hash within same 300s bucket
        assertEquals(gec, generateEdgeSecMsGec(unixSeconds = 1765230120L))

        assertEquals(EDGE_BN_FEMALE_VOICE, selectEdgeBengaliVoice(preferMaleVoice = false))
        assertEquals(EDGE_BN_MALE_VOICE, selectEdgeBengaliVoice(preferMaleVoice = true))
        assertEquals("+0%", formatEdgeProsodyRate(1.0f))
        assertEquals("-10%", formatEdgeProsodyRate(0.90f))

        val ssml = buildEdgeTtsSsml("হ্যালো বন্ধু <test> & \"ok\"", preferMaleVoice = true, speechRate = 1.0f)
        assertTrue(ssml.contains("voice name='$EDGE_BN_MALE_VOICE'"))
        assertTrue(ssml.contains("&lt;test&gt; &amp; &quot;ok&quot;"))

        val geminiMale = buildGeminiTtsPayloadJson("কেমন আছো", preferMaleVoice = true)
        assertTrue(geminiMale.contains("\"responseModalities\":[\"AUDIO\"]"))
        assertTrue(geminiMale.contains("\"voiceName\":\"$GEMINI_MALE_VOICE\""))
        val geminiFemale = buildGeminiTtsPayloadJson("কেমন আছো", preferMaleVoice = false)
        assertTrue(geminiFemale.contains("\"voiceName\":\"$GEMINI_FEMALE_VOICE\""))

        val fakePcm = ByteArray(100) { 0x12 }
        val wav = wrapPcm16MonoToWav(fakePcm, sampleRate = 24000)
        assertEquals(144, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    }

    @Test
    fun resilientChatHelpers_supportGemmaPoolsAlternatingHistoryAndAiHordeFallback() {
        assertTrue(GEMINI_TEXT_MODEL_CANDIDATES.contains("gemini-2.5-flash"))
        assertTrue(GEMMA_TEXT_MODEL_CANDIDATES.contains("gemma-3-27b-it"))
        assertTrue(isGemmaModel("gemma-3-27b-it"))
        assertTrue(isGemmaModel("gemma-3-12b-it"))
        assertFalse(isGemmaModel("gemini-2.5-flash"))

        val authErr = IllegalStateException("HTTP 401 API_KEY_INVALID")
        val quotaErr = IllegalStateException("HTTP 429 You exceeded your current quota RESOURCE_EXHAUSTED")
        val notFoundErr = IllegalStateException("HTTP 404 models/gemini-x is not found")
        val devInstErr = IllegalStateException("HTTP 400 Developer instruction is not enabled for models/gemma-3-27b-it")

        assertTrue(isChatAuthFailure(authErr))
        assertFalse(shouldRetryChatWithNextModel(authErr))
        assertTrue(isRateLimitOrQuotaError(quotaErr))
        assertTrue(shouldRetryChatWithNextModel(quotaErr))
        assertTrue(shouldRetryChatWithNextModel(notFoundErr))
        assertTrue(shouldRetryChatWithNextModel(devInstErr))

        val rawHistory = listOf(
            ChatTurn(id = "0", isUser = false, text = "হ্যালো রোহান, আমি প্রস্তুত আছি।"),
            ChatTurn(id = "1", isUser = true, text = "হ্যালো"),
            ChatTurn(id = "2", isUser = true, text = "কেমন আছো?"),
            ChatTurn(id = "3", isUser = false, text = "আমি ভালো আছি!"),
            ChatTurn(id = "4", isUser = true, text = "Dangling user turn")
        )
        val normalized = normalizeAlternatingHistory(rawHistory)
        assertEquals(2, normalized.size)
        assertTrue(normalized[0].isUser)
        assertTrue(normalized[0].text.contains("হ্যালো"))
        assertTrue(normalized[0].text.contains("কেমন আছো?"))
        assertFalse(normalized[1].isUser)
        assertEquals("আমি ভালো আছি!", normalized[1].text)

        val gemmaPrompt = buildCompactPersonaPromptForGemma(
            tone = AssistantTone.CONCISE,
            history = normalized,
            userPrompt = "আজকের আবহাওয়া কেমন?"
        )
        assertTrue(gemmaPrompt.contains("Bondhu AI"))
        assertTrue(gemmaPrompt.contains("Rohan"))
        assertTrue(gemmaPrompt.contains("আমি ভালো আছি!"))
        assertTrue(gemmaPrompt.contains("আজকের আবহাওয়া কেমন?"))

        val hordePayload = buildAiHordeTextPayloadJson(
            prompt = "বাংলায় একটি সুন্দর উত্তর দাও",
            tone = AssistantTone.FRIENDLY,
            history = normalized
        )
        assertTrue(hordePayload.contains("\"max_length\":220"))
        assertTrue(hordePayload.contains("\"max_context_length\":1024"))
        assertTrue(hordePayload.contains("বাংলায় একটি সুন্দর উত্তর দাও"))

        assertEquals(
            "আমি ভালো আছি বন্ধু!",
            cleanAiHordeGeneratedText("আমি ভালো আছি বন্ধু!<|eot_id|> extra")
        )
        assertEquals(
            "Hello there!",
            cleanAiHordeGeneratedText("Hello there!</s>")
        )
        assertEquals(
            "আসল উত্তর",
            cleanAiHordeGeneratedText("<think>deep reasoning</think>\nআসল উত্তর<|eot_id|>")
        )
    }

    @Test
    fun liveModelDiscoveryAndEdgeGoogleTtsHelpers_workReliably() {
        val sampleJson = """
            {
              "models": [
                {"name": "models/gemini-2.5-flash-preview-tts", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash-image", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/embedding-001", "supportedGenerationMethods": ["embedContent"]},
                {"name": "models/gemma-3-27b-it", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemma-4-31b-it", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash-lite", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()
        val discovered = parseDiscoveredChatModels(sampleJson)
        assertFalse(discovered.contains("gemini-2.5-flash-preview-tts"))
        assertFalse(discovered.contains("gemini-2.5-flash-image"))
        assertFalse(discovered.contains("embedding-001"))
        assertEquals("gemini-2.5-flash-lite", discovered.first())
        assertTrue(discovered.indexOf("gemini-2.5-flash") < discovered.indexOf("gemma-4-31b-it"))
        assertTrue(discovered.indexOf("gemma-4-31b-it") < discovered.indexOf("gemma-3-27b-it"))

        val muid = generateEdgeMuidCookieValue()
        assertEquals(32, muid.length)
        assertTrue(muid.all { it in '0'..'9' || it in 'A'..'F' })

        val epoch = parseHttpDateToEpochSeconds("Wed, 09 Dec 2026 17:22:22 GMT")
        assertTrue(epoch != null && epoch > 1_700_000_000L)

        val ttsChunks = splitTextForShortTtsUrl(
            "আজকের দিনটি খুব সুন্দর। " + List(6) { "আমরা একসাথে বাংলায় সুন্দরভাবে কথা বলছি।" }.joinToString(" "),
            maxChars = 160
        )
        assertTrue(ttsChunks.size >= 2)
        assertTrue(ttsChunks.all { it.isNotBlank() && it.length <= 160 })
    }

    @Test
    fun fiverrAutonomousEngine_detectsAllZeroTypingModesAndBuildsCompleteDirectives() {
        assertEquals(FiverrWorkflowMode.AUTO_GIG, detectFiverrWorkflowMode("Auto Gig for AI website"))
        assertEquals(FiverrWorkflowMode.AUTO_GIG, detectFiverrWorkflowMode("একটি ফাইভার গিগ তৈরি করে দাও"))
        assertEquals(
            FiverrWorkflowMode.CLIENT_REPLY,
            detectFiverrWorkflowMode("Hi, I need a portfolio website and my budget is $50")
        )
        assertEquals(FiverrWorkflowMode.CLIENT_REPLY, detectFiverrWorkflowMode("Client Reply: craft proposal"))
        assertEquals(
            FiverrWorkflowMode.FREE_APP_CODE,
            detectFiverrWorkflowMode("Free App Code — Build 100% complete working single-file HTML5 app")
        )
        assertEquals(FiverrWorkflowMode.DELIVERY_PACK, detectFiverrWorkflowMode("Delivery Msg for client"))
        assertEquals(FiverrWorkflowMode.NONE, detectFiverrWorkflowMode("কেমন আছো রোহান"))

        val gigDirective = buildFiverrSystemDirective(FiverrWorkflowMode.AUTO_GIG)
        assertTrue(gigDirective.contains("5 High-Search, Low-Competition Fiverr SEO Tags"))
        assertTrue(gigDirective.contains("UNDER 80 characters"))
        assertTrue(gigDirective.contains("3-Tier Pricing Table"))
        assertTrue(gigDirective.contains("5 Client FAQs"))
        assertTrue(gigDirective.contains("Free AI Gig Thumbnail Prompt"))
        assertTrue(gigDirective.contains("[[ACTION:SHOW_IMAGE:"))

        val appDirective = buildFiverrSystemDirective(FiverrWorkflowMode.FREE_APP_CODE)
        assertTrue(appDirective.contains("NEVER write `// add code here`"))
        assertTrue(appDirective.contains("100% FREE STACK ONLY"))
        assertTrue(appDirective.contains("Fiverr Order Delivery Message"))
        assertTrue(appDirective.contains("3-Step Free Deployment Instructions"))

        val replyDirective = buildFiverrSystemDirective(FiverrWorkflowMode.CLIENT_REPLY)
        assertTrue(replyDirective.contains("NO placeholders"))

        val gemmaFiverrPrompt = buildCompactPersonaPromptForGemma(
            tone = AssistantTone.CONCISE,
            history = emptyList(),
            userPrompt = "Auto Gig",
            overrideSystemDirective = gigDirective
        )
        assertTrue(gemmaFiverrPrompt.contains("TASK — AUTO-GENERATE COMPLETE FIVERR GIG PACK"))
        assertFalse(gemmaFiverrPrompt.contains("Reply concisely in 1-2 crisp"))

        assertTrue(buildFiverrSpokenSummaryBn(FiverrWorkflowMode.AUTO_GIG).contains("ফাইভার গিগ"))
        assertTrue(buildFiverrSpokenSummaryBn(FiverrWorkflowMode.FREE_APP_CODE).contains("১০০% ফ্রি"))

        // Screen auto-fill intent detection (including exact Bengali voice transcripts from user)
        assertTrue(detectFiverrScreenFillRequest("আপনি করতে পারছেনা"))
        assertTrue(detectFiverrScreenFillRequest("সে কোন ভাবে পারছেনা আপনি একটু চেষ্টা করুন"))
        assertTrue(detectFiverrScreenFillRequest("এ অ্যাপস এর জন্য আমার ফাইবারে বসে দিতে পারে"))
        assertTrue(detectFiverrScreenFillRequest("তুমি নিজে ফাইভারে গিয়ে বসিয়ে দাও"))
        assertTrue(detectFiverrScreenFillRequest("Please fill it on fiverr for me"))
        assertFalse(detectFiverrScreenFillRequest("কেমন আছো বন্ধু"))

        val sampleGigOutput = """
            তোমার জন্য সম্পূর্ণ ফাইভার গিগ তৈরি করেছি।
            1. 5 High-Search, Low-Competition Fiverr SEO Tags:
            ```text
            ai web app, custom website, html5 css3, free hosting, landing page
            ```
            2. High-Converting Gig Title:
            ```text
            I will build your custom AI web app and responsive landing page fast
            ```
            3. Full Formatted Gig Description:
            ```markdown
            Launch your modern AI web application with clean responsive design, fast loading, and 100% free hosting setup!
            ```
        """.trimIndent()
        assertTrue(isFiverrContentTurn(sampleGigOutput))
        assertFalse(isFiverrContentTurn("হ্যালো রোহান, কেমন আছো?"))

        val pack = extractFiverrAutoFillPack(sampleGigOutput)
        assertEquals("I will build your custom AI web app and responsive landing page fast", pack.title)
        assertEquals("build your custom AI web app and responsive landing page fast", pack.titleWithoutIWill)
        assertTrue(pack.isGigPack)
        assertEquals(5, pack.tags.size)
        assertTrue(pack.description?.contains("Launch your modern AI web application") == true)
        assertTrue(pack.primaryPasteText.contains("Launch your modern AI web application"))

        com.example.ai.FiverrAutoFillSessionStore.update(pack)
        assertEquals(pack.title, com.example.ai.FiverrAutoFillSessionStore.latestPack?.title)

        val defaultGemmaPrompt = buildCompactPersonaPromptForGemma(
            tone = AssistantTone.FRIENDLY,
            history = emptyList(),
            userPrompt = "আপনি করতে পারছেন না?"
        )
        assertFalse(defaultGemmaPrompt.contains("BondhuAccessibilityService"))
        assertTrue(defaultGemmaPrompt.contains("AUTO_FILL_FIVERR"))
        assertTrue(defaultGemmaPrompt.contains("SHOW_IMAGE"))
        assertTrue(defaultGemmaPrompt.contains("SEARCH_YOUTUBE"))
        assertTrue(defaultGemmaPrompt.contains("Banglish"))
    }
}
