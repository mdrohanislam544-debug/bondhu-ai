package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineNoteDao {
    @Query("SELECT * FROM offline_notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<OfflineNoteEntity>>

    @Query("SELECT * FROM offline_notes ORDER BY updatedAt DESC")
    suspend fun getAllSync(): List<OfflineNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: OfflineNoteEntity)

    @Query("DELETE FROM offline_notes WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface OfflineTransactionDao {
    @Query("SELECT * FROM offline_transactions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<OfflineTransactionEntity>>

    @Query("SELECT * FROM offline_transactions ORDER BY createdAt DESC")
    suspend fun getAllSync(): List<OfflineTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tx: OfflineTransactionEntity)

    @Query("DELETE FROM offline_transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM offline_transactions")
    suspend fun clearAll()
}

@Dao
interface OfflineKnowledgeDao {
    @Query("SELECT * FROM offline_knowledge ORDER BY isUserTaught DESC, updatedAt DESC")
    fun observeAll(): Flow<List<OfflineKnowledgeEntity>>

    @Query("SELECT * FROM offline_knowledge")
    suspend fun getAllSync(): List<OfflineKnowledgeEntity>

    @Query("SELECT COUNT(*) FROM offline_knowledge")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: OfflineKnowledgeEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<OfflineKnowledgeEntity>)

    @Query("DELETE FROM offline_knowledge WHERE id = :id")
    suspend fun deleteById(id: String)
}
