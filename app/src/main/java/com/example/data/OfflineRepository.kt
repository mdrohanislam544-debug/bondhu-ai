package com.example.data

import com.example.data.local.OfflineKnowledgeDao
import com.example.data.local.OfflineKnowledgeEntity
import com.example.data.local.OfflineNoteDao
import com.example.data.local.OfflineNoteEntity
import com.example.data.local.OfflineTransactionDao
import com.example.data.local.OfflineTransactionEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

object TransactionTypes {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
    const val MFS_SEND = "MFS_SEND"
}

class OfflineRepository(
    private val noteDao: OfflineNoteDao,
    private val transactionDao: OfflineTransactionDao,
    private val knowledgeDao: OfflineKnowledgeDao
) {
    val notesFlow: Flow<List<OfflineNoteEntity>> = noteDao.observeAll()
    val transactionsFlow: Flow<List<OfflineTransactionEntity>> = transactionDao.observeAll()
    val knowledgeFlow: Flow<List<OfflineKnowledgeEntity>> = knowledgeDao.observeAll()

    suspend fun ensureSeeded() {
        if (knowledgeDao.count() == 0) {
            knowledgeDao.insertAllIgnore(DEFAULT_OFFLINE_KNOWLEDGE)
        }
    }

    suspend fun saveNote(title: String, content: String, category: String = "Personal") {
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) return
        val cleanTitle = title.trim().ifEmpty { cleanContent.take(32) }
        noteDao.upsert(
            OfflineNoteEntity(
                id = UUID.randomUUID().toString(),
                title = cleanTitle,
                content = cleanContent,
                category = category,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getNotesSync(): List<OfflineNoteEntity> = noteDao.getAllSync()

    suspend fun deleteNote(id: String) {
        noteDao.deleteById(id)
    }

    suspend fun recordTransaction(
        type: String,
        provider: String,
        recipient: String,
        amount: Double,
        note: String = ""
    ) {
        if (amount <= 0.0) return
        transactionDao.insert(
            OfflineTransactionEntity(
                id = UUID.randomUUID().toString(),
                type = type,
                provider = provider.ifBlank { "Cash" },
                recipient = recipient.ifBlank { "Self" },
                amount = amount,
                note = note.trim(),
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getTransactionsSync(): List<OfflineTransactionEntity> = transactionDao.getAllSync()

    suspend fun deleteTransaction(id: String) {
        transactionDao.deleteById(id)
    }

    suspend fun clearTransactions() {
        transactionDao.clearAll()
    }

    suspend fun teachKnowledge(question: String, answer: String, keywords: String = question) {
        val q = question.trim()
        val a = answer.trim()
        if (q.isEmpty() || a.isEmpty()) return
        knowledgeDao.upsert(
            OfflineKnowledgeEntity(
                id = UUID.randomUUID().toString(),
                keywords = keywords.trim().ifEmpty { q },
                question = q,
                answerBn = a,
                answerEn = a,
                category = "Taught",
                isUserTaught = true,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getKnowledgeSync(): List<OfflineKnowledgeEntity> {
        ensureSeeded()
        return knowledgeDao.getAllSync()
    }

    suspend fun deleteKnowledge(id: String) {
        knowledgeDao.deleteById(id)
    }

    companion object {
        val DEFAULT_OFFLINE_KNOWLEDGE = listOf(
            OfflineKnowledgeEntity(
                id = "seed_bd_emergency",
                keywords = "emergency helpline police fire ambulance 999 109 16263 জরুরি পুলিশ অ্যাম্বুলেন্স হেল্পলাইন",
                question = "বাংলাদেশ জরুরি হেল্পলাইন নম্বর (Emergency Numbers)",
                answerBn = "বাংলাদেশের জরুরি হেল্পলাইন: জাতীয় জরুরি সেবা ৯৯৯, স্বাস্থ্য বাতায়ন ১৬২৬৩, নারী ও শিশু সহায়তা ১০৯, সরকারি তথ্য সেবা ৩৩৩, ফায়ার সার্ভিস ১৬১৬৩।",
                answerEn = "Bangladesh Emergency Helplines: National Emergency 999, Health Line 16263, Women & Child Support 109, National Info 333, Fire Service 16163.",
                category = "Emergency",
                isUserTaught = false
            ),
            OfflineKnowledgeEntity(
                id = "seed_mfs_ussd",
                keywords = "bkash nagad rocket upay ussd বিকাশ নগদ রকেট উপায় কোড টাকা send money",
                question = "বিকাশ, নগদ, রকেট ও উপায় অফিসিয়াল USSD কোড",
                answerBn = "অফিসিয়াল USSD ডায়াল কোড: বিকাশ *247#, নগদ *167#, রকেট *322#, উপায় *268#। কখনো কারো সাথে PIN বা OTP শেয়ার করবেন না।",
                answerEn = "Official MFS USSD codes: bKash *247#, Nagad *167#, Rocket *322#, Upay *268#. Never share your PIN or OTP with anyone.",
                category = "Finance",
                isUserTaught = false
            ),
            OfflineKnowledgeEntity(
                id = "seed_business_profit",
                keywords = "business profit loss margin markup formula ব্যবসা লাভ ক্ষতি মার্জিন হিসাব দোকান",
                question = "ব্যবসার লাভ-ক্ষতি ও মার্জিন হিসাবের নিয়ম",
                answerBn = "দৈনিক নিট লাভ = মোট বিক্রি - (ক্রয়মূল্য + দোকান ভাড়া/খরচ + ডেলিভারি)। প্রফিট মার্জিন (%) = (নিট লাভ / মোট বিক্রি) × ১০০। প্রতিদিন আয়-ব্যয় Bondhu Ledger-এ লিখে রাখুন।",
                answerEn = "Net Profit = Revenue - (Cost + Operating Expenses). Profit Margin (%) = (Net Profit / Revenue) x 100. Log daily sales and expenses in the Bondhu Ledger.",
                category = "Business",
                isUserTaught = false
            ),
            OfflineKnowledgeEntity(
                id = "seed_html_starter",
                keywords = "html website landing page code template ওয়েবসাইট কোড এইচটিএমএল",
                question = "অফলাইন HTML ওয়েবসাইট টেমপ্লেট",
                answerBn = "অফলাইন HTML স্টার্টার:\n```html\n<!DOCTYPE html>\n<html lang=\"bn\">\n<head>\n  <meta charset=\"UTF-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n  <title>My Website</title>\n  <style>body{font-family:sans-serif;background:#07131A;color:#E6F7FF;padding:24px;}</style>\n</head>\n<body>\n  <h1>স্বাগতম!</h1>\n  <p>এটি Bondhu AI অফলাইন টেমপ্লেট।</p>\n</body>\n</html>\n```",
                answerEn = "Offline HTML starter:\n```html\n<!DOCTYPE html>\n<html><head><meta charset=\"UTF-8\"><title>My Site</title></head><body><h1>Welcome</h1></body></html>\n```",
                category = "Coding",
                isUserTaught = false
            ),
            OfflineKnowledgeEntity(
                id = "seed_offline_commands",
                keywords = "offline commands voice help অফলাইন কমান্ড কী কী পারে ভয়েস নোট ফাইল",
                question = "ইন্টারনেট ছাড়া Bondhu AI কী কী করতে পারে?",
                answerBn = "অফলাইনেই পারবেন: ১) গণিত ও শতাংশ হিসাব, ২) নোট সেভ/দেখা (\"মনে রাখো ...\"), ৩) আয়-ব্যয় ও বিকাশ/নগদ হিসাব (\"আজ ৩০০ টাকা খরচ\"), ৪) ফোনের ভলিউম/টর্চ/অ্যালার্ম/কল/অ্যাপ ওপেন, ৫) ব্যক্তিগত ফোল্ডার ও ভল্টে ফাইল তৈরি, এডিট ও ডিলিট, ৬) কাস্টম তথ্য শেখানো (\"শিখে রাখো প্রশ্ন: ... উত্তর: ...\").",
                answerEn = "Works 100% offline: 1) Math calculations, 2) Personal Notes, 3) Expense & MFS ledger, 4) Phone controls/alarms/calls/apps, 5) Vault & linked folder file editing, 6) Teachable offline knowledge.",
                category = "Guide",
                isUserTaught = false
            )
        )
    }
}
