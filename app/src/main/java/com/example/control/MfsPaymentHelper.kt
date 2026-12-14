package com.example.control

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.ai.OfflineMathParser
import java.util.Locale

enum class MfsProvider(
    val displayName: String,
    val bnName: String,
    val packages: List<String>,
    val ussdCode: String,
    val aliases: List<String>
) {
    BKASH(
        displayName = "bKash",
        bnName = "বিকাশ",
        packages = emptyList(),
        ussdCode = "*247#",
        aliases = listOf("bkash", "b-kash", "বিকাশ", "বিকাশে")
    ),
    NAGAD(
        displayName = "Nagad",
        bnName = "নগদ",
        packages = emptyList(),
        ussdCode = "*167#",
        aliases = listOf("nagad", "নগদ", "নগদে")
    ),
    ROCKET(
        displayName = "Rocket",
        bnName = "রকেট",
        packages = emptyList(),
        ussdCode = "*322#",
        aliases = listOf("rocket", "রকেট", "রকেটে")
    ),
    UPAY(
        displayName = "Upay",
        bnName = "উপায়",
        packages = emptyList(),
        ussdCode = "*268#",
        aliases = listOf("upay", "উপায়", "উপায়", "উপায়ে")
    );

    companion object {
        fun fromText(raw: String): MfsProvider? {
            val lower = raw.lowercase(Locale.getDefault())
            return entries.firstOrNull { provider ->
                provider.aliases.any { lower.contains(it) }
            }
        }
    }
}

data class ParsedMfsCommand(
    val provider: MfsProvider,
    val recipientQuery: String,
    val phoneNumber: String?,
    val amount: Double,
    val isUssdOnly: Boolean = false,
    val isOpenOnly: Boolean = false
)

data class PendingMfsPayment(
    val provider: MfsProvider,
    val recipientDisplay: String,
    val phoneNumber: String?,
    val amount: Double
)

object MfsPaymentHelper {

    private val PHONE_NUMBER_REGEX = Regex("(?:\\+?88)?(01[3-9][0-9]{8})")
    private val AMOUNT_REGEX = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:টাকা|taka|tk|bdt)?", RegexOption.IGNORE_CASE)

    private val SEND_MONEY_HINT_REGEX = Regex(
        "(?:টাকা\\s*(?:পাঠাও|পাঠান|দাও|সেন্ড|ট্রান্সফার)|সেন্ড\\s*মানি|পেমেন্ট\\s*(?:করো|দাও)|ক্যাশ\\s*আউট|রিচার্জ)|" +
            "\\b(?:send\\s*(?:money)?|pay|transfer|cash\\s*out|recharge)\\b",
        RegexOption.IGNORE_CASE
    )

    private val USSD_HINT_REGEX = Regex(
        "(?:ussd|ইউএসএসডি|ডায়াল|ডায়াল|\\*247#|\\*167#|\\*322#|\\*268#)",
        RegexOption.IGNORE_CASE
    )

    private val BN_RECIPIENT_REGEX = Regex(
        "(?:বিকাশে|বিকাশ|নগদে|নগদ|রকেটে|রকেট|উপায়ে|উপায়|উপায়|bkash|nagad|rocket|upay)\\s+(?:দিয়ে|করে|থেকে)?\\s*(.+?)(?:কে|\\s+কে|\\s+নম্বরে)\\s+",
        RegexOption.IGNORE_CASE
    )

    private val EN_RECIPIENT_REGEX = Regex(
        "\\bto\\s+([A-Za-z0-9+\\s]{2,28}?)(?:\\s+(?:on|via|using|bkash|nagad|rocket|upay)|$)",
        RegexOption.IGNORE_CASE
    )

    fun parseCommand(rawInput: String): ParsedMfsCommand? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val provider = MfsPaymentHelper.let { MfsProvider.fromText(trimmed) } ?: return null
        val ascii = OfflineMathParser.normalizeDigits(trimmed)
        val lower = ascii.lowercase(Locale.getDefault())

        if (USSD_HINT_REGEX.containsMatchIn(ascii)) {
            return ParsedMfsCommand(
                provider = provider,
                recipientQuery = "",
                phoneNumber = null,
                amount = 0.0,
                isUssdOnly = true
            )
        }

        val hasSendIntent = SEND_MONEY_HINT_REGEX.containsMatchIn(ascii)
        val explicitPhone = PHONE_NUMBER_REGEX.find(ascii)?.groupValues?.getOrNull(1)

        // Extract amount (avoid treating the 11-digit phone number itself as the Taka amount)
        val textWithoutPhones = PHONE_NUMBER_REGEX.replace(ascii, " ")
        val amount = AMOUNT_REGEX.findAll(textWithoutPhones)
            .mapNotNull { it.groupValues.getOrNull(1)?.toDoubleOrNull() }
            .firstOrNull { it in 1.0..1_000_000.0 }
            ?: 0.0

        if (!hasSendIntent && amount <= 0.0) {
            val isOpenCmd = lower.contains("open") || lower.contains("খোল") || lower.contains("চালু") ||
                provider.aliases.any { lower == it }
            return if (isOpenCmd) {
                ParsedMfsCommand(
                    provider = provider,
                    recipientQuery = "",
                    phoneNumber = null,
                    amount = 0.0,
                    isOpenOnly = true
                )
            } else {
                null
            }
        }

        val recipientFromBn = BN_RECIPIENT_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?.replace(PHONE_NUMBER_REGEX, "")
            ?.trim()
            .orEmpty()
        val recipientFromEn = EN_RECIPIENT_REGEX.find(ascii)?.groupValues?.getOrNull(1)
            ?.replace(PHONE_NUMBER_REGEX, "")
            ?.trim()
            .orEmpty()

        val recipientQuery = when {
            recipientFromBn.isNotBlank() -> recipientFromBn
            recipientFromEn.isNotBlank() -> recipientFromEn
            !explicitPhone.isNullOrBlank() -> explicitPhone
            else -> ""
        }

        return ParsedMfsCommand(
            provider = provider,
            recipientQuery = recipientQuery,
            phoneNumber = explicitPhone,
            amount = amount
        )
    }

    fun copyRecipientAndOpenApp(
        context: Context,
        payment: PendingMfsPayment
    ): Boolean {
        val appContext = context.applicationContext
        val phone = payment.phoneNumber?.trim().orEmpty()
        if (phone.isNotEmpty()) {
            val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("MFS Number", phone))
        }
        val pm = appContext.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = runCatching { pm.queryIntentActivities(launcherIntent, 0) }.getOrNull().orEmpty()
        val matchTerms = listOf(payment.provider.displayName, payment.provider.bnName) + payment.provider.aliases
        val matchedPkg = activities.firstOrNull { resolveInfo ->
            val pkg = resolveInfo.activityInfo?.packageName ?: return@firstOrNull false
            if (pkg == appContext.packageName) return@firstOrNull false
            val label = runCatching { resolveInfo.loadLabel(pm).toString() }.getOrDefault("")
            matchTerms.any { term -> label.contains(term, ignoreCase = true) }
        }?.activityInfo?.packageName

        if (matchedPkg != null) {
            val launch = pm.getLaunchIntentForPackage(matchedPkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null) {
                val started = runCatching {
                    appContext.startActivity(launch)
                    true
                }.getOrDefault(false)
                if (started) return true
            }
        }
        return false
    }

    fun dialUssd(context: Context, ussdCode: String): Boolean {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(ussdCode)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
