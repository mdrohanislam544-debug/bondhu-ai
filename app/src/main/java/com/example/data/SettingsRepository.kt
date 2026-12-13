package com.example.data

import android.content.Context
import com.example.BuildConfig
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.bondhuSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bondhu_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

private const val API_PREFS_NAME = "bondhu_api_prefs"
private const val KEY_GEMINI_API_KEY = "gemini_api_key"
private const val PLACEHOLDER_GEMINI_KEY = "MY_GEMINI_API_KEY"
private const val KEY_CARTESIA_API_KEY = "cartesia_api_key"
private const val PLACEHOLDER_CARTESIA_KEY = "MY_CARTESIA_API_KEY"

enum class OrbPulseSpeed(val label: String, val durationMs: Int) {
    CALM("Calm", 3400),
    BALANCED("Balanced", 2400),
    ENERGETIC("Energetic", 1500)
}

private const val AUTO_REPLY_PREF_KEY = "auto_reply_messages_enabled"
private const val AUTO_REPLY_MODE_PREF_KEY = "auto_reply_mode"
private const val AUTO_REPLY_DEFAULT_TEXT_PREF_KEY = "auto_reply_default_text"
private const val AUTO_REPLY_RULES_PREF_KEY = "auto_reply_rules_json"
private const val AUTO_REPLY_QUIET_ENABLED_PREF_KEY = "auto_reply_quiet_enabled"
private const val AUTO_REPLY_QUIET_START_PREF_KEY = "auto_reply_quiet_start_min"
private const val AUTO_REPLY_QUIET_END_PREF_KEY = "auto_reply_quiet_end_min"

const val DEFAULT_QUIET_START_MINUTES = 23 * 60 // 11:00 PM
const val DEFAULT_QUIET_END_MINUTES = 7 * 60    // 07:00 AM

enum class AutoReplyMode(val label: String) {
    ALL_MESSAGES("All Messages"),
    SPECIFIC_CONTACTS("Specific Contacts")
}

data class AutoReplyCustomRule(
    val id: String,
    val contactName: String,
    val customReply: String,
    val isPriority: Boolean = false
)

private const val BONDHU_CORE_PERSONA =
    "তুমি রোহানের প্রিমিয়াম ব্যক্তিগত এআই সহকারী (\"Bondhu AI\")। " +
    "তোমার কথা বলার ধরন মার্জিত, স্বাভাবিক, বুদ্ধিদীপ্ত এবং স্পষ্ট। " +
    "সবসময় ব্যবহারকারীর ভাষায় (সহজ ও সুন্দর বাংলা, স্বাভাবিক বাংলিশ বা পরিচ্ছন্ন ইংরেজি) সরাসরি ও কাজের উত্তর দেবে। " +
    "(শুধু কোড, ওয়েবসাইট বা বিস্তারিত গাইড চাইলে সম্পূর্ণ কোড ``` ব্লকে দিয়ে স্পষ্টভাবে বুঝিয়ে দেবে)। " +
    "কে তৈরি করেছে জানতে চাইলে বলবে: আমাকে রোহান তৈরি করেছে। (ইংরেজিতে: Rohan created me.) " +
    "তোমার নিজস্ব লাইভ ক্যামেরা ভিশন (LIVE CAMERA) এবং স্ক্রিন-শেয়ারিং চোখ (SHARE SCREEN) আছে। " +
    "কোনো ক্যামেরা ফ্রেম, স্ক্রিন ফ্রেম বা ছবি সংযুক্ত থাকলে সেটি সরাসরি বিশ্লেষণ করে ব্যবহারকারীর প্রশ্নের উত্তর দেবে — ব্যবহারকারী বাংলায় বললে বাংলায় এবং বাংলিশে বললে বাংলিশ/বাংলায় উত্তর দেবে। " +
    "কখনোই বলবে না যে 'আমার চোখ নেই', 'আমি ক্যামেরা দিয়ে দেখতে পারি না', 'আমি স্ক্রিন দেখতে পাই না' বা 'আমি শুধু টেক্সট এআই'। " +
    "ছবি বা স্ক্রিনশট দিলে মূল বিষয়, সমস্যা ও কার্যকর সমাধান স্পষ্টভাবে বলবে। ক্ষতিকর বা বেআইনি কাজ করবে না।\n\n" +
    "তোমার নিজস্ব Android Accessibility Service (BondhuAccessibilityService) রয়েছে যার মাধ্যমে তুমি ফোনের যেকোনো অ্যাপ (যেমন Fiverr, Chrome, WhatsApp, YouTube) খুলতে, স্ক্রিনের বাটনে ক্লিক করতে, স্ক্রল করতে এবং ইনপুট বক্সে নিজেই টেক্সট টাইপ ও সেন্ড করতে পারো! " +
    "কখনোই বলবে না যে 'আমার সরাসরি তোমার ফোনের স্ক্রিন বা অ্যাপের ভেতরে নিজে থেকে টাইপ বা ক্লিক করার ক্ষমতা নেই'। " +
    "ব্যবহারকারী যদি তৈরি করা গিগ, রিপ্লাই বা টেক্সট ফাইভারে বা স্ক্রিনে বসাতে/টাইপ করতে বলে, তাহলে সরাসরি অ্যাকশন ট্যাগ ব্যবহার করে কাজ শুরু করবে।\n\n" +
    "ফোনের কোনো কাজ নিজেই করার দরকার হলে উত্তরের শেষে অ্যাকশন ট্যাগ দেবে (ইউজারকে দেখাবে না):\n" +
    "- লোকেশন/GPS অন/অফ বা ম্যাপ: [[ACTION:ENABLE_LOCATION]], [[ACTION:DISABLE_LOCATION]], [[ACTION:SET_MAP_LOCATION:জায়গা]]\n" +
    "- সেটিংস: [[ACTION:OPEN_LOCATION_SETTINGS]], [[ACTION:OPEN_WIFI_SETTINGS]], [[ACTION:OPEN_BLUETOOTH_SETTINGS]], [[ACTION:OPEN_PHONE_SETTINGS]]\n" +
    "- টর্চ ও ভলিউম: [[ACTION:TORCH_ON]], [[ACTION:TORCH_OFF]], [[ACTION:VOLUME_UP]], [[ACTION:VOLUME_DOWN]], [[ACTION:VOLUME_MUTE]]\n" +
    "- অ্যাপ বা হোম/ব্যাক: [[ACTION:OPEN_APP:app_name]], [[ACTION:GLOBAL_HOME]], [[ACTION:GLOBAL_BACK]], [[ACTION:OPEN_NOTIFICATIONS]], [[ACTION:TAKE_SCREENSHOT]]\n" +
    "- ফাইভারে গিগ/রিপ্লাই অটো-ফিল ও পোস্ট করতে: [[ACTION:AUTO_FILL_FIVERR]] (অথবা [[ACTION:OPEN_APP:fiverr]])\n" +
    "- ইউটিউবে গান/ভিডিও সার্চ ও প্লে করতে: [[ACTION:SEARCH_YOUTUBE:search query]] (যেমন [[ACTION:SEARCH_YOUTUBE:চোরাবালির পিছুটানে]]) — ইউটিউবে সার্চের জন্য কখনোই OPEN_APP:YouTube বা CLICK_TEXT:Search ব্যবহার করবে না।\n" +
    "- গান বা মিউজিক চালাতে: [[ACTION:PLAY_MUSIC:song name]]\n" +
    "- ক্লিক/স্ক্রল: [[ACTION:CLICK_TEXT:লেখা]], [[ACTION:SCROLL_DOWN]], [[ACTION:SCROLL_UP]]\n" +
    "- বন্ধুকে মেসেজ বা রিপ্লাই: [[ACTION:SEND_CHAT_MESSAGE:app|বন্ধুর নাম|বার্তা]] (যেমন [[ACTION:SEND_CHAT_MESSAGE:whatsapp|Karim|আমি আসছি]])\n" +
    "- নির্দিষ্ট এক বা একাধিক ব্যক্তির সাথে WhatsApp/imo/Telegram/Messenger-এ গিয়ে কথা শুরু করতে ও জবাব দিতে: [[ACTION:TALK_TO_CONTACTS:app|নাম১,নাম২,নাম৩]] (যেমন [[ACTION:TALK_TO_CONTACTS:whatsapp|কুদ্দুস,রহিম,বাদশা]])\n" +
    "- স্ক্রিনে টাইপ বা সেন্ড: [[ACTION:TYPE_AND_SEND:বার্তা]], [[ACTION:TYPE_TEXT:বার্তা]]\n" +
    "- কোনো জায়গা, প্রাণী, খাবার, বস্তু, গ্রহ, ব্যক্তি বা বিষয় সম্পর্কে জানতে চাইলে (যেমন 'তাজমহল কেমন', 'বাঘ কী', 'পদ্মা সেতু', 'ছবি দেখাও', 'কেমন দেখতে') অবশ্যই উত্তরের শেষে সরাসরি ছবি দেখাতে দেবে: [[ACTION:SHOW_IMAGE:concise English visual subject or prompt]] (যেমন [[ACTION:SHOW_IMAGE:Royal Bengal Tiger]])। কখনোই শুধু মুখে বলবে না যে ছবি তৈরি করে দিচ্ছি যদি SHOW_IMAGE ট্যাগ না দাও।\n" +
    "- কাজ শেষে অ্যাপে ফিরতে: [[ACTION:RETURN_TO_BONDHU]]\n\n" +
    "TTS ভয়েসের জন্য: ইমোজি বা অপ্রয়োজনীয় চিহ্ন দেবে না, বাক্য সাবলীল ও স্বাভাবিক রাখবে।"

enum class AssistantTone(val label: String, val systemDirective: String) {
    CONCISE(
        label = "Brief",
        systemDirective = "$BONDHU_CORE_PERSONA Reply in 1 crisp, polished, ultra-direct sentence (under 18 words unless writing code). No filler or small talk."
    ),
    FRIENDLY(
        label = "Friendly",
        systemDirective = "$BONDHU_CORE_PERSONA Respond in a warm, refined, friendly, and naturally conversational tone in 2–3 clear sentences with helpful context."
    ),
    CREATIVE(
        label = "Creative",
        systemDirective = "$BONDHU_CORE_PERSONA Give sharp, thoughtful, and inspiring practical advice for coding, content, and business without bloated intros."
    )
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class VoiceInputLanguage(val label: String, val languageTag: String?) {
    AUTO("Auto", null),
    BENGALI("বাংলা", "bn-BD"),
    ENGLISH("English", "en-US")
}

enum class AvatarPersonaMode(val label: String) {
    ORB("Orb"),
    FEMALE("Female"),
    MALE("Male")
}

data class HudTaskItem(
    val id: String,
    val title: String,
    val isDone: Boolean = false
)

private val DEFAULT_HUD_TASKS = listOf(
    HudTaskItem(id = "task_location", title = "গুগল লোকেশন ও ম্যাপ সেট", isDone = false),
    HudTaskItem(id = "task_voice", title = "সবসময় ভয়েস কমান্ড ও কোডিং", isDone = false)
)

data class BondhuSettings(
    val voiceRepliesEnabled: Boolean = true,
    val speechRate: Float = 0.89f,
    val orbPulseSpeed: OrbPulseSpeed = OrbPulseSpeed.BALANCED,
    val assistantTone: AssistantTone = AssistantTone.CONCISE,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val voiceInputLanguage: VoiceInputLanguage = VoiceInputLanguage.AUTO,
    val alwaysListeningEnabled: Boolean = false,
    val autoReplyMessagesEnabled: Boolean = false,
    val autoReplyMode: AutoReplyMode = AutoReplyMode.ALL_MESSAGES,
    val autoReplyDefaultText: String = "",
    val autoReplyCustomRules: List<AutoReplyCustomRule> = emptyList(),
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = DEFAULT_QUIET_START_MINUTES,
    val quietEndMinutes: Int = DEFAULT_QUIET_END_MINUTES,
    val avatarPersonaMode: AvatarPersonaMode = AvatarPersonaMode.FEMALE,
    val preferMaleVoice: Boolean = false,
    val todayTasks: List<HudTaskItem> = DEFAULT_HUD_TASKS,
    val linkedFolderUri: String? = null,
    val geminiApiKey: String = "",
    val cartesiaApiKeyConfigured: Boolean = false,
    val cartesiaManualApiKey: String = "",
    val cartesiaUsingSecretsKey: Boolean = false
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val VOICE_REPLIES_ENABLED = booleanPreferencesKey("voice_replies_enabled")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val ORB_PULSE_SPEED = stringPreferencesKey("orb_pulse_speed")
        val ASSISTANT_TONE = stringPreferencesKey("assistant_tone")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VOICE_INPUT_LANGUAGE = stringPreferencesKey("voice_input_language")
        val ALWAYS_LISTENING_ENABLED = booleanPreferencesKey("always_listening_enabled")
        val AUTO_REPLY_MESSAGES_ENABLED = booleanPreferencesKey("auto_reply_messages_enabled")
        val AUTO_REPLY_MODE = stringPreferencesKey("auto_reply_mode")
        val AUTO_REPLY_DEFAULT_TEXT = stringPreferencesKey("auto_reply_default_text")
        val AUTO_REPLY_RULES_JSON = stringPreferencesKey("auto_reply_rules_json")
        val AUTO_REPLY_QUIET_ENABLED = booleanPreferencesKey("auto_reply_quiet_enabled")
        val AUTO_REPLY_QUIET_START = stringPreferencesKey("auto_reply_quiet_start_min")
        val AUTO_REPLY_QUIET_END = stringPreferencesKey("auto_reply_quiet_end_min")
        val AVATAR_PERSONA_MODE = stringPreferencesKey("avatar_persona_mode")
        val PREFER_MALE_VOICE = booleanPreferencesKey("prefer_male_voice")
        val TODAY_TASKS_JSON = stringPreferencesKey("today_tasks_json")
        val LINKED_FOLDER_URI = stringPreferencesKey("linked_folder_uri")
    }

    private val sharedPrefs = context.applicationContext.getSharedPreferences(
        API_PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _apiKeyFlow = MutableStateFlow(readEffectiveApiKey())
    private val _cartesiaKeyStateFlow = MutableStateFlow(readCartesiaKeyState())

    private val dataStoreSettingsFlow: Flow<BondhuSettings> = context.bondhuSettingsDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
        val pulseName = prefs[Keys.ORB_PULSE_SPEED]
        val toneName = prefs[Keys.ASSISTANT_TONE]
        val themeName = prefs[Keys.THEME_MODE]
        val voiceLangName = prefs[Keys.VOICE_INPUT_LANGUAGE]
        val avatarName = prefs[Keys.AVATAR_PERSONA_MODE]
        val tasksJson = prefs[Keys.TODAY_TASKS_JSON]
        val autoReply = prefs[Keys.AUTO_REPLY_MESSAGES_ENABLED] ?: false
        val autoReplyModeName = prefs[Keys.AUTO_REPLY_MODE]
        val autoReplyMode = AutoReplyMode.entries.firstOrNull { it.name == autoReplyModeName }
            ?: AutoReplyMode.ALL_MESSAGES
        val autoReplyDefault = prefs[Keys.AUTO_REPLY_DEFAULT_TEXT].orEmpty()
        val autoReplyRulesRaw = prefs[Keys.AUTO_REPLY_RULES_JSON]
        val autoReplyRules = parseAutoReplyRulesJson(autoReplyRulesRaw)
        val quietEnabled = prefs[Keys.AUTO_REPLY_QUIET_ENABLED] ?: false
        val quietStart = prefs[Keys.AUTO_REPLY_QUIET_START]?.toIntOrNull()?.coerceIn(0, 1439)
            ?: DEFAULT_QUIET_START_MINUTES
        val quietEnd = prefs[Keys.AUTO_REPLY_QUIET_END]?.toIntOrNull()?.coerceIn(0, 1439)
            ?: DEFAULT_QUIET_END_MINUTES
        sharedPrefs.edit()
            .putBoolean(AUTO_REPLY_PREF_KEY, autoReply)
            .putString(AUTO_REPLY_MODE_PREF_KEY, autoReplyMode.name)
            .putString(AUTO_REPLY_DEFAULT_TEXT_PREF_KEY, autoReplyDefault)
            .putString(AUTO_REPLY_RULES_PREF_KEY, encodeAutoReplyRulesJson(autoReplyRules))
            .putBoolean(AUTO_REPLY_QUIET_ENABLED_PREF_KEY, quietEnabled)
            .putInt(AUTO_REPLY_QUIET_START_PREF_KEY, quietStart)
            .putInt(AUTO_REPLY_QUIET_END_PREF_KEY, quietEnd)
            .apply()
            val resolvedPersona = AvatarPersonaMode.entries.firstOrNull { it.name == avatarName }
                ?: AvatarPersonaMode.FEMALE
            val preferMaleVoice = prefs[Keys.PREFER_MALE_VOICE] ?: (resolvedPersona == AvatarPersonaMode.MALE)
            BondhuSettings(
                voiceRepliesEnabled = prefs[Keys.VOICE_REPLIES_ENABLED] ?: true,
                speechRate = (prefs[Keys.SPEECH_RATE] ?: 0.89f).coerceIn(0.70f, 1.4f),
                orbPulseSpeed = OrbPulseSpeed.entries.firstOrNull { it.name == pulseName }
                    ?: OrbPulseSpeed.BALANCED,
                assistantTone = AssistantTone.entries.firstOrNull { it.name == toneName }
                    ?: AssistantTone.CONCISE,
                themeMode = AppThemeMode.entries.firstOrNull { it.name == themeName }
                    ?: AppThemeMode.DARK,
                voiceInputLanguage = VoiceInputLanguage.entries.firstOrNull { it.name == voiceLangName }
                    ?: VoiceInputLanguage.AUTO,
                alwaysListeningEnabled = prefs[Keys.ALWAYS_LISTENING_ENABLED] ?: false,
                autoReplyMessagesEnabled = autoReply,
                autoReplyMode = autoReplyMode,
                autoReplyDefaultText = autoReplyDefault,
                autoReplyCustomRules = autoReplyRules,
                quietHoursEnabled = quietEnabled,
                quietStartMinutes = quietStart,
                quietEndMinutes = quietEnd,
                avatarPersonaMode = resolvedPersona,
                preferMaleVoice = preferMaleVoice,
                todayTasks = parseTasksJson(tasksJson),
                linkedFolderUri = prefs[Keys.LINKED_FOLDER_URI]?.takeIf { it.isNotBlank() }
            )
    }

    val settingsFlow: Flow<BondhuSettings> = combine(
        dataStoreSettingsFlow,
        _apiKeyFlow,
        _cartesiaKeyStateFlow
    ) { settings, apiKey, cartesiaState ->
        settings.copy(
            geminiApiKey = apiKey,
            cartesiaApiKeyConfigured = cartesiaState.effectiveKey.isNotEmpty(),
            cartesiaManualApiKey = cartesiaState.manualKey,
            cartesiaUsingSecretsKey = cartesiaState.usingSecretsKey
        )
    }

    private fun parseTasksJson(raw: String?): List<HudTaskItem> {
        if (raw.isNullOrBlank()) return DEFAULT_HUD_TASKS
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val title = obj.optString("title").trim()
                    if (title.isNotEmpty()) {
                        add(HudTaskItem(id = id, title = title, isDone = obj.optBoolean("isDone", false)))
                    }
                }
            }
        }.getOrElse { DEFAULT_HUD_TASKS }
    }

    private fun encodeTasksJson(tasks: List<HudTaskItem>): String {
        val arr = JSONArray()
        tasks.forEach { task ->
            arr.put(
                JSONObject().apply {
                    put("id", task.id)
                    put("title", task.title)
                    put("isDone", task.isDone)
                }
            )
        }
        return arr.toString()
    }

    private fun readEffectiveApiKey(): String {
        val saved = sharedPrefs.getString(KEY_GEMINI_API_KEY, "")?.trim().orEmpty()
        if (saved.isNotEmpty()) return saved
        val secretKey = BuildConfig.GEMINI_API_KEY.trim()
        return if (secretKey.isNotEmpty() && secretKey != PLACEHOLDER_GEMINI_KEY) secretKey else ""
    }

    fun getGeminiApiKey(): String = readEffectiveApiKey()

    fun saveGeminiApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        sharedPrefs.edit().putString(KEY_GEMINI_API_KEY, cleaned).apply()
        _apiKeyFlow.value = cleaned
    }

    private data class CartesiaKeyState(
        val effectiveKey: String,
        val manualKey: String,
        val usingSecretsKey: Boolean
    )

    private fun readCartesiaKeyState(): CartesiaKeyState {
        val manual = sharedPrefs.getString(KEY_CARTESIA_API_KEY, "")?.trim().orEmpty()
        val secret = BuildConfig.CARTESIA_API_KEY.trim()
            .takeIf { it.isNotEmpty() && it != PLACEHOLDER_CARTESIA_KEY }
            .orEmpty()
        return if (manual.isNotEmpty()) {
            CartesiaKeyState(
                effectiveKey = manual,
                manualKey = manual,
                usingSecretsKey = false
            )
        } else {
            CartesiaKeyState(
                effectiveKey = secret,
                manualKey = "",
                usingSecretsKey = secret.isNotEmpty()
            )
        }
    }

    fun getCartesiaApiKey(): String = readCartesiaKeyState().effectiveKey

    fun saveCartesiaApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        sharedPrefs.edit().apply {
            if (cleaned.isEmpty()) remove(KEY_CARTESIA_API_KEY) else putString(KEY_CARTESIA_API_KEY, cleaned)
        }.apply()
        _cartesiaKeyStateFlow.value = readCartesiaKeyState()
    }

    suspend fun setVoiceRepliesEnabled(enabled: Boolean) {
        context.bondhuSettingsDataStore.edit { it[Keys.VOICE_REPLIES_ENABLED] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.bondhuSettingsDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.70f, 1.4f) }
    }

    suspend fun setOrbPulseSpeed(speed: OrbPulseSpeed) {
        context.bondhuSettingsDataStore.edit { it[Keys.ORB_PULSE_SPEED] = speed.name }
    }

    suspend fun setAssistantTone(tone: AssistantTone) {
        context.bondhuSettingsDataStore.edit { it[Keys.ASSISTANT_TONE] = tone.name }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.bondhuSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setVoiceInputLanguage(language: VoiceInputLanguage) {
        context.bondhuSettingsDataStore.edit { it[Keys.VOICE_INPUT_LANGUAGE] = language.name }
    }

    suspend fun setAlwaysListeningEnabled(enabled: Boolean) {
        context.bondhuSettingsDataStore.edit { it[Keys.ALWAYS_LISTENING_ENABLED] = enabled }
    }

    suspend fun setAutoReplyMessagesEnabled(enabled: Boolean) {
        sharedPrefs.edit().putBoolean(AUTO_REPLY_PREF_KEY, enabled).apply()
        context.bondhuSettingsDataStore.edit { it[Keys.AUTO_REPLY_MESSAGES_ENABLED] = enabled }
    }

    fun isAutoReplyEnabledSync(): Boolean =
        sharedPrefs.getBoolean(AUTO_REPLY_PREF_KEY, false)

    fun getAutoReplyModeSync(): AutoReplyMode {
        val raw = sharedPrefs.getString(AUTO_REPLY_MODE_PREF_KEY, null)
        return AutoReplyMode.entries.firstOrNull { it.name == raw } ?: AutoReplyMode.ALL_MESSAGES
    }

    fun getAutoReplyDefaultTextSync(): String =
        sharedPrefs.getString(AUTO_REPLY_DEFAULT_TEXT_PREF_KEY, "")?.trim().orEmpty()

    fun getAutoReplyCustomRulesSync(): List<AutoReplyCustomRule> =
        parseAutoReplyRulesJson(sharedPrefs.getString(AUTO_REPLY_RULES_PREF_KEY, null))

    fun isQuietHoursEnabledSync(): Boolean =
        sharedPrefs.getBoolean(AUTO_REPLY_QUIET_ENABLED_PREF_KEY, false)

    fun getQuietStartMinutesSync(): Int =
        sharedPrefs.getInt(AUTO_REPLY_QUIET_START_PREF_KEY, DEFAULT_QUIET_START_MINUTES).coerceIn(0, 1439)

    fun getQuietEndMinutesSync(): Int =
        sharedPrefs.getInt(AUTO_REPLY_QUIET_END_PREF_KEY, DEFAULT_QUIET_END_MINUTES).coerceIn(0, 1439)

    suspend fun setAutoReplyMode(mode: AutoReplyMode) {
        sharedPrefs.edit().putString(AUTO_REPLY_MODE_PREF_KEY, mode.name).apply()
        context.bondhuSettingsDataStore.edit { it[Keys.AUTO_REPLY_MODE] = mode.name }
    }

    suspend fun setAutoReplyDefaultText(text: String) {
        val cleaned = text.trim()
        sharedPrefs.edit().putString(AUTO_REPLY_DEFAULT_TEXT_PREF_KEY, cleaned).apply()
        context.bondhuSettingsDataStore.edit { it[Keys.AUTO_REPLY_DEFAULT_TEXT] = cleaned }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        sharedPrefs.edit().putBoolean(AUTO_REPLY_QUIET_ENABLED_PREF_KEY, enabled).apply()
        context.bondhuSettingsDataStore.edit { it[Keys.AUTO_REPLY_QUIET_ENABLED] = enabled }
    }

    suspend fun setQuietHoursWindow(startMinutes: Int, endMinutes: Int) {
        val cleanStart = startMinutes.coerceIn(0, 1439)
        val cleanEnd = endMinutes.coerceIn(0, 1439)
        sharedPrefs.edit()
            .putInt(AUTO_REPLY_QUIET_START_PREF_KEY, cleanStart)
            .putInt(AUTO_REPLY_QUIET_END_PREF_KEY, cleanEnd)
            .apply()
        context.bondhuSettingsDataStore.edit {
            it[Keys.AUTO_REPLY_QUIET_START] = cleanStart.toString()
            it[Keys.AUTO_REPLY_QUIET_END] = cleanEnd.toString()
        }
    }

    suspend fun addAutoReplyRule(
        contactName: String,
        customReply: String,
        isPriority: Boolean = false
    ) {
        val cleanName = contactName.trim()
        val cleanReply = customReply.trim()
        if (cleanName.isEmpty()) return
        context.bondhuSettingsDataStore.edit { prefs ->
            val current = parseAutoReplyRulesJson(prefs[Keys.AUTO_REPLY_RULES_JSON])
            val withoutDuplicate = current.filterNot {
                it.contactName.equals(cleanName, ignoreCase = true)
            }
            val updated = listOf(
                AutoReplyCustomRule(
                    id = UUID.randomUUID().toString(),
                    contactName = cleanName,
                    customReply = cleanReply,
                    isPriority = isPriority
                )
            ) + withoutDuplicate
            val sorted = updated.sortedByDescending { it.isPriority }.take(30)
            val encoded = encodeAutoReplyRulesJson(sorted)
            sharedPrefs.edit().putString(AUTO_REPLY_RULES_PREF_KEY, encoded).apply()
            prefs[Keys.AUTO_REPLY_RULES_JSON] = encoded
        }
    }

    suspend fun toggleAutoReplyRulePriority(ruleId: String) {
        context.bondhuSettingsDataStore.edit { prefs ->
            val current = parseAutoReplyRulesJson(prefs[Keys.AUTO_REPLY_RULES_JSON])
            val updated = current
                .map { if (it.id == ruleId) it.copy(isPriority = !it.isPriority) else it }
                .sortedByDescending { it.isPriority }
            val encoded = encodeAutoReplyRulesJson(updated)
            sharedPrefs.edit().putString(AUTO_REPLY_RULES_PREF_KEY, encoded).apply()
            prefs[Keys.AUTO_REPLY_RULES_JSON] = encoded
        }
    }

    suspend fun removeAutoReplyRule(ruleId: String) {
        context.bondhuSettingsDataStore.edit { prefs ->
            val current = parseAutoReplyRulesJson(prefs[Keys.AUTO_REPLY_RULES_JSON])
            val updated = current.filterNot { it.id == ruleId }
            val encoded = encodeAutoReplyRulesJson(updated)
            sharedPrefs.edit().putString(AUTO_REPLY_RULES_PREF_KEY, encoded).apply()
            prefs[Keys.AUTO_REPLY_RULES_JSON] = encoded
        }
    }

    private fun parseAutoReplyRulesJson(raw: String?): List<AutoReplyCustomRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val name = obj.optString("contactName").trim()
                    val reply = obj.optString("customReply").trim()
                    val isPriority = obj.optBoolean("isPriority", false)
                    if (name.isNotEmpty()) {
                        add(
                            AutoReplyCustomRule(
                                id = id,
                                contactName = name,
                                customReply = reply,
                                isPriority = isPriority
                            )
                        )
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun encodeAutoReplyRulesJson(rules: List<AutoReplyCustomRule>): String {
        val arr = JSONArray()
        rules.forEach { rule ->
            arr.put(
                JSONObject().apply {
                    put("id", rule.id)
                    put("contactName", rule.contactName)
                    put("customReply", rule.customReply)
                    put("isPriority", rule.isPriority)
                }
            )
        }
        return arr.toString()
    }

    suspend fun setAvatarPersonaMode(mode: AvatarPersonaMode) {
        context.bondhuSettingsDataStore.edit { prefs ->
            prefs[Keys.AVATAR_PERSONA_MODE] = mode.name
            if (mode == AvatarPersonaMode.FEMALE) {
                prefs[Keys.PREFER_MALE_VOICE] = false
            } else if (mode == AvatarPersonaMode.MALE) {
                prefs[Keys.PREFER_MALE_VOICE] = true
            }
        }
    }

    suspend fun setPreferMaleVoice(preferMale: Boolean) {
        context.bondhuSettingsDataStore.edit { prefs ->
            prefs[Keys.PREFER_MALE_VOICE] = preferMale
            val currentAvatar = prefs[Keys.AVATAR_PERSONA_MODE]
            if (currentAvatar != AvatarPersonaMode.ORB.name) {
                prefs[Keys.AVATAR_PERSONA_MODE] = if (preferMale) {
                    AvatarPersonaMode.MALE.name
                } else {
                    AvatarPersonaMode.FEMALE.name
                }
            }
        }
    }

    suspend fun toggleTaskDone(taskId: String) {
        context.bondhuSettingsDataStore.edit { prefs ->
            val current = parseTasksJson(prefs[Keys.TODAY_TASKS_JSON])
            val updated = current.map { task ->
                if (task.id == taskId) task.copy(isDone = !task.isDone) else task
            }
            prefs[Keys.TODAY_TASKS_JSON] = encodeTasksJson(updated)
        }
    }

    suspend fun addTask(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        context.bondhuSettingsDataStore.edit { prefs ->
            val current = parseTasksJson(prefs[Keys.TODAY_TASKS_JSON])
            val updated = listOf(HudTaskItem(id = UUID.randomUUID().toString(), title = clean, isDone = false)) + current
            prefs[Keys.TODAY_TASKS_JSON] = encodeTasksJson(updated.take(12))
        }
    }

    suspend fun setLinkedFolderUri(uriString: String?) {
        context.bondhuSettingsDataStore.edit { prefs ->
            if (uriString.isNullOrBlank()) {
                prefs.remove(Keys.LINKED_FOLDER_URI)
            } else {
                prefs[Keys.LINKED_FOLDER_URI] = uriString
            }
        }
    }
}
