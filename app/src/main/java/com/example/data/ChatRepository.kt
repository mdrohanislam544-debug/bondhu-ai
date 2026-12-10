package com.example.data

import com.example.ai.ChatTurn
import com.example.data.local.ChatMessageDao
import com.example.data.local.ChatMessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class ChatRepository(private val chatMessageDao: ChatMessageDao) {

    val messagesFlow: Flow<List<ChatTurn>> = chatMessageDao.getAllMessages().map { entities ->
        entities.map { entity ->
            ChatTurn(
                id = entity.id,
                isUser = entity.isUser,
                text = entity.text,
                isStreaming = false,
                createdAt = entity.createdAt,
                imagePath = entity.imagePath
            )
        }
    }

    suspend fun saveTurn(turn: ChatTurn, createdAt: Long = System.currentTimeMillis()) {
        withContext(Dispatchers.IO) {
            chatMessageDao.insertMessage(
                ChatMessageEntity(
                    id = turn.id,
                    isUser = turn.isUser,
                    text = turn.text,
                    createdAt = createdAt,
                    imagePath = turn.imagePath
                )
            )
        }
    }

    suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            chatMessageDao.clearAll()
        }
    }
}
