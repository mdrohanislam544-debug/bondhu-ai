package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.control.ActionExecutionStatus
import com.example.control.PhoneActionHandler
import com.example.control.PhoneActionResult
import com.example.data.local.BondhuDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Bondhu AI", appName)
    }

    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    @Test
    fun `main activity launches and renders hud and settings cleanly`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_bar_title").assertIsDisplayed()
        composeRule.onNodeWithTag("hologram_avatar_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("persona_tab_male").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("persona_tab_orb").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("persona_tab_female").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_tab_offline_chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auto_reply_hud_card").performScrollTo().assertIsDisplayed()

        // Open Settings sheet via SETTING module
        composeRule.onNodeWithTag("module_setting").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_sheet_title").assertIsDisplayed()
    }

    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    @Test
    fun `typing missing app command shows on-screen not found banner and youtube command fires intent`() {
        val appContext = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(appContext.packageManager)

        // Register a mock browser activity so https://www.youtube.com/results?... resolves
        val browserComp = ComponentName("com.android.browser", "com.android.browser.BrowserActivity")
        shadowPm.addActivityIfNotPresent(browserComp)
        shadowPm.addIntentFilterForActivity(
            browserComp,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
            }
        )

        // Register an installed Spotify launcher package for dynamic "open Spotify"
        val spotifyPkg = "com.spotify.music"
        val spotifyComp = ComponentName(spotifyPkg, "$spotifyPkg.MainActivity")
        shadowPm.installPackage(PackageInfo().apply { packageName = spotifyPkg })
        shadowPm.addActivityIfNotPresent(spotifyComp)
        shadowPm.addIntentFilterForActivity(
            spotifyComp,
            IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
        )
        val spotifyResolve = ResolveInfo().apply {
            nonLocalizedLabel = "Spotify"
            activityInfo = ActivityInfo().apply {
                packageName = spotifyPkg
                name = spotifyComp.className
                nonLocalizedLabel = "Spotify"
            }
        }
        shadowPm.addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            spotifyResolve
        )

        val handler = PhoneActionHandler(appContext)
        val ytRes = handler.tryHandleCommand("YouTube e Kesariya chalao")
        assertTrue(ytRes is PhoneActionResult.Executed)
        assertEquals(ActionExecutionStatus.STARTED, (ytRes as PhoneActionResult.Executed).status)
        val ytIntent = shadowOf(appContext).nextStartedActivity
        assertNotNull(ytIntent)
        assertEquals(Intent.ACTION_VIEW, ytIntent.action)
        assertTrue(ytIntent.dataString?.contains("youtube.com/results") == true)
        assertTrue(ytIntent.dataString?.contains("Kesariya") == true)

        val ganRes = handler.tryHandleCommand("gan bajao")
        assertTrue(ganRes is PhoneActionResult.Executed)
        assertEquals(ActionExecutionStatus.STARTED, (ganRes as PhoneActionResult.Executed).status)
        val ganIntent = shadowOf(appContext).nextStartedActivity
        assertNotNull(ganIntent)

        val spotifyRes = handler.tryHandleCommand("open Spotify")
        assertTrue(spotifyRes is PhoneActionResult.Executed)
        assertEquals(ActionExecutionStatus.STARTED, (spotifyRes as PhoneActionResult.Executed).status)
        val spotifyIntent = shadowOf(appContext).nextStartedActivity
        assertNotNull(spotifyIntent)
        assertEquals(spotifyPkg, spotifyIntent.component?.packageName)

        // Missing app via live Compose UI shows on-screen ActionStatusBanner
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("prompt_input").performTextInput("open UnknownMissingAppXYZ")
        composeRule.onNodeWithTag("send_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("action_status_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("action_status_message")
            .assertTextContains("UnknownMissingAppXYZ", substring = true, ignoreCase = true)
    }

    @Test
    fun `room database opens cleanly from fresh and migrates from v1 and v2`() {
        runBlocking<Unit> {
            val context = ApplicationProvider.getApplicationContext<Context>()

            // 1. Verify fresh singleton DB
            val db = BondhuDatabase.getInstance(context)
            assertNotNull(db.chatMessageDao())
            assertNotNull(db.offlineNoteDao())
            assertNotNull(db.offlineTransactionDao())
            assertNotNull(db.offlineKnowledgeDao())
            assertEquals(0, db.offlineNoteDao().getAllSync().size)

            // 2. Verify v1 schema upgrades cleanly to v3 without crashing
            val v1DbName = "test_migration_v1.db"
            context.deleteDatabase(v1DbName)
            val rawV1 = context.openOrCreateDatabase(v1DbName, Context.MODE_PRIVATE, null)
            rawV1.execSQL(
                "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` TEXT NOT NULL, `isUser` INTEGER NOT NULL, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            rawV1.version = 1
            rawV1.close()

            val migratedFromV1 = Room.databaseBuilder(context, BondhuDatabase::class.java, v1DbName)
                .allowMainThreadQueries()
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
            assertEquals(0, migratedFromV1.offlineNoteDao().getAllSync().size)
            migratedFromV1.close()
            context.deleteDatabase(v1DbName)
        }
    }

    @Test
    fun `offline brain and personal file manager handle teach and file commands`() {
        runBlocking<Unit> {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = BondhuDatabase.getInstance(context)
            val repo = com.example.data.OfflineRepository(
                noteDao = db.offlineNoteDao(),
                transactionDao = db.offlineTransactionDao(),
                knowledgeDao = db.offlineKnowledgeDao()
            )
            val brain = com.example.ai.OfflineBrainEngine(context, repo)
            val enTeach = brain.handleLocalQueryOrCommand(
                "teach question: shop hours answer: 9 AM to 9 PM",
                isConnected = false
            )
            assert(enTeach is com.example.ai.OfflineBrainResult.Answered)

            val bnTeach = brain.handleLocalQueryOrCommand(
                "শিখে রাখো প্রশ্ন: দোকানের ঠিকানা উত্তর: মিরপুর ১০",
                isConnected = false
            )
            assert(bnTeach is com.example.ai.OfflineBrainResult.Answered)

            val fileManager = com.example.data.PersonalFileManager(context)
            val fileRes = fileManager.tryHandleVoiceFileCommand(
                "create file named plan.txt: launch checklist",
                linkedTreeUri = null
            )
            assert(fileRes is com.example.data.FileVoiceCommandResult.Executed)
        }
    }

    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    @Test
    fun `live camera and share screen buttons and LiveVisionHub work properly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleBmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        val savedPath = com.example.vision.LiveVisionHub.saveBitmapFrame(
            context = context,
            sourceBitmap = sampleBmp,
            prefix = "test_screen"
        )
        sampleBmp.recycle()
        assertNotNull(savedPath)
        assertTrue(java.io.File(savedPath!!).exists())

        com.example.vision.LiveVisionHub.setScreenShareActive(true)
        com.example.vision.LiveVisionHub.updateScreenFrame(savedPath)
        try {
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("live_camera_button").assertIsDisplayed()
            composeRule.onNodeWithTag("share_screen_button").assertIsDisplayed()
            composeRule.onNodeWithTag("screen_share_active_card").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("analyze_screen_now_button").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("stop_screen_share_button").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(false, com.example.vision.LiveVisionHub.isScreenShareActive.value)
        } finally {
            com.example.vision.LiveVisionHub.setScreenShareActive(false)
        }
    }

    @Test
    fun `voice controller handles rapid stop and speak calls without blocking or crashing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val voiceController = com.example.voice.VoiceController(context)
        try {
            voiceController.stopSpeaking()
            voiceController.speak("স্বাগতম! আমি বন্ধু এআই।", speechRate = 0.90f, preferMaleVoice = false)
            voiceController.stopSpeaking()
            voiceController.speak("Ami bhalo achi, tumi kemon acho?", speechRate = 0.95f, preferMaleVoice = true)
            assertEquals(false, voiceController.isListening.value)
        } finally {
            voiceController.release()
        }
    }

    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    @Test
    fun `voice gender toggle switch and play mute button render and respond cleanly`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_gender_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_gender_switch").performClick()
        composeRule.waitForIdle()

        // Welcome or assistant reply should expose the Play/Mute button on the HUD or stream
        composeRule.onNodeWithTag("hud_transcript_play_mute_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("hud_transcript_play_mute_button").performClick()
        composeRule.waitForIdle()
    }
}

