package com.example.ai

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import com.example.data.OfflineRepository
import com.example.data.TransactionTypes
import com.example.data.local.OfflineKnowledgeEntity
import com.example.data.local.OfflineNoteEntity
import com.example.data.local.OfflineTransactionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

sealed interface OfflineBrainResult {
    data class Answered(
        val replyText: String,
        val openVaultTab: Int? = null
    ) : OfflineBrainResult

    data object NotHandled : OfflineBrainResult
}

internal object OfflineMathParser {
    private val BN_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val idx = BN_DIGITS.indexOf(ch)
            sb.append(if (idx >= 0) ('0' + idx) else ch)
        }
        return sb.toString()
    }

    fun tryEvaluateExpression(rawInput: String): Double? {
        val normalized = normalizeDigits(rawInput)
            .replace("×", "*")
            .replace("÷", "/")
            .replace("যোগ", "+")
            .replace("বিয়োগ", "-")
            .replace("বিয়োগ", "-")
            .replace("গুণ", "*")
            .replace("ভাগ", "/")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("times", "*")
            .replace("divided by", "/")

        val exprMatch = Regex("([0-9]+(?:\\.[0-9]+)?(?:\\s*[+\\-*/%]\\s*[0-9]+(?:\\.[0-9]+)?)+)")
            .find(normalized)
            ?: return null
        val expr = exprMatch.groupValues[1].replace("\\s+".toRegex(), "")
        return runCatching { evaluateSimple(expr) }.getOrNull()
    }

    private fun evaluateSimple(expr: String): Double {
        val tokens = mutableListOf<String>()
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            if (c.isDigit() || c == '.') {
                val start = i
                while (i < expr.length && (expr[i].isDigit() || expr[i] == '.')) i++
                tokens.add(expr.substring(start, i))
            } else if (c in listOf('+', '-', '*', '/', '%')) {
                tokens.add(c.toString())
                i++
            } else {
                i++
            }
        }
        if (tokens.isEmpty()) error("empty")

        // First pass: *, /, %
        val highPass = mutableListOf<String>()
        var idx = 0
        while (idx < tokens.size) {
            val t = tokens[idx]
            if ((t == "*" || t == "/" || t == "%") && highPass.isNotEmpty() && idx + 1 < tokens.size) {
                val left = highPass.removeAt(highPass.lastIndex).toDouble()
                val right = tokens[idx + 1].toDouble()
                val res = when (t) {
                    "*" -> left * right
                    "/" -> if (abs(right) < 1e-12) error("div0") else left / right
                    else -> if (abs(right) < 1e-12) error("mod0") else left % right
                }
                highPass.add(res.toString())
                idx += 2
            } else {
                highPass.add(t)
                idx++
            }
        }

        // Second pass: +, -
        var acc = highPass[0].toDouble()
        var j = 1
        while (j + 1 < highPass.size) {
            val op = highPass[j]
            val rhs = highPass[j + 1].toDouble()
            acc = if (op == "+") acc + rhs else acc - rhs
            j += 2
        }
        return acc
    }

    fun formatNumber(value: Double): String {
        val roundedLong = value.toLong()
        return if (abs(value - roundedLong.toDouble()) < 1e-9) {
            roundedLong.toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }
}

class OfflineBrainEngine(
    private val context: Context,
    private val offlineRepository: OfflineRepository
) {
    private val appContext = context.applicationContext

    suspend fun handleLocalQueryOrCommand(
        rawPrompt: String,
        isConnected: Boolean
    ): OfflineBrainResult {
        val clean = rawPrompt.trim()
        if (clean.isEmpty()) return OfflineBrainResult.NotHandled
        val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(clean)
        val asciiDigits = OfflineMathParser.normalizeDigits(clean)
        val lower = asciiDigits.lowercase(Locale.getDefault())

        // 1. Teach new offline Q&A: "শিখে রাখো প্রশ্ন: ... উত্তর: ..."
        TEACH_BN_REGEX.find(clean)?.let { m ->
            val q = m.groupValues[1].trim()
            val a = m.groupValues[2].trim()
            if (q.isNotEmpty() && a.isNotEmpty()) {
                offlineRepository.teachKnowledge(question = q, answer = a)
                return OfflineBrainResult.Answered(
                    "শিখে রেখেছি! \"$q\" জিজ্ঞেস করলে ইন্টারনেট ছাড়াই উত্তর দেব।"
                )
            }
        }
        TEACH_EN_REGEX.find(clean)?.let { m ->
            val q = m.groupValues[1].trim()
            val a = m.groupValues[2].trim()
            if (q.isNotEmpty() && a.isNotEmpty()) {
                offlineRepository.teachKnowledge(question = q, answer = a)
                return OfflineBrainResult.Answered(
                    "Learned offline! Whenever you ask \"$q\", I'll answer without internet."
                )
            }
        }

        // 2. Save Note offline: "মনে রাখো ..." / "নোট লেখো ..."
        SAVE_NOTE_REGEX.find(clean)?.let { m ->
            val body = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
            if (body.isNotEmpty()) {
                offlineRepository.saveNote(title = body.take(36), content = body)
                return OfflineBrainResult.Answered(
                    if (isBengali) "নোটটি অফলাইন ডেটাবেজে সেভ করেছি: \"$body\""
                    else "Saved to your offline notes: \"$body\""
                )
            }
        }

        // 3. List Notes offline
        if (SHOW_NOTES_REGEX.containsMatchIn(lower)) {
            val notes = offlineRepository.getNotesSync()
            val msg = if (notes.isEmpty()) {
                if (isBengali) "এখনো কোনো অফলাইন নোট সেভ নেই। \"মনে রাখো ...\" বললে সেভ হবে।"
                else "No offline notes yet. Say \"remember ...\" to save one."
            } else {
                val lines = notes.take(5).mapIndexed { i, n -> "${i + 1}. ${n.content}" }.joinToString("\n")
                if (isBengali) "তোমার সাম্প্রতিক নোটগুলো:\n$lines"
                else "Your recent offline notes:\n$lines"
            }
            return OfflineBrainResult.Answered(msg, openVaultTab = 0)
        }

        // 4. Expense / Income quick logging
        EXPENSE_LOG_REGEX.find(asciiDigits)?.let { m ->
            val amount = m.groupValues[1].toDoubleOrNull()
            val detail = m.groupValues[2].trim().ifEmpty { "দৈনিক খরচ" }
            if (amount != null && amount > 0.0) {
                offlineRepository.recordTransaction(
                    type = TransactionTypes.EXPENSE,
                    provider = "Cash",
                    recipient = detail,
                    amount = amount,
                    note = clean
                )
                return OfflineBrainResult.Answered(
                    if (isBengali) "${OfflineMathParser.formatNumber(amount)} টাকা খরচ ($detail) হিসাবে সেভ করেছি।"
                    else "Logged expense of ${OfflineMathParser.formatNumber(amount)} ($detail)."
                )
            }
        }

        INCOME_LOG_REGEX.find(asciiDigits)?.let { m ->
            val amount = m.groupValues[1].toDoubleOrNull()
            val detail = m.groupValues[2].trim().ifEmpty { "আয়" }
            if (amount != null && amount > 0.0) {
                offlineRepository.recordTransaction(
                    type = TransactionTypes.INCOME,
                    provider = "Cash",
                    recipient = detail,
                    amount = amount,
                    note = clean
                )
                return OfflineBrainResult.Answered(
                    if (isBengali) "${OfflineMathParser.formatNumber(amount)} টাকা আয় ($detail) হিসাবে যোগ করেছি।"
                    else "Logged income of ${OfflineMathParser.formatNumber(amount)} ($detail)."
                )
            }
        }

        // 5. Financial / Ledger summary query
        if (SHOW_LEDGER_REGEX.containsMatchIn(lower)) {
            val txs = offlineRepository.getTransactionsSync()
            return OfflineBrainResult.Answered(
                replyText = buildLedgerSummary(txs, isBengali),
                openVaultTab = 1
            )
        }

        // 6. Time / Date / Battery / Device storage status (always instant offline)
        if (TIME_QUERY_REGEX.containsMatchIn(lower)) {
            val now = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
            return OfflineBrainResult.Answered(
                if (isBengali) "এখন সময় $now।" else "The current time is $now."
            )
        }
        if (DATE_QUERY_REGEX.containsMatchIn(lower)) {
            val today = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
            return OfflineBrainResult.Answered(
                if (isBengali) "আজকের তারিখ: $today।" else "Today is $today."
            )
        }
        if (DEVICE_STATUS_REGEX.containsMatchIn(lower)) {
            return OfflineBrainResult.Answered(readDeviceStatusSummary(isBengali))
        }

        // 7. Instant Math Evaluation (online or offline)
        if (MATH_INTENT_HINT.containsMatchIn(lower) || !isConnected) {
            OfflineMathParser.tryEvaluateExpression(clean)?.let { result ->
                val formatted = OfflineMathParser.formatNumber(result)
                return OfflineBrainResult.Answered(
                    if (isBengali) "হিসাবের উত্তর: $formatted" else "Result: $formatted"
                )
            }
        }

        // 8. When offline, search local Room Knowledge Base + Notes + provide smart offline fallback
        if (!isConnected) {
            val knowledgeList = offlineRepository.getKnowledgeSync()
            val matchedKnowledge = findBestKnowledgeMatch(lower, knowledgeList)
            if (matchedKnowledge != null) {
                return OfflineBrainResult.Answered(
                    if (isBengali) matchedKnowledge.answerBn else matchedKnowledge.answerEn
                )
            }

            val notes = offlineRepository.getNotesSync()
            val matchedNote = findBestNoteMatch(lower, notes)
            if (matchedNote != null) {
                return OfflineBrainResult.Answered(
                    if (isBengali) "তোমার সেভ করা নোট থেকে পেলাম: ${matchedNote.content}"
                    else "From your saved notes: ${matchedNote.content}"
                )
            }

            return OfflineBrainResult.Answered(
                if (isBengali) {
                    "আমি এখন অফলাইন মোডে কাজ করছি। আমার অফলাইন ডেটাবেজে নোট (\"মনে রাখো ...\"), হিসাব (\"৩০০ টাকা খরচ\"), ফাইল/গ্যালারি ও গণিত সব সচল আছে; চাইলে \"শিখে রাখো প্রশ্ন: ... উত্তর: ...\" দিয়ে আমাকে নতুন উত্তর শেখাতে পারেন।"
                } else {
                    "I am running in Offline Mode. Offline notes, math, expense ledger, file manager, and phone controls work without internet—you can also teach me new answers anytime."
                }
            )
        }

        return OfflineBrainResult.NotHandled
    }

    private fun buildLedgerSummary(txs: List<OfflineTransactionEntity>, isBengali: Boolean): String {
        if (txs.isEmpty()) {
            return if (isBengali) "এখনো কোনো লেনদেন বা খরচের হিসাব লেখা হয়নি।"
            else "No offline transactions or expenses recorded yet."
        }
        val totalIncome = txs.filter { it.type == TransactionTypes.INCOME }.sumOf { it.amount }
        val totalExpense = txs.filter { it.type != TransactionTypes.INCOME }.sumOf { it.amount }
        val balance = totalIncome - totalExpense
        val recent = txs.take(3).joinToString("\n") { tx ->
            val sign = if (tx.type == TransactionTypes.INCOME) "+" else "-"
            "$sign${OfflineMathParser.formatNumber(tx.amount)} (${tx.provider} • ${tx.recipient})"
        }
        return if (isBengali) {
            "মোট আয়: ${OfflineMathParser.formatNumber(totalIncome)} টাকা, মোট খরচ/সেন্ড: ${OfflineMathParser.formatNumber(totalExpense)} টাকা (ব্যালেন্স: ${OfflineMathParser.formatNumber(balance)} টাকা)।\nসাম্প্রতিক:\n$recent"
        } else {
            "Income: ${OfflineMathParser.formatNumber(totalIncome)}, Outgoing: ${OfflineMathParser.formatNumber(totalExpense)}, Net: ${OfflineMathParser.formatNumber(balance)}.\nRecent:\n$recent"
        }
    }

    private fun readDeviceStatusSummary(isBengali: Boolean): String {
        val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryPct = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1

        val statFs = StatFs(Environment.getDataDirectory().path)
        val availGb = (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)

        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val freeRamMb = memInfo.availMem / (1024L * 1024L)

        val availStorageStr = String.format(Locale.US, "%.1f GB", availGb)
        return if (isBengali) {
            "ফোনের ব্যাটারি ${if (batteryPct >= 0) "$batteryPct%" else "অজানা"}, ফাঁকা স্টোরেজ $availStorageStr এবং ফ্রি র‍্যাম $freeRamMb MB।"
        } else {
            "Battery is ${if (batteryPct >= 0) "$batteryPct%" else "unknown"}, free storage is $availStorageStr, and available RAM is $freeRamMb MB."
        }
    }

    companion object {
        private val TEACH_BN_REGEX = Regex(
            "(?:শিখে\\s+রাখো|মনে\\s+গেঁথে\\s+নাও)\\s*প্রশ্ন\\s*[ঃ:\\-]\\s*(.+?)\\s+উত্তর\\s*[ঃ:\\-]\\s*(.+)$",
            RegexOption.IGNORE_CASE
        )
        private val TEACH_EN_REGEX = Regex(
            "^teach\\s+question\\s*:\\s*(.+?)\\s+answer\\s*:\\s*(.+)$",
            RegexOption.IGNORE_CASE
        )
        private val SAVE_NOTE_REGEX = Regex(
            "^(?:মনে\\s+রাখো|নোট\\s+লেখো|নোট\\s+করো|নোট\\s+সেভ\\s+করো)\\s*[,ঃ:\\-]?\\s*(.+)$|" +
                "^(?:remember\\s+that|save\\s+note|take\\s+a\\s+note|note\\s+down)\\s*[,:\\-]?\\s*(.+)$",
            RegexOption.IGNORE_CASE
        )
        private val SHOW_NOTES_REGEX = Regex(
            "(?:আমার\\s+নোট|নোটগুলো\\s+দেখাও|সব\\s+নোট|সেভ\\s+করা\\s+নোট)|\\b(?:show\\s+(?:my\\s+)?notes|list\\s+notes)\\b"
        )
        private val EXPENSE_LOG_REGEX = Regex(
            "(?:আজ\\s+|আমার\\s+)?(\\d+(?:\\.\\d+)?)\\s*(?:টাকা|taka|tk|bdt)\\s*(.+?)?\\s*(?:খরচ|ব্যয়|ব্যয়|expense|spent)\\b",
            RegexOption.IGNORE_CASE
        )
        private val INCOME_LOG_REGEX = Regex(
            "(?:আজ\\s+|আমার\\s+)?(\\d+(?:\\.\\d+)?)\\s*(?:টাকা|taka|tk|bdt)\\s*(.+?)?\\s*(?:আয়|আয়|ইনকাম|income|earned)\\b",
            RegexOption.IGNORE_CASE
        )
        private val SHOW_LEDGER_REGEX = Regex(
            "(?:মোট\\s+খরচ|খরচের\\s+হিসাব|হিসাব\\s+দেখাও|লেনদেন\\s+দেখাও|ব্যালেন্স\\s+কত)|\\b(?:expense\\s+summary|show\\s+ledger|total\\s+expense|my\\s+transactions)\\b"
        )
        private val TIME_QUERY_REGEX = Regex(
            "(?:এখন\\s+(?:সময়|সময়|কয়টা|কয়টা)\\s*(?:বাজে|কত)?)|\\b(?:what\\s+time\\s+is\\s+it|current\\s+time)\\b"
        )
        private val DATE_QUERY_REGEX = Regex(
            "(?:আজ(?:কে)?\\s+(?:কী|কি)\\s+বার|আজকের\\s+তারিখ)|\\b(?:what\\s+date\\s+is\\s+today|today'?s\\s+date)\\b"
        )
        private val DEVICE_STATUS_REGEX = Regex(
            "(?:ব্যাটারি\\s+কত|ফোনের\\s+স্টোরেজ|র‍্যাম\\s+কত|ডিভাইস\\s+স্ট্যাটাস)|\\b(?:battery\\s+level|device\\s+status|free\\s+storage)\\b"
        )
        private val MATH_INTENT_HINT = Regex(
            "(?:হিসাব|যোগ|বিয়োগ|বিয়োগ|গুণ|ভাগ|কত\\s+হয়|কত\\s+হয়)|\\b(?:calculate|math|sum|plus|minus|times|divided)\\b|[0-9]+\\s*[+\\-*/%]\\s*[0-9]+"
        )

        internal fun findBestKnowledgeMatch(
            normalizedQuery: String,
            items: List<OfflineKnowledgeEntity>
        ): OfflineKnowledgeEntity? {
            val tokens = normalizedQuery.split(Regex("[\\s,?।!.:;]+"))
                .map { it.trim() }
                .filter { it.length >= 2 }
                .toSet()
            if (tokens.isEmpty()) return null

            var bestItem: OfflineKnowledgeEntity? = null
            var bestScore = 0
            for (item in items) {
                val hay = "${item.keywords} ${item.question}".lowercase(Locale.getDefault())
                var score = 0
                if (hay.contains(normalizedQuery) || normalizedQuery.contains(item.question.lowercase(Locale.getDefault()))) {
                    score += 50
                }
                for (t in tokens) {
                    if (hay.contains(t)) score += 10
                }
                if (item.isUserTaught && score > 0) score += 15
                if (score > bestScore) {
                    bestScore = score
                    bestItem = item
                }
            }
            return if (bestScore >= 10) bestItem else null
        }

        internal fun findBestNoteMatch(
            normalizedQuery: String,
            notes: List<OfflineNoteEntity>
        ): OfflineNoteEntity? {
            val tokens = normalizedQuery.split(Regex("[\\s,?।!.:;]+"))
                .map { it.trim() }
                .filter { it.length >= 3 }
            if (tokens.isEmpty()) return null
            return notes.firstOrNull { note ->
                val text = "${note.title} ${note.content}".lowercase(Locale.getDefault())
                tokens.any { text.contains(it) }
            }
        }
    }
}
