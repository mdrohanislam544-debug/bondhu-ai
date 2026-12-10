package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "offline_notes")
data class OfflineNoteEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val category: String = "General",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_transactions")
data class OfflineTransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val type: String, // EXPENSE, INCOME, MFS_SEND
    val provider: String, // Cash, bKash, Nagad, Rocket, Upay, Bank
    val recipient: String,
    val amount: Double,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_knowledge")
data class OfflineKnowledgeEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val keywords: String,
    val question: String,
    val answerBn: String,
    val answerEn: String,
    val category: String = "General",
    val isUserTaught: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
