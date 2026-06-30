package com.example.ainotetakerwithtranslation.data.repository

import com.example.ainotetakerwithtranslation.data.local.RecordingDao
import com.example.ainotetakerwithtranslation.data.local.RecordingEntity
import kotlinx.coroutines.flow.Flow

class RecordingRepository(private val recordingDao: RecordingDao) {

    fun getAllRecordings(): Flow<List<RecordingEntity>> =
        recordingDao.getAllRecordings()

    fun getRecordingById(id: Long): Flow<RecordingEntity?> =
        recordingDao.getRecordingById(id)

    suspend fun insertRecording(recording: RecordingEntity): Long =
        recordingDao.insertRecording(recording)

    suspend fun updateRecording(recording: RecordingEntity) {
        recordingDao.updateRecording(recording)
    }

    suspend fun deleteRecording(recording: RecordingEntity) {
        recordingDao.deleteRecording(recording)
    }
}
