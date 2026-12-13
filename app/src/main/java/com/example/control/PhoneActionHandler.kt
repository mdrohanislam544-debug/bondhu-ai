package com.example.control

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.util.Locale

private const val TAG = "PhoneActionHandler"
private val BENGALI_CHAR_REGEX = Regex("[\\u0980-\\u09FF]")

private val NON_APP_LAUNCH_KEYWORDS = Regex(
    "\\b(code|html|css|javascript|kotlin|python|website|webpage|clone|design|image|picture|photo|logo|post|caption|bio|marketing|business)\\b|" +
        "(কোড|ওয়েবসাইট|ওয়েবসাইট|ছবি|লোগো|পোস্ট|ক্যাপশন|বায়ো|ব্যবসা|বানিয়ে দাও|বানাও|তৈরি করো|লিখে দাও|ডিজাইন)",
    RegexOption.IGNORE_CASE
)

private val OPEN_VERB_REGEX = Regex(
    "\\b(open|launch|start|run|show|go to|kholo|khulo|khule\\s+dao|khule\\s+din|khule\\s+de|open\\s+koro|open\\s+kor|open\\s+dao|chalu\\s+koro|chalu|chalao|chala)\\b|" +
        "(খোলো|খুলো|খুলে\\s+দাও|খুলে\\s+দিন|খুলে\\s+দে|ওপেন|চালু|চালাও)",
    RegexOption.IGNORE_CASE
)

private val MAP_DESTINATION_PATTERNS = listOf(
    Regex("^(?:please\\s+)?(?:set|change|pin|update)\\s+(?:my\\s+)?(?:google\\s+)?(?:maps?\\s+)?location\\s+(?:to|in|at)\\s+(.+)$", RegexOption.IGNORE_CASE),
    Regex("^(?:please\\s+)?(?:navigate|directions|route|take me|go)\\s+to\\s+(.+?)(?:\\s+(?:on|in)\\s+(?:google\\s+)?maps?)?$", RegexOption.IGNORE_CASE),
    Regex("^(?:please\\s+)?(?:search|find|show)\\s+(.+?)\\s+(?:on|in)\\s+(?:google\\s+)?maps?$", RegexOption.IGNORE_CASE),
    Regex("(?:গুগল\\s+)?(?:ম্যাপে|লোকেশন|ম্যাপ)\\s+(.+?)\\s+(?:সেট\\s+করো|সেট\\s+করে\\s+দাও|দেখাও|খুঁজে\\s+দাও|যাও|চালু\\s+করো).*$"),
    Regex("(?:আমার\\s+)?(?:গুগল\\s+)?লোকেশন\\s+(.+?)\\s+(?:সেট|ঠিক)\\s+(?:করো|করে\\s+দাও).*$")
)

private val LOCATION_ENABLE_REGEX = Regex(
    "\\b(turn on|enable|switch on|activate|start)\\s+(?:my\\s+)?(?:phone\\s+|mobile\\s+|google\\s+)?(location|gps)\\b|" +
        "\\b(?:google\\s+)?(?:location|gps)\\s+(?:on|chalu)\\s*(?:koro|kor|dao)?\\b|" +
        "(?:মোবাইলের\\s+|ফোনের\\s+|গুগল\\s+)?(?:লোকেশন|জিপিএস|location|gps)\\s*(?:অন|চালু|ওপেন|সেট)\\s*(?:করো|করুন|করে দাও|কর|দাও)?",
    RegexOption.IGNORE_CASE
)

private val LOCATION_DISABLE_REGEX = Regex(
    "\\b(turn off|disable|switch off|stop)\\s+(?:my\\s+)?(?:phone\\s+|mobile\\s+|google\\s+)?(location|gps)\\b|" +
        "\\b(?:google\\s+)?(?:location|gps)\\s+(?:off|bandho|bondho)\\s*(?:koro|kor|dao)?\\b|" +
        "(?:মোবাইলের\\s+|ফোনের\\s+|গুগল\\s+)?(?:লোকেশন|জিপিএস|location|gps)\\s*(?:অফ|বন্ধ)\\s*(?:করো|করুন|করে দাও|কর|দাও)?",
    RegexOption.IGNORE_CASE
)

private val CURRENT_LOCATION_QUERY_REGEX = Regex(
    "\\b(?:what(?:'s| is)\\s+my\\s+(?:current\\s+)?location|where\\s+am\\s+i)\\b|" +
        "(?:আমার\\s+(?:বর্তমান\\s+)?লোকেশন\\s*(?:কোথায়|কোথায়|কী|কি|দেখাও|বলো)|আমি\\s+এখন\\s+কোথায়|আমি\\s+এখন\\s+কোথায়)",
    RegexOption.IGNORE_CASE
)

private val TORCH_ON_REGEX = Regex(
    "\\b(?:turn on|enable|open)\\s+(?:the\\s+)?(?:flashlight|torch)\\b|" +
        "\\b(?:flashlight|torch|light)\\s+(?:on|jalao|chalu)\\s*(?:koro|dao)?\\b|" +
        "(?:ফ্ল্যাশলাইট|ফ্ল্যাশ\\s*লাইট|টর্চ|ফ্ল্যাশ|লাইট)\\s*(?:অন|জ্বালাও|জ্বালিয়ে\\s+দাও|চালু)\\s*(?:করো|করুন|করে দাও|দাও)?",
    RegexOption.IGNORE_CASE
)

private val TORCH_OFF_REGEX = Regex(
    "\\b(?:turn off|disable|close)\\s+(?:the\\s+)?(?:flashlight|torch)\\b|" +
        "\\b(?:flashlight|torch|light)\\s+(?:off|bandho|bondho)\\s*(?:koro|dao)?\\b|" +
        "(?:ফ্ল্যাশলাইট|ফ্ল্যাশ\\s*লাইট|টর্চ|ফ্ল্যাশ|লাইট)\\s*(?:অফ|বন্ধ|নেভাও|নিভিয়ে\\s+দাও)\\s*(?:করো|করুন|করে দাও|দাও)?",
    RegexOption.IGNORE_CASE
)

private val VOLUME_UP_REGEX = Regex(
    "\\b(?:volume\\s+up|increase\\s+volume|louder|turn\\s+up\\s+(?:the\\s+)?volume)\\b|" +
        "\\b(?:volume|sound)\\s+(?:barao|up)\\b|" +
        "(?:ভলিউম|সাউন্ড|আওয়াজ|আওয়াজ)\\s*(?:বাড়াও|বাড়াও|বাড়িয়ে\\s+দাও|বেশি\\s+করো|ফুল\\s+করো)",
    RegexOption.IGNORE_CASE
)

private val VOLUME_DOWN_REGEX = Regex(
    "\\b(?:volume\\s+down|decrease\\s+volume|quieter|lower\\s+(?:the\\s+)?volume)\\b|" +
        "\\b(?:volume|sound)\\s+(?:komao|down)\\b|" +
        "(?:ভলিউম|সাউন্ড|আওয়াজ|আওয়াজ)\\s*(?:কমাও|কমিয়ে\\s+দাও|কম\\s+করো|আস্তে\\s+করো)",
    RegexOption.IGNORE_CASE
)

private val VOLUME_MUTE_REGEX = Regex(
    "\\b(?:mute\\s+(?:phone|volume|sound)|silent\\s+mode)\\b|" +
        "(?:ফোন\\s+|মোবাইল\\s+|সাউন্ড\\s+|ভলিউম\\s+)?(?:মিউট|সাইলেন্ট|নীরব)\\s*(?:করো|করুন|করে দাও)?",
    RegexOption.IGNORE_CASE
)

private val WIFI_COMMAND_REGEX = Regex(
    "\\b(?:turn on|turn off|open|enable|disable|toggle)\\s+(?:the\\s+)?wi-?fi\\b|" +
        "\\bwi-?fi\\s+(?:on|off|chalu|bandho)\\s*(?:koro|dao)?\\b|" +
        "(?:ওয়াইফাই|ওয়াইফাই|ওয়াই-ফাই|ওয়াই-ফাই|wifi)\\s*(?:অন|অফ|বন্ধ|চালু|খোলো|সেটিংস)?\\s*(?:করো|করুন|করে দাও|খুলে দাও)?$",
    RegexOption.IGNORE_CASE
)

private val BLUETOOTH_COMMAND_REGEX = Regex(
    "\\b(?:turn on|turn off|open|enable|disable|toggle)\\s+(?:the\\s+)?bluetooth\\b|" +
        "\\bbluetooth\\s+(?:on|off|chalu|bandho)\\s*(?:koro|dao)?\\b|" +
        "(?:ব্লুটুথ|bluetooth)\\s*(?:অন|অফ|বন্ধ|চালু|খোলো|সেটিংস)?\\s*(?:করো|করুন|করে দাও|খুলে দাও)?$",
    RegexOption.IGNORE_CASE
)

private val GLOBAL_HOME_REGEX = Regex(
    "\\b(?:go\\s+home|home\\s+screen)\\b|(?:হোম\\s+স্ক্রিনে\\s+যাও|হোমে\\s+যাও)",
    RegexOption.IGNORE_CASE
)
private val GLOBAL_BACK_REGEX = Regex(
    "\\b(?:go\\s+back|navigate\\s+back)\\b|(?:ব্যাক\\s+করো|পিছনে\\s+যাও)",
    RegexOption.IGNORE_CASE
)
private val GLOBAL_NOTIFICATIONS_REGEX = Regex(
    "\\b(?:open\\s+notifications?|show\\s+notifications?)\\b|(?:নোটিফিকেশন\\s*(?:খোলো|দেখাও))",
    RegexOption.IGNORE_CASE
)
private val GLOBAL_SCREENSHOT_REGEX = Regex(
    "\\b(?:take\\s+(?:a\\s+)?screenshot)\\b|(?:স্ক্রিনশট\\s*(?:নাও|তোলো|করো|দাও))",
    RegexOption.IGNORE_CASE
)
private val SCROLL_DOWN_REGEX = Regex(
    "\\b(?:scroll\\s+down)\\b|(?:নিচে\\s+স্ক্রল\\s+করো|নিচে\\s+নামাও)",
    RegexOption.IGNORE_CASE
)
private val SCROLL_UP_REGEX = Regex(
    "\\b(?:scroll\\s+up)\\b|(?:উপরে\\s+স্ক্রল\\s+করো|উপরে\\s+উঠাও)",
    RegexOption.IGNORE_CASE
)
private val CLICK_TEXT_REGEX = Regex(
    "^(?:please\\s+)?(?:tap|click|press)\\s+(?:on\\s+)?(.+)$|" +
        "^(?:স্ক্রিনের\\s+)?(.+?)\\s*(?:বাটনে\\s+|অপশনে\\s+)?(?:ক্লিক|চাপ|ট্যাপ)\\s*(?:করো|দাও)$",
    RegexOption.IGNORE_CASE
)

private val NEXT_VIDEO_REGEX = Regex(
    "\\b(?:next\\s+video|swipe\\s+up)\\b|(?:পরের\\s+ভিডিও|নেক্সট\\s+ভিডিও)",
    RegexOption.IGNORE_CASE
)
private val PREVIOUS_VIDEO_REGEX = Regex(
    "\\b(?:previous\\s+video|last\\s+video|swipe\\s+down)\\b|(?:আগের\\s+ভিডিও)",
    RegexOption.IGNORE_CASE
)
private val LIKE_VIDEO_REGEX = Regex(
    "\\b(?:like\\s+(?:this\\s+)?video|tap\\s+like)\\b|(?:ভিডিও(?:তে)?\\s+লাইক|লাইক\\s+দাও|লাইক\\s+করো)",
    RegexOption.IGNORE_CASE
)
private val CALL_FRIEND_REGEX = Regex(
    "^(?:please\\s+)?(?:call|dial)\\s+(.+?)$|^(.+?)(?:কে|\\s+কে)\\s+(?:কল|ফোন)\\s*(?:করো|দাও|লাগাও)$",
    RegexOption.IGNORE_CASE
)

private val DIAL_PHONE_REGEX = Regex(
    "\\b(?:call|dial)\\s+([+0-9][0-9\\s-]{4,})\\b|(?:কল\\s+করো|ডায়াল\\s+করো)\\s*([+0-9][0-9\\s-]{4,})",
    RegexOption.IGNORE_CASE
)

private val RETURN_TO_BONDHU_REGEX = Regex(
    "(?:আবার\\s+)?(?:ফেরত\\s+আসো|ফিরে\\s+আসো|ফিরে\\s+যাও|ব্যাক\\s+করে\\s+আসো)|" +
        "(?:bondhu\\s*(?:ai)?\\s*(?:অ্যাপে?|অ্যাপ\\s*ইন্টারফেস|ইন্টারফেস)|অ্যাপ\\s*ইন্টারফেস|হোম\\s*ইন্টারফেস)|" +
        "\\b(?:app\\s+interface|bondhu\\s+interface|back\\s+to\\s+bondhu(?:\\s+ai)?|return\\s+to\\s+bondhu(?:\\s+ai)?|come\\s+back(?:\\s+to\\s+(?:bondhu(?:\\s+ai)?|app))?|return\\s+to\\s+(?:the\\s+)?app|go\\s+back\\s+to\\s+(?:the\\s+)?app|open\\s+bondhu(?:\\s+ai)?)\\b",
    RegexOption.IGNORE_CASE
)

internal fun isReturnToBondhuCommand(rawInput: String): Boolean {
    val trimmed = rawInput.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (trimmed.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(trimmed)) return false
    return RETURN_TO_BONDHU_REGEX.containsMatchIn(trimmed)
}

internal fun extractMapDestination(rawInput: String): String? {
    val normalized = rawInput.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (normalized.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(normalized)) return null
    for (pattern in MAP_DESTINATION_PATTERNS) {
        val match = pattern.find(normalized)
        val place = match?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (place.isNotEmpty() &&
            !place.equals("on", ignoreCase = true) &&
            !place.equals("off", ignoreCase = true) &&
            place != "অন" &&
            place != "বন্ধ" &&
            place != "চালু"
        ) {
            return place
        }
    }
    return null
}

internal fun extractTimerSeconds(rawInput: String): Int? {
    val trimmed = rawInput.trim()
    val hasTimerWord = trimmed.contains("timer", ignoreCase = true) || trimmed.contains("টাইমার")
    if (!hasTimerWord) return null
    val numberMatch = Regex("(\\d+)").find(convertBengaliDigitsToAscii(trimmed)) ?: return null
    val value = numberMatch.groupValues[1].toIntOrNull() ?: return null
    if (value <= 0) return null
    return when {
        trimmed.contains("hour", ignoreCase = true) || trimmed.contains("ঘণ্টা") || trimmed.contains("ঘন্টা") -> value * 3600
        trimmed.contains("second", ignoreCase = true) || trimmed.contains("সেকেন্ড") -> value
        else -> value * 60
    }
}

internal fun extractAlarmHourMinute(rawInput: String): Pair<Int, Int>? {
    val trimmed = rawInput.trim()
    val hasAlarmWord = trimmed.contains("alarm", ignoreCase = true) || trimmed.contains("অ্যালার্ম") || trimmed.contains("এলার্ম")
    if (!hasAlarmWord) return null
    val ascii = convertBengaliDigitsToAscii(trimmed).lowercase(Locale.US)
    val match = Regex("(\\d{1,2})(?:[.:](\\d{1,2}))?").find(ascii) ?: return null
    var hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
    if (hour !in 0..23 || minute !in 0..59) return null

    val isPm = ascii.contains("pm") || trimmed.contains("বিকাল") || trimmed.contains("সন্ধ্যা") || trimmed.contains("রাত")
    val isAm = ascii.contains("am") || trimmed.contains("সকাল") || trimmed.contains("ভোর")
    if (isPm && hour in 1..11) hour += 12
    if (isAm && hour == 12) hour = 0
    return hour to minute
}

private fun convertBengaliDigitsToAscii(input: String): String {
    val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
    val sb = StringBuilder(input.length)
    for (ch in input) {
        val idx = bnDigits.indexOf(ch)
        sb.append(if (idx >= 0) ('0' + idx) else ch)
    }
    return sb.toString()
}

enum class MessagingAppTarget(
    val aliases: List<String>,
    val packages: List<String>,
    val bnName: String,
    val enName: String
) {
    WHATSAPP(
        aliases = listOf("whatsapp", "whats app", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "ওয়াটসঅ্যাপ", "ওয়াটসঅ্যাপ", "হোয়াটসঅ্যাপে", "হোয়াটসঅ্যাপে"),
        packages = listOf("com.whatsapp", "com.whatsapp.w4b"),
        bnName = "হোয়াটসঅ্যাপ",
        enName = "WhatsApp"
    ),
    IMO(
        aliases = listOf("imo", "imo app", "ইমো", "ইমোতে", "ইমো এ", "ইমো অ্যাপ"),
        packages = listOf("com.imo.android.imoim", "com.imo.android.imoimlite", "com.imo.android.imoimbeta"),
        bnName = "ইমো",
        enName = "imo"
    ),
    MESSENGER(
        aliases = listOf("messenger", "মেসেঞ্জার", "মেসেঞ্জারে"),
        packages = listOf("com.facebook.orca"),
        bnName = "মেসেঞ্জার",
        enName = "Messenger"
    ),
    TELEGRAM(
        aliases = listOf("telegram", "টেলিগ্রাম", "টেলিগ্রামে"),
        packages = listOf("org.telegram.messenger"),
        bnName = "টেলিগ্রাম",
        enName = "Telegram"
    ),
    INSTAGRAM(
        aliases = listOf("instagram", "insta", "ইনস্টাগ্রাম", "ইন্সটাগ্রাম", "ইনস্টাগ্রামে", "ইন্সটাগ্রামে"),
        packages = listOf("com.instagram.android", "com.instagram.lite"),
        bnName = "ইনস্টাগ্রাম",
        enName = "Instagram"
    ),
    TIKTOK(
        aliases = listOf("tiktok", "tik tok", "টিকটক", "টিকটকে", "টিক টক"),
        packages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        bnName = "টিকটক",
        enName = "TikTok"
    ),
    MESSAGES(
        aliases = listOf("messages", "sms", "মেসেজেস", "মেসেজ অ্যাপ", "এসএমএস"),
        packages = listOf("com.google.android.apps.messaging"),
        bnName = "মেসেজেস",
        enName = "Messages"
    );

    companion object {
        fun fromAlias(raw: String?): MessagingAppTarget? {
            val clean = raw?.trim()?.lowercase(Locale.getDefault())?.removeSuffix("এ")?.trim().orEmpty()
            if (clean.isEmpty()) return null
            return entries.firstOrNull { target ->
                target.aliases.any { alias ->
                    val lowerAlias = alias.lowercase(Locale.getDefault())
                    if (lowerAlias.all { it.code < 128 }) {
                        Regex("\\b${Regex.escape(lowerAlias)}\\b", RegexOption.IGNORE_CASE)
                            .containsMatchIn(clean) ||
                            Regex("\\b${Regex.escape(lowerAlias)}(?:e|te|a)\\b", RegexOption.IGNORE_CASE)
                                .containsMatchIn(clean)
                    } else {
                        clean.contains(lowerAlias)
                    }
                }
            }
        }
    }
}

internal data class ChatMessageCommand(
    val app: MessagingAppTarget,
    val friendName: String,
    val messageText: String,
    val appExplicitlySpecified: Boolean = true
)

data class TalkToContactsCommand(
    val app: MessagingAppTarget,
    val contactNames: List<String>,
    val appExplicitlySpecified: Boolean = true
)

internal data class DirectTypeCommand(
    val text: String,
    val sendAfter: Boolean
)

private val BENGALI_APP_CHAT_REGEX = Regex(
    "^(?:অনুগ্রহ\\s+করে\\s+)?(হোয়াটসঅ্যাপে|হোয়াটসঅ্যাপে|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|ইমোতে|ইমো|মেসেঞ্জারে|মেসেঞ্জার|টেলিগ্রামে|টেলিগ্রাম|ইনস্টাগ্রামে|ইন্সটাগ্রামে|ইনস্টাগ্রাম|টিকটকে|টিকটক|whatsapp\\s*এ?|imo\\s*(?:তে|এ)?|messenger\\s*এ?|telegram\\s*এ?|instagram\\s*এ?|tiktok\\s*এ?)\\s+(.+?)(?:কে|\\s+কে)\\s+(?:মেসেজ\\s+পাঠাও|মেসেজ\\s+দাও|মেসেজ\\s+করো|রিপ্লাই\\s+দাও|লিখে\\s+পাঠাও|টাইপ\\s+করে\\s+পাঠাও|পাঠাও|লেখো|লিখো|বলো)\\s*[,:\\-]?\\s*(.+)$",
    RegexOption.IGNORE_CASE
)

private val BENGALI_DEFAULT_CHAT_REGEX = Regex(
    "^(.+?)(?:কে|\\s+কে)\\s+(?:মেসেজ\\s+পাঠাও|মেসেজ\\s+দাও|রিপ্লাই\\s+দাও|উত্তর\\s+দাও|লিখে\\s+পাঠাও|টাইপ\\s+করে\\s+পাঠাও)\\s*[,:\\-]?\\s*(.+)$",
    RegexOption.IGNORE_CASE
)

private val ENGLISH_CHAT_REGEX_A = Regex(
    "^(?:please\\s+)?(?:send\\s+(?:a\\s+)?message\\s+to|reply\\s+to|message|text|dm|chat\\s+with)\\s+(.+?)\\s+(?:on|in|via)\\s+(whatsapp|whats app|imo|messenger|telegram|instagram|tiktok|messages)\\s+(?:saying|that|:|,|-)\\s*(.+)$",
    RegexOption.IGNORE_CASE
)

private val ENGLISH_CHAT_REGEX_B = Regex(
    "^(?:please\\s+)?(?:send\\s+(?:a\\s+)?message|reply)\\s+(?:on|in|via)\\s+(whatsapp|whats app|imo|messenger|telegram|instagram|tiktok|messages)\\s+to\\s+(.+?)\\s+(?:saying|that|:|,|-)\\s*(.+)$",
    RegexOption.IGNORE_CASE
)

private val DIRECT_TYPE_BENGALI_REGEX = Regex(
    "^(?:(?:এখানে|চ্যাট\\s*বক্সে|মেসেজ\\s*বক্সে|বক্সে)\\s+)?(টাইপ\\s+করে\\s+পাঠাও|লিখে\\s+পাঠাও|টাইপ\\s+করো|লেখো|লিখো)\\s*[,:\\-]?\\s*(.+)$",
    RegexOption.IGNORE_CASE
)

private val DIRECT_TYPE_ENGLISH_REGEX = Regex(
    "^(?:please\\s+)?(type\\s+and\\s+send|type\\s+text|type)\\s*[,:\\-]?\\s*(.+)$",
    RegexOption.IGNORE_CASE
)

internal fun extractChatMessageCommand(rawInput: String): ChatMessageCommand? {
    val trimmed = rawInput.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (trimmed.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(trimmed)) return null

    BENGALI_APP_CHAT_REGEX.find(trimmed)?.let { match ->
        val app = MessagingAppTarget.fromAlias(match.groupValues[1]) ?: MessagingAppTarget.WHATSAPP
        val friend = match.groupValues[2].trim()
        val msg = match.groupValues[3].trim()
        if (friend.isNotEmpty() && msg.isNotEmpty()) {
            return ChatMessageCommand(app = app, friendName = friend, messageText = msg)
        }
    }

    ENGLISH_CHAT_REGEX_A.find(trimmed)?.let { match ->
        val friend = match.groupValues[1].trim()
        val app = MessagingAppTarget.fromAlias(match.groupValues[2]) ?: MessagingAppTarget.WHATSAPP
        val msg = match.groupValues[3].trim()
        if (friend.isNotEmpty() && msg.isNotEmpty()) {
            return ChatMessageCommand(app = app, friendName = friend, messageText = msg)
        }
    }

    ENGLISH_CHAT_REGEX_B.find(trimmed)?.let { match ->
        val app = MessagingAppTarget.fromAlias(match.groupValues[1]) ?: MessagingAppTarget.WHATSAPP
        val friend = match.groupValues[2].trim()
        val msg = match.groupValues[3].trim()
        if (friend.isNotEmpty() && msg.isNotEmpty()) {
            return ChatMessageCommand(app = app, friendName = friend, messageText = msg)
        }
    }

    BENGALI_DEFAULT_CHAT_REGEX.find(trimmed)?.let { match ->
        val friend = match.groupValues[1].trim()
        val msg = match.groupValues[2].trim()
        if (friend.isNotEmpty() && msg.isNotEmpty() && !friend.contains("কোড") && !friend.contains("ছবি")) {
            return ChatMessageCommand(
                app = MessagingAppTarget.WHATSAPP,
                friendName = friend,
                messageText = msg,
                appExplicitlySpecified = false
            )
        }
    }

    return null
}

private val TALK_INTENT_REGEX = Regex(
    "(?:সাথে|সথে|সঙ্গে|দের\\s+সাথে|এদের\\s+সাথে|তাদের\\s+সাথে)\\s*(?:গিয়ে\\s+|গিয়ে\\s+)?(?:কথা\\s+বলো|কথা\\s+বল|কথা\\s+বলুন|কথা\\s+বলে\\s+আসো|কথা\\s+বলা|চ্যাট\\s+করো|জবাব\\s+দাও|রিপ্লাই\\s+দাও|রিপ্লাই\\s+দিও)|" +
        "\\b(?:talk\\s+to|talk\\s+with|chat\\s+with|converse\\s+with)\\b|" +
        "(?:er\\s+sathe|der\\s+sathe|eder\\s+sathe)?\\s*(?:kotha\\s+bolo|kotha\\s+bol|chat\\s+koro|reply\\s+dio|reply\\s+dao)",
    RegexOption.IGNORE_CASE
)

private val TALK_JEMON_REGEX = Regex(
    "(?:যেমন|যথা|names?\\s*(?:like|are)|like)\\s*[,:\\-]?\\s*(.+?)(?=\\s*(?:তুমি|আপনি|এদের|তাদের|ওদের|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|ইমো|টেলিগ্রাম|মেসেঞ্জার|ইনস্টাগ্রাম|whatsapp|imo|telegram|messenger|instagram|on\\s+|in\\s+|এদের|$))",
    RegexOption.IGNORE_CASE
)

private val TALK_LEADING_BEFORE_PRONOUN_REGEX = Regex(
    "^(.+?)\\s+(?:তুমি|আপনি)\\s+(?:হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|ইমো|টেলিগ্রাম|মেসেঞ্জার|ইনস্টাগ্রাম|whatsapp|imo|telegram|messenger|instagram)",
    RegexOption.IGNORE_CASE
)

private val TALK_BEFORE_SATHE_REGEX = Regex(
    "(?:(?:হোয়াটসঅ্যাপে?|হোয়াটসঅ্যাপে?|ইমোতে|ইমো|টেলিগ্রামে?|মেসেঞ্জারে?|ইনস্টাগ্রামে?|whatsapp\\s*(?:e|te)?|imo\\s*(?:e|te)?|telegram\\s*(?:e|te)?|messenger\\s*(?:e|te)?)\\s*(?:গিয়ে|গিয়ে|এসে|ঢুকে|giye)?\\s+)?(.+?)\\s*(?:দের\\s+সাথে|এর\\s+সাথে|ের\\s+সাথে|\\s+সাথে|\\s+সঙ্গে|\\s+er\\s+sathe|\\s+sathe)",
    RegexOption.IGNORE_CASE
)

private val TALK_ENGLISH_WITH_REGEX = Regex(
    "(?:talk\\s+to|talk\\s+with|chat\\s+with|converse\\s+with)\\s+(.+?)(?:\\s+(?:on|in|via)\\s+(?:whatsapp|imo|telegram|messenger|instagram|messages)|$)",
    RegexOption.IGNORE_CASE
)

private val TALK_NOISE_WORDS = setOf(
    "আমি", "তুমি", "আপনি", "এদের", "তাদের", "ওদের", "আমার", "তোমার", "নিজে", "নিজেই", "থেকে",
    "নির্দিষ্ট", "কয়েকজন", "কয়েকজন", "কয়েকজনের", "কয়েকজনের", "ব্যক্তি", "ব্যক্তির", "নাম", "বলব", "বলবো",
    "যেমন", "গিয়ে", "গিয়ে", "এসে", "সাথে", "সঙ্গে", "কথা", "বলো", "জবাব", "দাও", "দিও", "এবং", "ও", "আর",
    "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপে", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপে", "ইমো", "ইমোতে", "টেলিগ্রাম", "টেলিগ্রামে",
    "মেসেঞ্জার", "মেসেঞ্জারে", "ইনস্টাগ্রাম", "ইনস্টাগ্রামে",
    "whatsapp", "imo", "telegram", "messenger", "instagram", "talk", "chat", "with", "to", "on", "in", "and",
    "them", "these", "people", "contacts", "friends", "sathe", "kotha", "bolo", "er", "giye", "eder", "bhai"
)

private val SURNAME_OR_HONORIFIC_SUFFIXES = setOf(
    "ভাই", "আপা", "আপু", "মামা", "চাচা", "খালা", "ফুফু", "দাদা", "নানা", "সাহেব", "স্যার", "ম্যাডাম",
    "আহমেদ", "হোসেন", "রহমান", "ইসলাম", "খান", "মিয়া", "মিয়া", "উদ্দিন", "চৌধুরী", "সরকার",
    "vai", "bhai", "apa", "khan", "ahmed", "hossain", "rahman", "islam", "mia", "chowdhury", "sir"
)

internal fun extractTalkToContactsCommand(rawInput: String): TalkToContactsCommand? {
    val trimmed = rawInput.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (trimmed.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(trimmed)) return null
    if (extractChatMessageCommand(trimmed) != null) return null
    if (!TALK_INTENT_REGEX.containsMatchIn(trimmed)) return null

    val detectedApp = MessagingAppTarget.fromAlias(trimmed)
    val hasMultiIndicator = trimmed.contains("ব্যক্তির নাম") ||
        trimmed.contains("এদের সাথে") ||
        trimmed.contains("তাদের সাথে") ||
        trimmed.contains("eder sathe", ignoreCase = true) ||
        Regex("\\b(?:talk\\s+to|talk\\s+with|chat\\s+with)\\b", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)

    if (detectedApp == null && !hasMultiIndicator) return null

    val targetApp = detectedApp ?: MessagingAppTarget.WHATSAPP

    val candidateChunk = TALK_JEMON_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: TALK_LEADING_BEFORE_PRONOUN_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: TALK_ENGLISH_WITH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: TALK_BEFORE_SATHE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: return null

    val names = parseTalkContactNames(candidateChunk, hadExplicitSathe = trimmed.contains("সাথে") || trimmed.contains("সঙ্গে"))
    if (names.isEmpty()) return null

    return TalkToContactsCommand(
        app = targetApp,
        contactNames = names,
        appExplicitlySpecified = detectedApp != null
    )
}

private fun parseTalkContactNames(rawChunk: String, hadExplicitSathe: Boolean): List<String> {
    var cleaned = rawChunk.trim()
        .replace(Regex("^(?:আমি|তুমি|আপনি|নির্দিষ্ট|কয়েকজন(?:ের)?|কয়েকজন(?:ের)?|ব্যক্তি(?:র)?|নাম|বলব|বলবো|যেমন|এদের|তাদের|\\s)+"), "")
        .trim()
    if (cleaned.isEmpty()) return emptyList()

    // Normalize app names out if they leaked into the front of the chunk
    cleaned = cleaned.replace(
        Regex("(?:হোয়াটসঅ্যাপে?|হোয়াটসঅ্যাপে?|ইমোতে|ইমো|টেলিগ্রামে?|মেসেঞ্জারে?|ইনস্টাগ্রামে?|whatsapp\\s*(?:e|te)?|imo\\s*(?:e|te)?|telegram\\s*(?:e|te)?|messenger\\s*(?:e|te)?)\\s*(?:গিয়ে|গিয়ে|এসে|giye)?", RegexOption.IGNORE_CASE),
        " "
    ).trim()

    val delimiterNormalized = cleaned.replace(
        Regex("\\s*(?:,|;|/|&|\\s+এবং\\s+|\\s+ও\\s+|\\s+আর\\s+|\\s+and\\s+)\\s*", RegexOption.IGNORE_CASE),
        ","
    )

    val initialParts = delimiterNormalized
        .split(',')
        .map { it.trim().trim('"', '\'', '“', '”', '.', ':') }
        .filter { it.isNotEmpty() }

    val expandedParts = if (initialParts.size == 1) {
        val tokens = initialParts.first().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val looksLikeSeparateNames = tokens.size in 3..6 &&
            tokens.none { it.lowercase(Locale.getDefault()) in SURNAME_OR_HONORIFIC_SUFFIXES }
        if (looksLikeSeparateNames) tokens else initialParts
    } else {
        initialParts
    }

    return expandedParts.mapIndexedNotNull { idx, rawToken ->
        var token = rawToken
            .replace(Regex("(?:ের|এর|দের|কে)$"), "")
            .replace(Regex("'s$", RegexOption.IGNORE_CASE), "")
            .trim()
        val isLastPart = idx == expandedParts.lastIndex
        if (hadExplicitSathe && isLastPart && token.length >= 4 && token.endsWith("র")) {
            val stem = token.dropLast(1)
            val beforeR = stem.lastOrNull()
            val endsWithSurnameR = stem.endsWith("োয়া") || stem.endsWith("ওয়া") || stem.endsWith("য়া") || stem.endsWith("দা")
            if (beforeR != null && beforeR in charArrayOf('া', 'ে', 'ো', 'ু', 'ূ') && !endsWithSurnameR) {
                token = stem
            }
        }
        val lower = token.lowercase(Locale.getDefault())
        if (token.length < 2 || lower in TALK_NOISE_WORDS) null else token
    }.distinctBy { it.lowercase(Locale.getDefault()) }
}

internal fun extractDirectTypeCommand(rawInput: String): DirectTypeCommand? {
    val trimmed = rawInput.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (trimmed.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(trimmed)) return null

    DIRECT_TYPE_BENGALI_REGEX.find(trimmed)?.let { match ->
        val verb = match.groupValues[1].lowercase(Locale.getDefault())
        val text = match.groupValues[2].trim()
        if (text.isNotEmpty()) {
            val sendAfter = verb.contains("পাঠাও")
            return DirectTypeCommand(text = text, sendAfter = sendAfter)
        }
    }

    DIRECT_TYPE_ENGLISH_REGEX.find(trimmed)?.let { match ->
        val verb = match.groupValues[1].lowercase(Locale.US)
        val text = match.groupValues[2].trim()
        if (text.isNotEmpty()) {
            val sendAfter = verb.contains("send")
            return DirectTypeCommand(text = text, sendAfter = sendAfter)
        }
    }

    return null
}

private data class AppLaunchSpec(
    val aliases: List<String>,
    val packages: List<String>,
    val fallbackUrl: String,
    val bnName: String,
    val enName: String
)

private val SUPPORTED_APPS = listOf(
    AppLaunchSpec(
        aliases = listOf("youtube", "yt", "ইউটিউব"),
        packages = listOf("com.google.android.youtube"),
        fallbackUrl = "https://www.youtube.com",
        bnName = "ইউটিউব",
        enName = "YouTube"
    ),
    AppLaunchSpec(
        aliases = listOf("tiktok", "tik tok", "টিকটক", "টিক টক"),
        packages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        fallbackUrl = "https://www.tiktok.com",
        bnName = "টিকটক",
        enName = "TikTok"
    ),
    AppLaunchSpec(
        aliases = listOf("facebook", "fb", "ফেসবুক", "ফেইসবুক"),
        packages = listOf("com.facebook.katana", "com.facebook.lite"),
        fallbackUrl = "https://www.facebook.com",
        bnName = "ফেসবুক",
        enName = "Facebook"
    ),
    AppLaunchSpec(
        aliases = listOf("instagram", "insta", "ig", "ইনস্টাগ্রাম", "ইন্সটাগ্রাম"),
        packages = listOf("com.instagram.android", "com.instagram.lite"),
        fallbackUrl = "https://www.instagram.com",
        bnName = "ইনস্টাগ্রাম",
        enName = "Instagram"
    ),
    AppLaunchSpec(
        aliases = listOf("whatsapp", "whats app", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ"),
        packages = listOf("com.whatsapp", "com.whatsapp.w4b"),
        fallbackUrl = "https://wa.me",
        bnName = "হোয়াটসঅ্যাপ",
        enName = "WhatsApp"
    ),
    AppLaunchSpec(
        aliases = listOf("imo", "ইমো"),
        packages = listOf("com.imo.android.imoim", "com.imo.android.imoimlite", "com.imo.android.imoimbeta"),
        fallbackUrl = "https://imo.im",
        bnName = "ইমো",
        enName = "imo"
    ),
    AppLaunchSpec(
        aliases = listOf("messenger", "মেসেঞ্জার"),
        packages = listOf("com.facebook.orca"),
        fallbackUrl = "https://www.messenger.com",
        bnName = "মেসেঞ্জার",
        enName = "Messenger"
    ),
    AppLaunchSpec(
        aliases = listOf("telegram", "টেলিগ্রাম"),
        packages = listOf("org.telegram.messenger"),
        fallbackUrl = "https://t.me",
        bnName = "টেলিগ্রাম",
        enName = "Telegram"
    ),
    AppLaunchSpec(
        aliases = listOf("gmail", "জিমেইল"),
        packages = listOf("com.google.android.gm"),
        fallbackUrl = "https://mail.google.com",
        bnName = "জিমেইল",
        enName = "Gmail"
    ),
    AppLaunchSpec(
        aliases = listOf("google maps", "maps", "ম্যাপ", "গুগল ম্যাপ"),
        packages = listOf("com.google.android.apps.maps"),
        fallbackUrl = "https://maps.google.com",
        bnName = "গুগল ম্যাপ",
        enName = "Google Maps"
    ),
    AppLaunchSpec(
        aliases = listOf("play store", "প্লে স্টোর"),
        packages = listOf("com.android.vending"),
        fallbackUrl = "https://play.google.com",
        bnName = "প্লে স্টোর",
        enName = "Play Store"
    ),
    AppLaunchSpec(
        aliases = listOf("chrome", "google", "ক্রোম", "গুগল"),
        packages = listOf("com.android.chrome"),
        fallbackUrl = "https://www.google.com",
        bnName = "গুগল ক্রোম",
        enName = "Chrome"
    ),
    AppLaunchSpec(
        aliases = listOf("bkash", "b-kash", "বিকাশ"),
        packages = listOf("com.bKash.customerapp"),
        fallbackUrl = "https://www.bkash.com",
        bnName = "বিকাশ",
        enName = "bKash"
    ),
    AppLaunchSpec(
        aliases = listOf("nagad", "নগদ"),
        packages = listOf("com.konasl.nagad"),
        fallbackUrl = "https://nagad.com.bd",
        bnName = "নগদ",
        enName = "Nagad"
    ),
    AppLaunchSpec(
        aliases = listOf("rocket", "রকেট"),
        packages = listOf("com.dbbl.rocket"),
        fallbackUrl = "https://www.dutchbanglabank.com/rocket/rocket.html",
        bnName = "রকেট",
        enName = "Rocket"
    ),
    AppLaunchSpec(
        aliases = listOf("upay", "উপায়", "উপায়"),
        packages = listOf("com.ucb.upay.customer"),
        fallbackUrl = "https://www.upaybd.com",
        bnName = "উপায়",
        enName = "Upay"
    ),
    AppLaunchSpec(
        aliases = listOf("fiverr", "ফাইভার"),
        packages = listOf("com.fiverr.fiverr"),
        fallbackUrl = "https://www.fiverr.com/users/seller_dashboard",
        bnName = "ফাইভার",
        enName = "Fiverr"
    )
)

internal fun matchesNaturalAppCommand(normalized: String, aliases: List<String>): Boolean {
    if (normalized.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(normalized)) {
        return false
    }
    val hasAlias = aliases.any { alias ->
        if (alias.all { it.code < 128 }) {
            Regex("\\b${Regex.escape(alias)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(normalized)
        } else {
            normalized.contains(alias)
        }
    }
    if (!hasAlias) return false
    val isBareAlias = aliases.any { normalized == it }
    return isBareAlias || OPEN_VERB_REGEX.containsMatchIn(normalized)
}

enum class ActionExecutionStatus {
    STARTED,
    NOT_FOUND,
    PERMISSION_NEEDED,
    INFO
}

internal data class MusicPlayRequest(
    val songQuery: String?
)

private val YOUTUBE_PREFIX_BANGLISH_REGEX = Regex(
    "^(?:please\\s+)?(?:youtube|yt)\\s*(?:e|a|te|er|এ|তে|এতে)?\\s*(?:giye\\s+|khule\\s+)?(.+?)\\s+(?:chalao|chala|chalu\\s*koro|bajao|play(?:\\s+koro)?|search\\s+kore\\s+play(?:\\s+koro)?|search(?:\\s+kore\\s*(?:dao|din)|\\s+koro|\\s+dao)?|dekhao|dekhau|khojo|shonao|shunao|sunao|dao|open(?:\\s+koro)?)(?:\\s+(?:to|na|please|bhai|vai|bondhu))*$",
    RegexOption.IGNORE_CASE
)

private val YOUTUBE_SUFFIX_BANGLISH_REGEX = Regex(
    "^(?:please\\s+)?(.+?)\\s+(?:youtube|yt)\\s*(?:e|a|te|এ|তে)?\\s*(?:chalao|chala|chalu\\s*koro|bajao|play(?:\\s+koro)?|search\\s+kore\\s+play(?:\\s+koro)?|search(?:\\s+kore\\s*(?:dao|din)|\\s+koro|\\s+dao)?|dekhao|khojo|shonao|shunao|dao)(?:\\s+(?:to|na|please|bhai|vai|bondhu))*$",
    RegexOption.IGNORE_CASE
)

private val YOUTUBE_BENGALI_PREFIX_REGEX = Regex(
    "^ইউটিউব(?:\\s*(?:ে|তে|এ|খুলে|ওপেন\\s*করে|অ্যাপে|এর\\s*মধ্যে)|ে|তে|এ)?\\s+(?:গিয়ে\\s+|গিয়ে\\s+|যান\\s+|যাও\\s+|খুলে\\s+)?(.+?)\\s+(?:সার্চ\\s+করে\\s+(?:প্লে|চালু|চালাও)(?:\\s+করো|\\s+করে\\s+দাও)?|সার্চ(?:\\s*(?:করে\\s*(?:দাও|দিন|দে)|করো|কর|করুন|দিন|দাও))?|search(?:\\s*(?:করে\\s*(?:দাও|দিন)|করো|করুন|দাও|koro))?|খুঁজে\\s*(?:দাও|দিন|বের\\s*করো)|খোঁজো|খুজো|চালাও|চালু\\s*(?:করো|করে\\s*দাও)|বাজাও|দেখাও|শোনাও|প্লে\\s*(?:করো|করে\\s*দাও)|দাও).*$",
    RegexOption.IGNORE_CASE
)

private val YOUTUBE_BENGALI_SUFFIX_REGEX = Regex(
    "^(.+?)\\s+ইউটিউব(?:\\s*(?:ে|তে|এ|অ্যাপে)|ে|তে|এ|-এ)?\\s+(?:গিয়ে\\s+|গিয়ে\\s+)?(?:সার্চ\\s+করে\\s+(?:প্লে|চালু|চালাও)(?:\\s+করো|\\s+করে\\s+দাও)?|সার্চ(?:\\s*(?:করে\\s*(?:দাও|দিন|দে)|করো|কর|করুন|দিন|দাও))?|search(?:\\s*(?:করে\\s*(?:দাও|দিন)|করো|করুন|দাও|koro))?|খুঁজে\\s*(?:দাও|দিন|বের\\s*করো)|খোঁজো|খুজো|চালাও|চালু\\s*(?:করো|করে\\s*দাও)|বাজাও|দেখাও|শোনাও|প্লে\\s*(?:করো|করে\\s*দাও)|দাও).*$",
    RegexOption.IGNORE_CASE
)

private val YOUTUBE_VERB_FIRST_REGEX = Regex(
    "^(?:youtube|yt|ইউটিউব(?:ে|তে|এ)?)\\s+(?:e|a|te|এ|তে)?\\s*(?:গিয়ে\\s+|গিয়ে\\s+|giye\\s+)?(?:সার্চ(?:\\s+করে\\s+(?:প্লে\\s+করো|দাও)|\\s+করো)?|খুঁজে\\s*দাও|খোঁজো|চালাও|প্লে\\s*করো|search(?:\\s+kore\\s+play|\\s+koro)?|find|play)\\s+(.+)$",
    RegexOption.IGNORE_CASE
)

private val YOUTUBE_CONVERSATIONAL_PREFIX_REGEX = Regex(
    "^(?:(?:হ্যালো|হাই|আচ্ছা|দয়া\\s+করে|অনুগ্রহ\\s+করে|একটু|ভাই(?:য়া)?|রোহান(?:\\s+ভাই)?|বন্ধু|প্লিজ|please|hey|bhai|vai|bondhu)\\s*[,:-]?\\s*)+",
    RegexOption.IGNORE_CASE
)

private val YOUTUBE_ENGLISH_PATTERNS = listOf(
    Regex("^(?:please\\s+)?(?:search|find|play|look\\s+up|watch|listen\\s+to)\\s+(.+?)\\s+(?:on|in)\\s+(?:youtube|yt)$", RegexOption.IGNORE_CASE),
    Regex("^(?:please\\s+)?(?:youtube|yt)\\s+(?:search|find|play)\\s+(.+)$", RegexOption.IGNORE_CASE),
    Regex("^(?:please\\s+)?(?:youtube|yt)\\s+(?:e|a|te)\\s+(.+)$", RegexOption.IGNORE_CASE)
)

private val GENERIC_GAN_WORDS = setOf(
    "gan", "gaan", "song", "songs", "music", "audio", "ekta gan", "ekta gaan",
    "akta gan", "akta gaan", "a song", "some music", "গান", "একটা গান", "গানটি", "গানটা", "মিউজিক"
)

private val MUSIC_GENERIC_REGEX = Regex(
    "^(?:please\\s+)?(?:(?:ekta|akta|a|some)\\s+)?(?:gan|gaan|song|songs|music)\\s+(?:bajao|baja|chalao|chala|chalu\\s*koro|shonao|shunao|sunao|play(?:\\s+koro)?|dao)$|" +
        "^(?:please\\s+)?(?:play|bajao|chalao|shonao|shunao|sunao)\\s+(?:a\\s+|some\\s+|ekta\\s+|akta\\s+)?(?:gan|gaan|song|songs|music)$|" +
        "^(?:দয়া\\s+করে\\s+)?(?:একটা\\s+|কোনো\\s+)?(?:গান|গানটা|মিউজিক)\\s*(?:বাজাও|চালাও|চালু\\s*করো|শোনাও|প্লে\\s*করো|দাও)$|" +
        "^(?:বাজাও|চালাও|শোনাও)\\s+(?:একটা\\s+)?(?:গান|মিউজিক)$",
    RegexOption.IGNORE_CASE
)

private val MUSIC_NAMED_PATTERNS = listOf(
    Regex("^(?:please\\s+)?(.+?)\\s+(?:gan|gaan|song|music)\\s+(?:bajao|baja|chalao|chala|chalu\\s*koro|shonao|shunao|sunao|play(?:\\s+koro)?|dao)$", RegexOption.IGNORE_CASE),
    Regex("^(?:please\\s+)?(?:gan|gaan|song|music)\\s+(?:bajao|chalao|play(?:\\s+koro)?|shonao|shunao|sunao)\\s+(.+)$", RegexOption.IGNORE_CASE),
    Regex("^(?:please\\s+)?(.+?)\\s+(?:bajao|shonao|shunao|sunao)$", RegexOption.IGNORE_CASE),
    Regex("^(?:please\\s+)?play\\s+(?:the\\s+song\\s+|song\\s+|music\\s+)?(.+)$", RegexOption.IGNORE_CASE),
    Regex("^(?:দয়া\\s+করে\\s+)?(.+?)\\s+(?:গান(?:টা|টি)?|মিউজিক)\\s*(?:বাজাও|চালাও|শোনাও|প্লে\\s*করো|দাও)$"),
    Regex("^(?:গান|মিউজিক)\\s+(?:বাজাও|চালাও|শোনাও|প্লে\\s*করো)\\s+(.+)$"),
    Regex("^(.+?)\\s+(?:বাজাও|শোনাও)$")
)

private val APP_OPEN_PREFIX_REGEX = Regex(
    "^(?:please\\s+)?(?:open|launch|start|run)\\s+(?:the\\s+)?(.+?)(?:\\s+app)?$",
    RegexOption.IGNORE_CASE
)

private val APP_OPEN_SUFFIX_BANGLISH_REGEX = Regex(
    "^(?:please\\s+)?(.+?)\\s+(?:app(?:s)?\\s+)?(?:open\\s+koro|open\\s+kor|open\\s+dao|kholo|khulo|khule\\s+dao|khule\\s+de|khule\\s+din|chalu\\s+koro|chalao)$",
    RegexOption.IGNORE_CASE
)

private val APP_OPEN_BENGALI_SUFFIX_REGEX = Regex(
    "^(?:দয়া\\s+করে\\s+)?(.+?)\\s+(?:অ্যাপ(?:টি|টা)?\\s+)?(?:খোলো|খুলো|খুলে\\s+দাও|খুলে\\s+দিন|খুলে\\s+দে|ওপেন\\s+করো|চালু\\s+করো)$"
)

private val APP_OPEN_BENGALI_PREFIX_REGEX = Regex(
    "^(?:দয়া\\s+করে\\s+)?(?:ওপেন\\s+করো|খোলো|খুলে\\s+দাও|চালু\\s+করো)\\s+(.+?)(?:\\s+অ্যাপ(?:টি|টা)?)?$"
)

private val NON_APP_OPEN_TARGETS = setOf(
    "note", "notes", "my notes", "vault", "file", "files", "my files", "file manager",
    "gallery", "auto reply", "auto-reply", "history", "chat", "memory", "soul",
    "a bank account", "bank account", "account", "new chat", "door", "window", "link"
)

internal fun extractYouTubeSearchQuery(rawInput: String): String? {
    val normalizedRaw = rawInput.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (normalizedRaw.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(normalizedRaw)) return null
    val trimmed = YOUTUBE_CONVERSATIONAL_PREFIX_REGEX.replace(normalizedRaw, "").trim()
        .ifEmpty { normalizedRaw }

    val candidate = YOUTUBE_PREFIX_BANGLISH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: YOUTUBE_SUFFIX_BANGLISH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: YOUTUBE_BENGALI_PREFIX_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: YOUTUBE_BENGALI_SUFFIX_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: YOUTUBE_VERB_FIRST_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: YOUTUBE_ENGLISH_PATTERNS.firstNotNullOfOrNull { it.find(trimmed)?.groupValues?.getOrNull(1) }

    val cleaned = candidate
        ?.replace(Regex("^(?:গিয়ে|গিয়ে|খুলে|ওপেন\\s+করে|একটু)\\s+"), "")
        ?.replace(Regex("\\s+(?:গানটি|গানটা|ভিডিওটি|ভিডিওটা|গিয়ে|গিয়ে)$"), "")
        ?.trim()
        ?.trim('"', '\'', '“', '”', '‘', '’')
        .orEmpty()
    if (cleaned.isEmpty()) return null
    val lower = cleaned.lowercase(Locale.getDefault())
    if (lower in setOf("youtube", "yt", "app", "অ্যাপ", "খুলে", "গিয়ে", "গিয়ে")) return null
    return if (lower in GENERIC_GAN_WORDS) "bangla hit songs" else cleaned
}

internal fun extractMusicPlayRequest(rawInput: String): MusicPlayRequest? {
    val trimmed = rawInput.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (trimmed.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(trimmed)) return null
    val lower = trimmed.lowercase(Locale.getDefault())
    if (lower.contains("youtube") || lower.contains("tiktok") || lower.contains("ইউটিউব") || lower.contains("টিকটক")) {
        return null
    }
    if (MUSIC_GENERIC_REGEX.containsMatchIn(trimmed)) {
        return MusicPlayRequest(songQuery = null)
    }
    for (pattern in MUSIC_NAMED_PATTERNS) {
        val rawSong = pattern.find(trimmed)?.groupValues?.getOrNull(1)?.trim()?.trim('"', '\'').orEmpty()
        if (rawSong.isNotEmpty()) {
            val songLower = rawSong.lowercase(Locale.getDefault())
            if (songLower in setOf("video", "next video", "previous video", "game", "ভিডিও", "পরের ভিডিও")) {
                return null
            }
            return if (songLower in GENERIC_GAN_WORDS) {
                MusicPlayRequest(songQuery = null)
            } else {
                MusicPlayRequest(songQuery = rawSong)
            }
        }
    }
    return null
}

internal fun extractAppOpenTarget(rawInput: String): String? {
    val trimmed = rawInput.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (trimmed.isEmpty() || NON_APP_LAUNCH_KEYWORDS.containsMatchIn(trimmed)) return null
    val rawTarget = APP_OPEN_PREFIX_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: APP_OPEN_SUFFIX_BANGLISH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: APP_OPEN_BENGALI_SUFFIX_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: APP_OPEN_BENGALI_PREFIX_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?: return null
    val cleanTarget = rawTarget.trim().trim('"', '\'').trim()
    if (cleanTarget.isEmpty() || cleanTarget.length > 40) return null
    val lower = cleanTarget.lowercase(Locale.getDefault())
    if (lower in NON_APP_OPEN_TARGETS) return null
    if (cleanTarget.split(Regex("\\s+")).size > 4) return null
    return cleanTarget
}

sealed interface PhoneActionResult {
    data object NotMatched : PhoneActionResult
    data class Executed(
        val confirmationMessage: String,
        val requiresLocationPermission: Boolean = false,
        val requiresContactsPermission: Boolean = false,
        val openVaultTab: Int? = null,
        val status: ActionExecutionStatus = ActionExecutionStatus.STARTED,
        val actionTitle: String = ""
    ) : PhoneActionResult

    data class MfsPaymentPrepared(
        val payment: PendingMfsPayment,
        val confirmationMessage: String,
        val requiresContactsPermission: Boolean = false
    ) : PhoneActionResult

    data class TalkToContactsPrepared(
        val app: MessagingAppTarget,
        val resolvedContactNames: List<String>,
        val confirmationMessage: String,
        val automationQueued: Boolean,
        val requiresContactsPermission: Boolean = false,
        val requiresAccessibility: Boolean = false,
        val requiresNotificationAccess: Boolean = false
    ) : PhoneActionResult
}

class PhoneActionHandler(private val context: Context) {

    private val appContext = context.applicationContext
    private val contactLookup = ContactLookupHelper(appContext)

    private val tiktokSearchPatterns = listOf(
        Regex("^(?:please\\s+)?(?:search|find|play)\\s+(.+?)\\s+(?:on|in)\\s+tiktok$", RegexOption.IGNORE_CASE),
        Regex("^(?:please\\s+)?tiktok\\s+(?:e|a|te)\\s+(.+?)\\s+(?:chalao|search\\s*koro|dekhao|play)$", RegexOption.IGNORE_CASE),
        Regex("^টিকটকে\\s+(.+?)\\s+(?:সার্চ|খুঁজে|দেখাও|চালাও).*$")
    )

    fun isAccessibilityEnabled(): Boolean =
        AccessibilityAutomationBridge.isEnabled(appContext)

    fun isNotificationAccessEnabled(): Boolean =
        IncomingMessageHub.isNotificationAccessEnabled(appContext)

    fun openAccessibilitySettings(): Boolean =
        safeStartActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )

    fun openNotificationListenerSettings(): Boolean =
        safeStartActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )

    fun tryHandleCommand(rawInput: String): PhoneActionResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return PhoneActionResult.NotMatched

        val isBengali = BENGALI_CHAR_REGEX.containsMatchIn(trimmed)
        val normalized = trimmed.lowercase(Locale.getDefault()).replace(Regex("[.!?।]+$"), "").trim()

        // 1. Set destination / pin / navigation in Google Maps
        val mapDestination = extractMapDestination(trimmed)
        if (!mapDestination.isNullOrBlank()) {
            return PhoneActionResult.Executed(setGoogleMapLocation(mapDestination, isBengali))
        }

        // 2. Enable / Disable phone GPS / Google Location
        if (LOCATION_ENABLE_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(toggleLocationSetting(turnOn = true, isBengali = isBengali))
        }
        if (LOCATION_DISABLE_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(toggleLocationSetting(turnOn = false, isBengali = isBengali))
        }

        // 3. Read current location
        if (CURRENT_LOCATION_QUERY_REGEX.containsMatchIn(normalized)) {
            return handleCurrentLocationQuery(isBengali)
        }

        // 4. Flashlight / Torch
        if (TORCH_ON_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(setTorch(turnOn = true, isBengali = isBengali))
        }
        if (TORCH_OFF_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(setTorch(turnOn = false, isBengali = isBengali))
        }

        // 5. Volume & Mute
        if (VOLUME_UP_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(adjustVolume(AudioManager.ADJUST_RAISE, isBengali))
        }
        if (VOLUME_DOWN_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(adjustVolume(AudioManager.ADJUST_LOWER, isBengali))
        }
        if (VOLUME_MUTE_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(adjustVolume(AudioManager.ADJUST_MUTE, isBengali))
        }

        // 6. Wi-Fi & Bluetooth panels + optional Accessibility toggle
        if (WIFI_COMMAND_REGEX.containsMatchIn(normalized)) {
            val turnOn = when {
                normalized.contains("off") || normalized.contains("বন্ধ") || normalized.contains("অফ") -> false
                normalized.contains("on") || normalized.contains("চালু") || normalized.contains("অন") -> true
                else -> null
            }
            return PhoneActionResult.Executed(openOrToggleWifi(turnOn, isBengali))
        }
        if (BLUETOOTH_COMMAND_REGEX.containsMatchIn(normalized)) {
            val turnOn = when {
                normalized.contains("off") || normalized.contains("বন্ধ") || normalized.contains("অফ") -> false
                normalized.contains("on") || normalized.contains("চালু") || normalized.contains("অন") -> true
                else -> null
            }
            return PhoneActionResult.Executed(openOrToggleBluetooth(turnOn, isBengali))
        }

        // 7. Alarm & Timer
        extractAlarmHourMinute(trimmed)?.let { (hour, minute) ->
            return PhoneActionResult.Executed(setAlarm(hour, minute, isBengali))
        }
        extractTimerSeconds(trimmed)?.let { seconds ->
            return PhoneActionResult.Executed(setTimer(seconds, isBengali))
        }

        // 8. Dial phone number or Contact friend name
        DIAL_PHONE_REGEX.find(trimmed)?.let { match ->
            val phone = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
            if (phone.isNotEmpty()) {
                val dialed = safeStartActivity(
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                return PhoneActionResult.Executed(
                    if (dialed) {
                        if (isBengali) "$phone নম্বরে কল খুলছি।" else "Dialing $phone."
                    } else {
                        if (isBengali) "ডায়ালার খোলা যায়নি।" else "Couldn't open dialer."
                    }
                )
            }
        }
        CALL_FRIEND_REGEX.find(trimmed)?.let { match ->
            val friend = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
            if (friend.isNotEmpty() && !NON_APP_LAUNCH_KEYWORDS.containsMatchIn(friend)) {
                val contact = contactLookup.findBestContact(friend)
                if (contact != null) {
                    val dialed = safeStartActivity(
                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.rawPhone}")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    if (dialed) {
                        return PhoneActionResult.Executed(
                            if (isBengali) "${contact.displayName}-কে কল করছি।" else "Calling ${contact.displayName}."
                        )
                    }
                } else if (!contactLookup.hasReadContactsPermission()) {
                    return PhoneActionResult.Executed(
                        confirmationMessage = if (isBengali) "নাম খুঁজে পেতে কন্টাক্ট পারমিশন দিন।" else "Grant Contacts access to call $friend.",
                        requiresContactsPermission = true
                    )
                }
            }
        }

        // 9. Global hands-free & TikTok controls
        if (GLOBAL_HOME_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(
                performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_HOME, "হোম", "Home", isBengali)
            )
        }
        if (GLOBAL_BACK_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(
                performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_BACK, "ব্যাক", "Back", isBengali)
            )
        }
        if (GLOBAL_NOTIFICATIONS_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(
                performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "নোটিফিকেশন", "Notifications", isBengali)
            )
        }
        if (GLOBAL_SCREENSHOT_REGEX.containsMatchIn(normalized) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return PhoneActionResult.Executed(
                performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "স্ক্রিনশট", "Screenshot", isBengali)
            )
        }
        if (NEXT_VIDEO_REGEX.containsMatchIn(normalized) || SCROLL_DOWN_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(scrollScreen(forward = true, isBengali = isBengali))
        }
        if (PREVIOUS_VIDEO_REGEX.containsMatchIn(normalized) || SCROLL_UP_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(scrollScreen(forward = false, isBengali = isBengali))
        }
        if (LIKE_VIDEO_REGEX.containsMatchIn(normalized)) {
            return PhoneActionResult.Executed(clickOnScreenText("Like", isBengali))
        }
        CLICK_TEXT_REGEX.find(trimmed)?.let { match ->
            val target = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
            if (target.isNotEmpty() && !NON_APP_LAUNCH_KEYWORDS.containsMatchIn(target)) {
                return PhoneActionResult.Executed(clickOnScreenText(target, isBengali))
            }
        }

        // 9a. MFS & Mobile Banking (bKash / Nagad / Rocket / Upay)
        MfsPaymentHelper.parseCommand(trimmed)?.let { mfsCmd ->
            return handleMfsCommand(mfsCmd, isBengali)
        }

        // 9b. Direct Friend Messaging, Autonomous Multi-Person Talk, & Chat Box Typing Automation
        extractChatMessageCommand(trimmed)?.let { chatCmd ->
            return sendChatMessageInApp(chatCmd, isBengali)
        }
        extractTalkToContactsCommand(trimmed)?.let { talkCmd ->
            return prepareTalkToContacts(talkCmd, isBengali)
        }
        extractDirectTypeCommand(trimmed)?.let { typeCmd ->
            return PhoneActionResult.Executed(typeTextOnScreen(typeCmd.text, typeCmd.sendAfter, isBengali))
        }

        // 9c. Return back to Bondhu AI app interface
        if (isReturnToBondhuCommand(trimmed)) {
            return PhoneActionResult.Executed(returnToBondhuApp(isBengali))
        }

        // 10. Search / Play on YouTube, TikTok, or Music/Songs ("YouTube e [song] chalao", "gan bajao")
        for (pattern in tiktokSearchPatterns) {
            val match = pattern.find(trimmed) ?: pattern.find(normalized)
            val topic = match?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (topic.isNotEmpty()) {
                val launched = searchOnTikTok(topic)
                return if (launched) {
                    PhoneActionResult.Executed(
                        confirmationMessage = if (isBengali) "টিকটকে '$topic' খুঁজছি।" else "Searching '$topic' on TikTok.",
                        status = ActionExecutionStatus.STARTED,
                        actionTitle = "TikTok Search"
                    )
                } else {
                    PhoneActionResult.Executed(
                        confirmationMessage = if (isBengali) "টিকটক বা ব্রাউজার পাওয়া যায়নি।" else "TikTok or browser not found on this device.",
                        status = ActionExecutionStatus.NOT_FOUND,
                        actionTitle = "TikTok Not Found"
                    )
                }
            }
        }

        extractYouTubeSearchQuery(trimmed)?.let { songTopic ->
            val launched = searchOnYouTube(songTopic)
            return if (launched) {
                PhoneActionResult.Executed(
                    confirmationMessage = if (isBengali) {
                        "ইউটিউবে '$songTopic' খুঁজছি ও চালাচ্ছি।"
                    } else {
                        "Opening YouTube for '$songTopic'."
                    },
                    status = ActionExecutionStatus.STARTED,
                    actionTitle = "YouTube"
                )
            } else {
                PhoneActionResult.Executed(
                    confirmationMessage = if (isBengali) {
                        "'$songTopic' চালানোর জন্য ইউটিউব বা ব্রাউজার পাওয়া যায়নি।"
                    } else {
                        "Song or YouTube player not found on this device."
                    },
                    status = ActionExecutionStatus.NOT_FOUND,
                    actionTitle = "YouTube / Song Not Found"
                )
            }
        }

        extractMusicPlayRequest(trimmed)?.let { musicReq ->
            val launched = playMusicOrSong(musicReq.songQuery)
            val queryLabel = musicReq.songQuery
            return if (launched) {
                val msg = when {
                    queryLabel != null && isBengali -> "'$queryLabel' গানটি চালাচ্ছি।"
                    queryLabel != null -> "Playing or searching '$queryLabel'."
                    isBengali -> "মিউজিক প্লেয়ার / গান চালু করছি।"
                    else -> "Opening music player."
                }
                PhoneActionResult.Executed(
                    confirmationMessage = msg,
                    status = ActionExecutionStatus.STARTED,
                    actionTitle = "Music"
                )
            } else {
                val errMsg = when {
                    queryLabel != null && isBengali -> "'$queryLabel' গানটি চালানোর মতো কোনো মিউজিক অ্যাপ বা ইউটিউব পাওয়া যায়নি।"
                    queryLabel != null -> "Song '$queryLabel' could not be played — no music app or YouTube found."
                    isBengali -> "ফোনে কোনো মিউজিক প্লেয়ার বা ইউটিউব পাওয়া যায়নি।"
                    else -> "No music app or YouTube player found on this device."
                }
                PhoneActionResult.Executed(
                    confirmationMessage = errMsg,
                    status = ActionExecutionStatus.NOT_FOUND,
                    actionTitle = "Music Not Found"
                )
            }
        }

        // 11. Supported Social & Popular Apps (YouTube, TikTok, Facebook, Instagram, WhatsApp, etc.)
        for (spec in SUPPORTED_APPS) {
            if (matchesNaturalAppCommand(normalized, spec.aliases)) {
                val launched = launchAppOrWeb(
                    packages = spec.packages,
                    fallbackUrl = spec.fallbackUrl
                )
                return PhoneActionResult.Executed(
                    confirmationMessage = confirmMessage(launched, isBengali, bnName = spec.bnName, enName = spec.enName),
                    status = if (launched) ActionExecutionStatus.STARTED else ActionExecutionStatus.NOT_FOUND,
                    actionTitle = if (launched) spec.enName else "${spec.enName} Not Found"
                )
            }
        }

        // 12. Camera (skip if user is asking Bondhu what it sees through the camera)
        val isVisualLookQuestion = normalized.contains("কি দেখ") ||
            normalized.contains("কী দেখ") ||
            normalized.contains("ki dekh") ||
            normalized.contains("what do you see") ||
            normalized.contains("what can you see")
        if (!isVisualLookQuestion && matchesNaturalAppCommand(normalized, listOf("camera", "ক্যামেরা"))) {
            val launched = launchCamera()
            return PhoneActionResult.Executed(
                confirmationMessage = if (launched) {
                    if (isBengali) "অবশ্যই! আমি এখনই ক্যামেরা খুলে দিচ্ছি।"
                    else "Sure! Opening your Camera right now."
                } else {
                    if (isBengali) "দুঃখিত বন্ধু, এই ডিভাইসে ক্যামেরা অ্যাপ পাওয়া যায়নি।"
                    else "Camera app not found on this device."
                },
                status = if (launched) ActionExecutionStatus.STARTED else ActionExecutionStatus.NOT_FOUND,
                actionTitle = if (launched) "Camera" else "Camera Not Found"
            )
        }

        // 13. Calculator
        if (matchesNaturalAppCommand(normalized, listOf("calculator", "ক্যালকুলেটর"))) {
            val launched = launchCalculator()
            return PhoneActionResult.Executed(
                confirmationMessage = confirmMessage(launched, isBengali, bnName = "ক্যালকুলেটর", enName = "Calculator"),
                status = if (launched) ActionExecutionStatus.STARTED else ActionExecutionStatus.NOT_FOUND,
                actionTitle = if (launched) "Calculator" else "Calculator Not Found"
            )
        }

        // 14. Device Settings
        if (matchesNaturalAppCommand(normalized, listOf("phone settings", "device settings", "settings", "ফোনের সেটিংস", "সেটিংস"))) {
            val launched = safeStartActivity(
                Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            )
            return PhoneActionResult.Executed(
                confirmationMessage = confirmMessage(launched, isBengali, bnName = "ফোনের সেটিংস", enName = "Device Settings"),
                status = if (launched) ActionExecutionStatus.STARTED else ActionExecutionStatus.NOT_FOUND,
                actionTitle = if (launched) "Settings" else "Settings Not Found"
            )
        }

        // 15. Dynamic Installed App Launcher ("open [app name]", "[app] kholo", "[app] খুলে দাও")
        extractAppOpenTarget(trimmed)?.let { appQuery ->
            val matchedApp = launchInstalledAppByQuery(appQuery)
            return if (matchedApp != null) {
                PhoneActionResult.Executed(
                    confirmationMessage = if (isBengali) "$matchedApp খুলছি।" else "Opening $matchedApp.",
                    status = ActionExecutionStatus.STARTED,
                    actionTitle = matchedApp
                )
            } else {
                PhoneActionResult.Executed(
                    confirmationMessage = if (isBengali) {
                        "'$appQuery' অ্যাপটি ফোনে পাওয়া যায়নি।"
                    } else {
                        "App '$appQuery' was not found on this device."
                    },
                    status = ActionExecutionStatus.NOT_FOUND,
                    actionTitle = "App Not Found"
                )
            }
        }

        return PhoneActionResult.NotMatched
    }

    fun executeAiActionTag(tagName: String, argument: String?, isBengali: Boolean): String? {
        val cleanTag = tagName.trim().uppercase(Locale.US)
        val arg = argument?.trim().orEmpty()
        return when (cleanTag) {
            "ENABLE_LOCATION" -> toggleLocationSetting(turnOn = true, isBengali = isBengali)
            "DISABLE_LOCATION" -> toggleLocationSetting(turnOn = false, isBengali = isBengali)
            "SET_MAP_LOCATION" -> if (arg.isNotEmpty()) setGoogleMapLocation(arg, isBengali) else null
            "OPEN_LOCATION_SETTINGS" -> {
                safeStartActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                if (isBengali) "লোকেশন সেটিংস খুলে দিয়েছি।" else "Opened Location settings."
            }
            "OPEN_WIFI_SETTINGS" -> openOrToggleWifi(desiredOn = null, isBengali = isBengali)
            "OPEN_BLUETOOTH_SETTINGS" -> openOrToggleBluetooth(desiredOn = null, isBengali = isBengali)
            "OPEN_DISPLAY_SETTINGS" -> {
                safeStartActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                if (isBengali) "ডিসপ্লে সেটিংস খুলে দিয়েছি।" else "Opened Display settings."
            }
            "OPEN_PHONE_SETTINGS" -> {
                safeStartActivity(Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                if (isBengali) "ফোনের সেটিংস খুলে দিয়েছি।" else "Opened device settings."
            }
            "TORCH_ON" -> setTorch(turnOn = true, isBengali = isBengali)
            "TORCH_OFF" -> setTorch(turnOn = false, isBengali = isBengali)
            "VOLUME_UP" -> adjustVolume(AudioManager.ADJUST_RAISE, isBengali)
            "VOLUME_DOWN" -> adjustVolume(AudioManager.ADJUST_LOWER, isBengali)
            "VOLUME_MUTE" -> adjustVolume(AudioManager.ADJUST_MUTE, isBengali)
            "OPEN_APP" -> if (arg.isNotEmpty()) {
                val res = tryHandleCommand("open $arg")
                (res as? PhoneActionResult.Executed)?.confirmationMessage
            } else null
            "SEARCH_YOUTUBE" -> if (arg.isNotEmpty()) {
                val ok = searchOnYouTube(arg)
                if (ok) {
                    if (isBengali) "ইউটিউবে '$arg' খুঁজছি ও চালাচ্ছি।" else "Opening YouTube for '$arg'."
                } else {
                    if (isBengali) "'$arg' চালানোর জন্য ইউটিউব বা ব্রাউজার পাওয়া যায়নি।" else "YouTube or browser not found."
                }
            } else null
            "PLAY_MUSIC" -> {
                val songArg = arg.takeIf { it.isNotEmpty() }
                val ok = playMusicOrSong(songArg)
                if (ok) {
                    if (songArg != null) {
                        if (isBengali) "'$songArg' গানটি চালাচ্ছি।" else "Playing or searching '$songArg'."
                    } else {
                        if (isBengali) "মিউজিক প্লেয়ার / গান চালু করছি।" else "Opening music player."
                    }
                } else {
                    if (isBengali) "ফোনে কোনো মিউজিক প্লেয়ার বা ইউটিউব পাওয়া যায়নি।" else "No music app or YouTube found."
                }
            }
            "GLOBAL_HOME" -> performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_HOME, "হোম স্ক্রিন", "Home screen", isBengali)
            "GLOBAL_BACK" -> performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_BACK, "ব্যাক", "Back", isBengali)
            "OPEN_NOTIFICATIONS" -> performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "নোটিফিকেশন", "Notifications", isBengali)
            "OPEN_QUICK_SETTINGS" -> performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "কুইক সেটিংস", "Quick settings", isBengali)
            "TAKE_SCREENSHOT" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                performGlobalOrExplain(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "স্ক্রিনশট", "Screenshot", isBengali)
            } else null
            "CLICK_TEXT" -> if (arg.isNotEmpty()) clickOnScreenText(arg, isBengali) else null
            "SCROLL_DOWN" -> scrollScreen(forward = true, isBengali = isBengali)
            "SCROLL_UP" -> scrollScreen(forward = false, isBengali = isBengali)
            "TYPE_TEXT" -> if (arg.isNotEmpty()) typeTextOnScreen(arg, sendAfter = false, isBengali = isBengali) else null
            "TYPE_AND_SEND" -> if (arg.isNotEmpty()) typeTextOnScreen(arg, sendAfter = true, isBengali = isBengali) else null
            "SEND_CHAT_MESSAGE" -> {
                val parts = arg.split("|").map { it.trim() }
                if (parts.size >= 3 && parts[1].isNotEmpty() && parts[2].isNotEmpty()) {
                    val targetApp = MessagingAppTarget.fromAlias(parts[0]) ?: MessagingAppTarget.WHATSAPP
                    sendChatMessageInApp(
                        ChatMessageCommand(app = targetApp, friendName = parts[1], messageText = parts[2]),
                        isBengali = isBengali
                    ).confirmationMessage
                } else {
                    null
                }
            }
            "RETURN_TO_BONDHU" -> returnToBondhuApp(isBengali)
            else -> null
        }
    }

    fun startFiverrAutoFill(
        pack: com.example.ai.FiverrAutoFillPack,
        isBengali: Boolean
    ): PhoneActionResult.Executed {
        com.example.ai.FiverrAutoFillSessionStore.update(pack)
        val initialClipboardText = if (pack.isGigPack && !pack.title.isNullOrBlank()) {
            pack.title
        } else {
            pack.primaryPasteText
        }
        runCatching {
            val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Bondhu Fiverr Content", initialClipboardText))
        }

        if (!isAccessibilityEnabled()) {
            openAccessibilitySettings()
            val msg = if (isBengali) {
                "ফাইভারের ভেতরে নিজে থেকে টাইপ করতে একবার 'Bondhu AI' Accessibility চালু করুন (Settings খুলে দিয়েছি — Downloaded/Installed Apps থেকে Bondhu AI অন করুন)। আর আপনার লেখাটি ক্লিপবোর্ডে কপি করে রেখেছি!"
            } else {
                "Please enable Bondhu AI in Accessibility Settings (opened for you) so I can auto-type directly inside Fiverr. I also copied your text to the clipboard!"
            }
            return PhoneActionResult.Executed(
                confirmationMessage = msg,
                status = ActionExecutionStatus.PERMISSION_NEEDED,
                actionTitle = "Accessibility প্রয়োজন"
            )
        }

        val launched = if (pack.isGigPack) {
            // Fiverr's native Android app does not allow creating full new Gigs; launch Fiverr's Create Gig page in Chrome/browser!
            val chromeCreateGig = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.fiverr.com/manage_gigs/new")
            ).apply {
                setPackage("com.android.chrome")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openedChrome = chromeCreateGig.resolveActivity(appContext.packageManager) != null &&
                safeStartActivity(chromeCreateGig)
            if (openedChrome) {
                true
            } else {
                launchAppOrWeb(
                    packages = emptyList(),
                    fallbackUrl = "https://www.fiverr.com/manage_gigs/new"
                )
            }
        } else {
            launchAppOrWeb(
                packages = listOf("com.fiverr.fiverr"),
                fallbackUrl = "https://www.fiverr.com/inbox"
            )
        }

        if (!launched) {
            return PhoneActionResult.Executed(
                confirmationMessage = if (isBengali) {
                    "ফাইভার বা ব্রাউজার খোলা যায়নি, তবে লেখাটি ক্লিপবোর্ডে কপি করা হয়েছে।"
                } else {
                    "Could not open Fiverr or browser, though the text is copied to your clipboard."
                },
                status = ActionExecutionStatus.NOT_FOUND,
                actionTitle = "Fiverr Not Found"
            )
        }

        AccessibilityAutomationBridge.enqueue(
            AutomationTask.AutoFillFiverr(
                title = pack.title,
                titleWithoutIWill = pack.titleWithoutIWill,
                tags = pack.tags,
                description = pack.description,
                fallbackMessage = pack.primaryPasteText,
                isGigPack = pack.isGigPack
            )
        )
        return PhoneActionResult.Executed(
            confirmationMessage = if (isBengali) {
                if (pack.isGigPack) {
                    "ক্রোমে ফাইভার Create Gig পেজ খুলছি ও টাইটেল, ট্যাগ, ডেসক্রিপশন অটো-ফিল করছি! (পেজে গিয়ে বাটন ট্যাপ করলে পরের ফিল্ডগুলোও বসবে)"
                } else {
                    "ফাইভার খুলছি ও ক্লায়েন্ট রিপ্লাই ইনপুট বক্সে নিজেই বসিয়ে দিচ্ছি!"
                }
            } else {
                "Opening Fiverr and auto-filling your content right into the input fields (also copied to clipboard)!"
            },
            status = ActionExecutionStatus.STARTED,
            actionTitle = "Fiverr Auto-Fill"
        )
    }

    private fun setGoogleMapLocation(destination: String, isBengali: Boolean): String {
        val encoded = Uri.encode(destination)
        val mapsSearchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedMaps = if (mapsSearchIntent.resolveActivity(appContext.packageManager) != null) {
            safeStartActivity(mapsSearchIntent)
        } else {
            val genericGeo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (genericGeo.resolveActivity(appContext.packageManager) != null && safeStartActivity(genericGeo)) {
                true
            } else {
                safeStartActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                )
            }
        }
        return if (launchedMaps) {
            if (isBengali) "ঠিক আছে, আমি গুগল ম্যাপে $destination লোকেশনটি সেট করে দিচ্ছি।"
            else "Setting $destination on Google Maps for you right now."
        } else {
            if (isBengali) "দুঃখিত, এই ডিভাইসে গুগল ম্যাপ বা ব্রাউজার খোলা যায়নি।"
            else "Sorry, I couldn't open Google Maps on this device."
        }
    }

    private fun toggleLocationSetting(turnOn: Boolean, isBengali: Boolean): String {
        val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val isCurrentlyEnabled = locationManager?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false
        if (isCurrentlyEnabled == turnOn) {
            return if (isBengali) {
                if (turnOn) "আপনার ফোনের গুগল লোকেশন আগে থেকেই চালু আছে।"
                else "আপনার ফোনের লোকেশন আগে থেকেই বন্ধ আছে।"
            } else {
                if (turnOn) "Your phone's Google Location is already turned on."
                else "Your phone's Location is already turned off."
            }
        }

        val opened = safeStartActivity(
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        if (!opened) {
            return if (isBengali) "দুঃখিত, লোকেশন সেটিংস খোলা যায়নি।"
            else "Sorry, I couldn't open Location settings."
        }

        val queued = if (isAccessibilityEnabled()) {
            AccessibilityAutomationBridge.enqueue(
                AutomationTask.ToggleSwitchSetting(
                    keywords = listOf("use location", "location", "access to my location", "লোকেশন"),
                    desiredOn = turnOn,
                    returnBackAfter = true
                )
            )
        } else {
            false
        }

        return if (queued) {
            if (isBengali) {
                if (turnOn) "লোকেশন চালু করছি।" else "লোকেশন বন্ধ করছি।"
            } else {
                if (turnOn) "Turning Location on." else "Turning Location off."
            }
        } else {
            if (isBengali) "লোকেশন সেটিংস খুলেছি।" else "Opened Location settings."
        }
    }

    @Suppress("MissingPermission")
    private fun handleCurrentLocationQuery(isBengali: Boolean): PhoneActionResult {
        val hasFine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            return PhoneActionResult.Executed(
                confirmationMessage = if (isBengali) {
                    "আপনার বর্তমান লোকেশন জানতে লোকেশন পারমিশন প্রয়োজন। আমি পারমিশন চাইছি।"
                } else {
                    "I need Location permission to check your current location."
                },
                requiresLocationPermission = true
            )
        }

        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null || !LocationManagerCompat.isLocationEnabled(lm)) {
            return PhoneActionResult.Executed(toggleLocationSetting(turnOn = true, isBengali = isBengali))
        }

        val providers = lm.getProviders(true)
        var bestLocation: Location? = null
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (bestLocation == null || loc.accuracy < bestLocation.accuracy) {
                bestLocation = loc
            }
        }

        if (bestLocation == null) {
            return PhoneActionResult.Executed(
                if (isBengali) "লোকেশন চালু আছে, কিন্তু এই মুহূর্তে জিপিএস সিগন্যাল পাওয়া যায়নি। গুগল ম্যাপ খুলে দেখতে পারেন।"
                else "Location is on, but a fresh GPS fix isn't available yet."
            )
        }

        val addressText = runCatching {
            @Suppress("DEPRECATION")
            val addresses = Geocoder(appContext, Locale.getDefault())
                .getFromLocation(bestLocation.latitude, bestLocation.longitude, 1)
            val first = addresses?.firstOrNull()
            listOfNotNull(first?.subLocality, first?.locality, first?.adminArea, first?.countryName)
                .distinct()
                .joinToString(", ")
        }.getOrDefault("")

        val msg = if (addressText.isNotBlank()) {
            if (isBengali) "আপনার বর্তমান লোকেশন হলো $addressText।"
            else "Your current location is $addressText."
        } else {
            val lat = String.format(Locale.US, "%.4f", bestLocation.latitude)
            val lng = String.format(Locale.US, "%.4f", bestLocation.longitude)
            if (isBengali) "আপনার বর্তমান লোকেশন অক্ষাংশ $lat এবং দ্রাঘিমাংশ $lng।"
            else "Your current coordinates are $lat, $lng."
        }
        return PhoneActionResult.Executed(msg)
    }

    private fun openOrToggleWifi(desiredOn: Boolean?, isBengali: Boolean): String {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        val opened = safeStartActivity(intent)
        if (!opened) {
            return if (isBengali) "দুঃখিত, ওয়াইফাই সেটিংস খোলা যায়নি।" else "Sorry, couldn't open Wi-Fi settings."
        }
        if (desiredOn != null && isAccessibilityEnabled()) {
            AccessibilityAutomationBridge.enqueue(
                AutomationTask.ToggleSwitchSetting(
                    keywords = listOf("wi-fi", "wifi", "ওয়াই-ফাই", "ওয়াইফাই"),
                    desiredOn = desiredOn,
                    returnBackAfter = true
                )
            )
            return if (isBengali) "ওয়াইফাই সেট করছি।" else "Updating Wi-Fi."
        }
        return if (isBengali) "ওয়াইফাই প্যানেল খুলেছি।" else "Opened Wi-Fi."
    }

    private fun openOrToggleBluetooth(desiredOn: Boolean?, isBengali: Boolean): String {
        val opened = safeStartActivity(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        )
        if (!opened) {
            return if (isBengali) "ব্লুটুথ খোলা যায়নি।" else "Couldn't open Bluetooth."
        }
        if (desiredOn != null && isAccessibilityEnabled()) {
            AccessibilityAutomationBridge.enqueue(
                AutomationTask.ToggleSwitchSetting(
                    keywords = listOf("bluetooth", "use bluetooth", "ব্লুটুথ"),
                    desiredOn = desiredOn,
                    returnBackAfter = true
                )
            )
            return if (isBengali) "ব্লুটুথ সেট করছি।" else "Updating Bluetooth."
        }
        return if (isBengali) "ব্লুটুথ সেটিংস খুলেছি।" else "Opened Bluetooth."
    }

    private fun setTorch(turnOn: Boolean, isBengali: Boolean): String {
        val ok = runCatching {
            val camManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList.firstOrNull { id ->
                val chars = camManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: camManager.cameraIdList.firstOrNull { id ->
                camManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return@runCatching false

            camManager.setTorchMode(cameraId, turnOn)
            true
        }.getOrDefault(false)

        return if (ok) {
            if (isBengali) {
                if (turnOn) "ফ্ল্যাশলাইট জ্বালিয়ে দিয়েছি।" else "ফ্ল্যাশলাইট বন্ধ করে দিয়েছি।"
            } else {
                if (turnOn) "Turned on the flashlight." else "Turned off the flashlight."
            }
        } else {
            if (isBengali) "দুঃখিত, এই ফোনের ফ্ল্যাশলাইট নিয়ন্ত্রণ করা যায়নি।"
            else "Sorry, I couldn't control the flashlight on this device."
        }
    }

    private fun adjustVolume(direction: Int, isBengali: Boolean): String {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return if (isBengali) "ভলিউম পরিবর্তন করা যায়নি।" else "Couldn't change volume."
        runCatching {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
        }
        return when (direction) {
            AudioManager.ADJUST_RAISE -> if (isBengali) "মিডিয়া ভলিউম বাড়িয়ে দিয়েছি।" else "Increased volume."
            AudioManager.ADJUST_LOWER -> if (isBengali) "মিডিয়া ভলিউম কমিয়ে দিয়েছি।" else "Decreased volume."
            AudioManager.ADJUST_MUTE -> if (isBengali) "সাউন্ড মিউট করে দিয়েছি।" else "Muted audio."
            else -> if (isBengali) "ভলিউম আপডেট করেছি।" else "Updated volume."
        }
    }

    private fun setAlarm(hour: Int, minute: Int, isBengali: Boolean): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = safeStartActivity(intent)
        val formattedTime = String.format(Locale.US, "%02d:%02d", hour, minute)
        return if (ok) {
            if (isBengali) "ঠিক আছে, $formattedTime সময়ের জন্য অ্যালার্ম সেট করে দিয়েছি।"
            else "Alarm set for $formattedTime."
        } else {
            if (isBengali) "দুঃখিত, এই ফোনে অ্যালার্ম সেট করা যায়নি।"
            else "Sorry, I couldn't set an alarm on this device."
        }
    }

    private fun setTimer(seconds: Int, isBengali: Boolean): String {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = safeStartActivity(intent)
        return if (ok) {
            if (isBengali) "ঠিক আছে, $seconds সেকেন্ডের টাইমার চালু করে দিয়েছি।"
            else "Timer started for $seconds seconds."
        } else {
            if (isBengali) "দুঃখিত, এই ফোনে টাইমার চালু করা যায়নি।"
            else "Sorry, I couldn't start a timer on this device."
        }
    }

    private fun performGlobalOrExplain(
        action: Int,
        bnActionName: String,
        enActionName: String,
        isBengali: Boolean
    ): String {
        if (!isAccessibilityEnabled()) {
            return if (isBengali) "হাত ছাড়াই $bnActionName করতে Accessibility চালু করুন।"
            else "Enable Accessibility for $enActionName."
        }
        val queued = AccessibilityAutomationBridge.enqueue(AutomationTask.PerformGlobal(action))
        return if (queued) {
            if (isBengali) "$bnActionName করেছি।" else "$enActionName."
        } else {
            if (isBengali) "$bnActionName করা যায়নি।" else "Couldn't do $enActionName."
        }
    }

    private fun scrollScreen(forward: Boolean, isBengali: Boolean): String {
        if (!isAccessibilityEnabled()) {
            return if (isBengali) "স্ক্রল করতে Accessibility চালু করুন।" else "Enable Accessibility to scroll."
        }
        val queued = AccessibilityAutomationBridge.enqueue(AutomationTask.ScrollScreen(forward))
        return if (queued) {
            if (isBengali) {
                if (forward) "নিচে গেলাম।" else "উপরে গেলাম।"
            } else {
                if (forward) "Next." else "Previous."
            }
        } else {
            if (isBengali) "স্ক্রল করা যায়নি।" else "Couldn't scroll."
        }
    }

    private fun clickOnScreenText(target: String, isBengali: Boolean): String {
        if (!isAccessibilityEnabled()) {
            return if (isBengali) "ক্লিক করতে Accessibility চালু করুন।" else "Enable Accessibility to tap."
        }
        val queued = AccessibilityAutomationBridge.enqueue(AutomationTask.ClickText(target))
        return if (queued) {
            if (isBengali) "$target ক্লিক করছি।" else "Tapping $target."
        } else {
            if (isBengali) "$target পাইনি।" else "Couldn't find $target."
        }
    }

    private fun typeTextOnScreen(text: String, sendAfter: Boolean, isBengali: Boolean): String {
        if (!isAccessibilityEnabled()) {
            return if (isBengali) "অটো টাইপ করতে Accessibility চালু করুন।" else "Enable Accessibility to type."
        }
        val queued = AccessibilityAutomationBridge.enqueue(
            AutomationTask.TypeText(text = text, sendAfter = sendAfter)
        )
        return if (queued) {
            if (isBengali) {
                if (sendAfter) "মেসেজ পাঠাচ্ছি।" else "টাইপ করছি।"
            } else {
                if (sendAfter) "Sending." else "Typing."
            }
        } else {
            if (isBengali) "টেক্সট বক্স পাইনি।" else "No text box found."
        }
    }

    private fun handleMfsCommand(
        cmd: ParsedMfsCommand,
        isBengali: Boolean
    ): PhoneActionResult {
        if (cmd.isUssdOnly) {
            val dialed = MfsPaymentHelper.dialUssd(appContext, cmd.provider.ussdCode)
            val msg = if (dialed) {
                if (isBengali) "${cmd.provider.bnName} USSD (${cmd.provider.ussdCode}) ডায়ালার খুলেছি।"
                else "Opened dialer for ${cmd.provider.displayName} USSD (${cmd.provider.ussdCode})."
            } else {
                if (isBengali) "ডায়ালার খোলা যায়নি।" else "Couldn't open dialer."
            }
            return PhoneActionResult.Executed(msg)
        }

        if (cmd.isOpenOnly) {
            val opened = launchAppOrWeb(
                packages = cmd.provider.packages,
                fallbackUrl = "https://www.google.com/search?q=${Uri.encode(cmd.provider.displayName)}"
            )
            return PhoneActionResult.Executed(
                confirmMessage(opened, isBengali, bnName = cmd.provider.bnName, enName = cmd.provider.displayName)
            )
        }

        val resolvedContact = if (cmd.phoneNumber == null && cmd.recipientQuery.isNotBlank()) {
            contactLookup.findBestContact(cmd.recipientQuery)
        } else {
            null
        }
        val finalPhone = cmd.phoneNumber ?: resolvedContact?.rawPhone
        val finalRecipient = resolvedContact?.displayName
            ?: cmd.recipientQuery.ifBlank { finalPhone ?: cmd.provider.bnName }
        val needsContacts = cmd.phoneNumber == null &&
            resolvedContact == null &&
            cmd.recipientQuery.isNotBlank() &&
            !contactLookup.hasReadContactsPermission()

        val payment = PendingMfsPayment(
            provider = cmd.provider,
            recipientDisplay = finalRecipient,
            phoneNumber = finalPhone,
            amount = cmd.amount
        )
        val amountStr = if (cmd.amount > 0.0) {
            com.example.ai.OfflineMathParser.formatNumber(cmd.amount)
        } else {
            ""
        }
        val msg = if (isBengali) {
            buildString {
                append("${cmd.provider.bnName}-এ $finalRecipient-কে")
                if (amountStr.isNotEmpty()) append(" $amountStr টাকা")
                append(" পাঠানোর কার্ড তৈরি করেছি। নিরাপত্তার জন্য PIN দিয়ে নিশ্চিত করুন।")
            }
        } else {
            buildString {
                append("Prepared ${cmd.provider.displayName} payment to $finalRecipient")
                if (amountStr.isNotEmpty()) append(" for $amountStr BDT")
                append(". Confirm below to open the app and enter your PIN.")
            }
        }
        return PhoneActionResult.MfsPaymentPrepared(
            payment = payment,
            confirmationMessage = msg,
            requiresContactsPermission = needsContacts
        )
    }

    private fun sendChatMessageInApp(
        command: ChatMessageCommand,
        isBengali: Boolean
    ): PhoneActionResult.Executed {
        // Tier 1: Silent background reply via Notification RemoteInput (NO Accessibility needed!)
        val preferredPkgs = if (command.appExplicitlySpecified) command.app.packages.toSet() else null
        val cachedNotif = IncomingMessageHub.findRecentFriend(command.friendName, preferredPkgs)
        if (cachedNotif != null && IncomingMessageHub.sendReply(appContext, cachedNotif, command.messageText)) {
            val replyConfirm = if (isBengali) {
                "${cachedNotif.senderName}-কে ${cachedNotif.appLabel}-এ পাঠিয়েছি।"
            } else {
                "Replied to ${cachedNotif.senderName} on ${cachedNotif.appLabel}."
            }
            return PhoneActionResult.Executed(replyConfirm)
        }

        // Tier 2: Resolve saved Contact name & number automatically (Bengali -> English matching)
        val contact = contactLookup.findBestContact(command.friendName)
        val resolvedName = contact?.displayName ?: command.friendName

        val pm = appContext.packageManager
        val installedPackage = command.app.packages.firstOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg) != null
        }

        // Fast WhatsApp Deep-Link path: directly opens the exact friend's chat with pre-filled text!
        // When Accessibility IS enabled, SendFromDeepLink auto-clicks Send and returns to Bondhu AI!
        if (command.app == MessagingAppTarget.WHATSAPP && contact != null && installedPackage != null) {
            val waUri = Uri.parse(
                "https://wa.me/${contact.whatsappDigits}?text=${Uri.encode(command.messageText)}"
            )
            val opened = safeStartActivity(
                Intent(Intent.ACTION_VIEW, waUri).apply {
                    setPackage(installedPackage)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            if (opened) {
                if (isAccessibilityEnabled()) {
                    val queued = AccessibilityAutomationBridge.enqueue(
                        AutomationTask.SendFromDeepLink(
                            targetPackages = command.app.packages.toSet(),
                            friendName = resolvedName,
                            messageText = command.messageText
                        )
                    )
                    if (queued) {
                        return PhoneActionResult.Executed(
                            if (isBengali) "$resolvedName-কে মেসেজ পাঠাচ্ছি।" else "Messaging $resolvedName."
                        )
                    }
                }
                return PhoneActionResult.Executed(
                    if (isBengali) "$resolvedName-এর চ্যাট খুলেছি।" else "Opened chat with $resolvedName."
                )
            }
        }

        if (!isAccessibilityEnabled() && command.app == MessagingAppTarget.MESSAGES && contact != null) {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${contact.rawPhone}")).apply {
                putExtra("sms_body", command.messageText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (safeStartActivity(smsIntent)) {
                return PhoneActionResult.Executed(
                    if (isBengali) "$resolvedName-এর মেসেজ খুলেছি।" else "Opened SMS for $resolvedName."
                )
            }
        }

        if (installedPackage == null) {
            return PhoneActionResult.Executed(
                if (isBengali) "${command.app.bnName} ইনস্টল নেই।" else "${command.app.enName} is not installed."
            )
        }

        val launchIntent = pm.getLaunchIntentForPackage(installedPackage)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = launchIntent != null && safeStartActivity(launchIntent)
        if (!launched) {
            return PhoneActionResult.Executed(
                if (isBengali) "${command.app.bnName} খোলা যায়নি।" else "Couldn't open ${command.app.enName}."
            )
        }

        if (isAccessibilityEnabled()) {
            val queued = AccessibilityAutomationBridge.enqueue(
                AutomationTask.SendChatMessage(
                    targetPackages = command.app.packages.toSet(),
                    friendName = resolvedName,
                    messageText = command.messageText
                )
            )
            if (queued) {
                return PhoneActionResult.Executed(
                    if (isBengali) "$resolvedName-কে মেসেজ পাঠাচ্ছি।" else "Messaging $resolvedName."
                )
            }
        }

        val needsContacts = !contactLookup.hasReadContactsPermission() && contact == null
        return PhoneActionResult.Executed(
            confirmationMessage = if (isBengali) {
                "${command.app.bnName} খুলেছি।"
            } else {
                "Opened ${command.app.enName}."
            },
            requiresContactsPermission = needsContacts
        )
    }

    fun prepareTalkToContacts(
        command: TalkToContactsCommand,
        isBengali: Boolean
    ): PhoneActionResult.TalkToContactsPrepared {
        val pm = appContext.packageManager
        val installedPackage = command.app.packages.firstOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg) != null
        }

        val resolvedPairs = command.contactNames.map { rawName ->
            val contact = contactLookup.findBestContact(rawName)
            Triple(rawName, contact?.displayName ?: rawName, contact)
        }
        val resolvedNames = resolvedPairs.map { it.second }.distinctBy { it.lowercase(Locale.getDefault()) }
        val namesJoined = resolvedNames.joinToString(", ")

        if (installedPackage == null) {
            return PhoneActionResult.TalkToContactsPrepared(
                app = command.app,
                resolvedContactNames = resolvedNames,
                confirmationMessage = if (isBengali) {
                    "${command.app.bnName} অ্যাপটি ফোনে ইনস্টল করা নেই, তবে $namesJoined-কে অটো-কথোপকথন লিস্টে যোগ করেছি।"
                } else {
                    "${command.app.enName} is not installed on this phone, but I added $namesJoined to Smart Auto-Chat."
                },
                automationQueued = false,
                requiresNotificationAccess = !isNotificationAccessEnabled()
            )
        }

        val accessibilityOn = isAccessibilityEnabled()
        val tasks = resolvedPairs.mapIndexed { index, (rawName, resolvedName, contact) ->
            val isLast = index == resolvedPairs.lastIndex
            val greeting = if (isBengali) {
                "আসসালামু আলাইকুম $resolvedName, কেমন আছো? আমি রোহানের পক্ষ থেকে কথা বলছি।"
            } else {
                "Assalamu Alaikum $resolvedName, kemon acho? Ami Rohan er pokkho theke kotha bolchi."
            }
            IncomingMessageHub.recordOutgoingContext(resolvedName, greeting)
            if (!rawName.equals(resolvedName, ignoreCase = true)) {
                IncomingMessageHub.recordOutgoingContext(rawName, greeting)
            }

            if (command.app == MessagingAppTarget.WHATSAPP && contact != null) {
                AutomationTask.SendFromDeepLink(
                    targetPackages = command.app.packages.toSet(),
                    friendName = resolvedName,
                    messageText = greeting,
                    returnBackAfter = isLast,
                    beforeActivateAction = {
                        val waUri = Uri.parse(
                            "https://wa.me/${contact.whatsappDigits}?text=${Uri.encode(greeting)}"
                        )
                        safeStartActivity(
                            Intent(Intent.ACTION_VIEW, waUri).apply {
                                setPackage(installedPackage)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                )
            } else {
                AutomationTask.SendChatMessage(
                    targetPackages = command.app.packages.toSet(),
                    friendName = resolvedName,
                    messageText = greeting,
                    returnBackAfter = isLast,
                    beforeActivateAction = if (index == 0) {
                        {
                            pm.getLaunchIntentForPackage(installedPackage)?.apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }?.let { safeStartActivity(it) }
                        }
                    } else {
                        null
                    }
                )
            }
        }

        val queued = if (accessibilityOn) {
            AccessibilityAutomationBridge.enqueueBatch(tasks, clearExisting = true)
        } else {
            pm.getLaunchIntentForPackage(installedPackage)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }?.let { safeStartActivity(it) }
            false
        }

        val missingContactsCount = resolvedPairs.count { it.third == null }
        val needsContactsPerm = !contactLookup.hasReadContactsPermission() && missingContactsCount > 0
        val notifOn = isNotificationAccessEnabled()

        val msg = if (isBengali) {
            buildString {
                if (queued) {
                    append("${command.app.bnName}-এ গিয়ে $namesJoined-এর সাথে কথা শুরু করছি। ")
                } else {
                    append("${command.app.bnName} খুলেছি ও $namesJoined-কে স্মার্ট কথা বলার তালিকায় যোগ করেছি। ")
                    append("নিজে থেকে সার্চ করে মেসেজ পাঠাতে Settings থেকে Accessibility চালু করুন। ")
                }
                append("তারা রিপ্লাই দিলে আমি নিজেই AI দিয়ে জবাব দেব")
                if (!notifOn) {
                    append(" (রিয়েল-টাইম জবাবের জন্য একবার Notification Access দিন)")
                }
                append("।")
            }
        } else {
            buildString {
                if (queued) {
                    append("Starting conversations with $namesJoined on ${command.app.enName}. ")
                } else {
                    append("Opened ${command.app.enName} and added $namesJoined to Smart Auto-Chat. Enable Accessibility for hands-free sending. ")
                }
                append("I will reply automatically when they message back")
                if (!notifOn) {
                    append(" (grant Notification Access once for automatic replies)")
                }
                append(".")
            }
        }

        return PhoneActionResult.TalkToContactsPrepared(
            app = command.app,
            resolvedContactNames = resolvedNames,
            confirmationMessage = msg,
            automationQueued = queued,
            requiresContactsPermission = needsContactsPerm,
            requiresAccessibility = !accessibilityOn,
            requiresNotificationAccess = !notifOn
        )
    }

    private fun returnToBondhuApp(isBengali: Boolean): String {
        val broughtViaAccessibility = if (isAccessibilityEnabled()) {
            AccessibilityAutomationBridge.enqueue(AutomationTask.ReturnToBondhuApp())
        } else {
            false
        }
        val launchedDirectly = if (!broughtViaAccessibility) {
            val intent = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)?.apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            intent != null && safeStartActivity(intent)
        } else {
            true
        }
        return if (launchedDirectly) {
            if (isBengali) "Bondhu AI-তে ফিরে আসছি।" else "Returning to Bondhu AI."
        } else {
            if (isBengali) "অ্যাপে ফেরা যায়নি।" else "Couldn't return to Bondhu AI."
        }
    }

    private fun confirmMessage(
        launched: Boolean,
        isBengali: Boolean,
        bnName: String,
        enName: String
    ): String = if (launched) {
        if (isBengali) "$bnName খুলছি।" else "Opening $enName."
    } else {
        if (isBengali) "$bnName অ্যাপটি ফোনে পাওয়া যায়নি।" else "$enName not found on this device."
    }

    private fun launchInstalledAppByQuery(query: String): String? {
        val pm = appContext.packageManager
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return null
        val lowerQuery = cleanQuery.lowercase(Locale.getDefault())
        val compactQuery = lowerQuery.replace(Regex("[\\s._-]+"), "")

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = runCatching { pm.queryIntentActivities(launcherIntent, 0) }.getOrNull().orEmpty()
        if (activities.isEmpty()) return null

        var bestPackage: String? = null
        var bestLabel: String? = null
        var bestScore = 0

        for (resolveInfo in activities) {
            val pkg = resolveInfo.activityInfo?.packageName ?: continue
            if (pkg == appContext.packageName) continue
            val label = runCatching { resolveInfo.loadLabel(pm)?.toString() }.getOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: pkg.substringAfterLast('.')
            val lowerLabel = label.lowercase(Locale.getDefault())
            val compactLabel = lowerLabel.replace(Regex("[\\s._-]+"), "")
            val pkgTail = pkg.substringAfterLast('.').lowercase(Locale.getDefault())

            val score = when {
                lowerLabel == lowerQuery || compactLabel == compactQuery -> 100
                lowerLabel.startsWith("$lowerQuery ") || lowerLabel.startsWith(lowerQuery) -> 92
                pkgTail == compactQuery -> 88
                lowerLabel.contains(lowerQuery) -> 80
                else -> FriendNameMatcher.scoreMatch(label, cleanQuery)
            }

            if (score > bestScore) {
                bestScore = score
                bestPackage = pkg
                bestLabel = label
            }
        }

        if (bestScore < 65 || bestPackage == null) return null
        val launchIntent = pm.getLaunchIntentForPackage(bestPackage)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return null
        return if (safeStartActivity(launchIntent)) bestLabel else null
    }

    private fun searchOnTikTok(topic: String): Boolean {
        val pm = appContext.packageManager
        val pkg = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
            .firstOrNull { pm.getLaunchIntentForPackage(it) != null }
        val encoded = Uri.encode(topic)
        if (pkg != null) {
            val deepLink = Intent(Intent.ACTION_VIEW, Uri.parse("snssdk1233://search?keyword=$encoded")).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (deepLink.resolveActivity(pm) != null && safeStartActivity(deepLink)) {
                return true
            }
            val launch = pm.getLaunchIntentForPackage(pkg)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            if (launch != null && safeStartActivity(launch)) {
                if (isAccessibilityEnabled()) {
                    AccessibilityAutomationBridge.enqueue(AutomationTask.ClickText("Search"))
                }
                return true
            }
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.tiktok.com/search?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return webIntent.resolveActivity(pm) != null && safeStartActivity(webIntent)
    }

    private fun launchAppOrWeb(packages: List<String>, fallbackUrl: String): Boolean {
        val pm = appContext.packageManager
        for (pkg in packages) {
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (safeStartActivity(launchIntent)) return true
            }
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return webIntent.resolveActivity(pm) != null && safeStartActivity(webIntent)
    }

    private fun searchOnYouTube(topic: String): Boolean {
        val pm = appContext.packageManager
        val encoded = Uri.encode(topic)
        val youtubeInstalled = pm.getLaunchIntentForPackage("com.google.android.youtube") != null
        val accessibilityOn = isAccessibilityEnabled()
        if (youtubeInstalled) {
            val youtubeViewIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=$encoded")
            ).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (youtubeViewIntent.resolveActivity(pm) != null && safeStartActivity(youtubeViewIntent)) {
                if (accessibilityOn) {
                    AccessibilityAutomationBridge.enqueue(
                        AutomationTask.PlayFirstYouTubeVideo(query = topic)
                    )
                }
                return true
            }
            val youtubeSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra(SearchManager.QUERY, topic)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (youtubeSearchIntent.resolveActivity(pm) != null && safeStartActivity(youtubeSearchIntent)) {
                if (accessibilityOn) {
                    AccessibilityAutomationBridge.enqueue(
                        AutomationTask.PlayFirstYouTubeVideo(query = topic)
                    )
                }
                return true
            }
        }
        val youtubeWebIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webLaunched = youtubeWebIntent.resolveActivity(pm) != null && safeStartActivity(youtubeWebIntent)
        if (webLaunched && accessibilityOn && youtubeInstalled) {
            AccessibilityAutomationBridge.enqueue(
                AutomationTask.PlayFirstYouTubeVideo(query = topic)
            )
        }
        return webLaunched
    }

    private fun playMusicOrSong(songQuery: String?): Boolean {
        val pm = appContext.packageManager
        val musicPackages = listOf(
            "com.google.android.apps.youtube.music",
            "com.spotify.music"
        )

        if (!songQuery.isNullOrBlank()) {
            for (pkg in musicPackages) {
                if (pm.getLaunchIntentForPackage(pkg) != null) {
                    val playFromSearch = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                        setPackage(pkg)
                        putExtra(SearchManager.QUERY, songQuery)
                        putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (playFromSearch.resolveActivity(pm) != null && safeStartActivity(playFromSearch)) {
                        return true
                    }
                }
            }
            val genericPlayFromSearch = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(SearchManager.QUERY, songQuery)
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (pm.getLaunchIntentForPackage("com.google.android.youtube") == null &&
                genericPlayFromSearch.resolveActivity(pm) != null &&
                safeStartActivity(genericPlayFromSearch)
            ) {
                return true
            }
            return searchOnYouTube(songQuery)
        }

        // Generic "gan bajao" / "play music": try dedicated music apps, then YouTube music search, then music category
        for (pkg in musicPackages) {
            val launch = pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null && safeStartActivity(launch)) {
                return true
            }
        }
        if (searchOnYouTube("bangla hit songs")) {
            return true
        }
        val musicAppIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return musicAppIntent.resolveActivity(pm) != null && safeStartActivity(musicAppIntent)
    }

    private fun launchCamera(): Boolean {
        val pm = appContext.packageManager
        val stillCameraIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (stillCameraIntent.resolveActivity(pm) != null && safeStartActivity(stillCameraIntent)) {
            return true
        }
        val captureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return captureIntent.resolveActivity(pm) != null && safeStartActivity(captureIntent)
    }

    private fun launchCalculator(): Boolean {
        val pm = appContext.packageManager
        val calcIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_CALCULATOR)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return calcIntent.resolveActivity(pm) != null && safeStartActivity(calcIntent)
    }

    private fun safeStartActivity(intent: Intent): Boolean {
        return try {
            appContext.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch intent: ${intent.action} ${intent.data}", e)
            false
        }
    }
}
