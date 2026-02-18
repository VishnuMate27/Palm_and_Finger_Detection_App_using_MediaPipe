package com.example.aiapplication.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanDao {

    @Insert
    suspend fun insertSession(session: ScanSessionEntity): Long

    @Insert
    suspend fun insertCaptures(captures: List<ScanCaptureEntity>)

    @Transaction
    @Query("SELECT * FROM scan_sessions ORDER BY timestamp DESC")
    fun getAllSessionsWithCaptures(): Flow<List<SessionWithCaptures>>

    @Transaction
    @Query("SELECT * FROM scan_sessions WHERE id = :sessionId")
    suspend fun getSessionWithCaptures(sessionId: Long): SessionWithCaptures?

    @Query("DELETE FROM scan_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)
}