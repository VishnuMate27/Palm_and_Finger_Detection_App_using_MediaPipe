package com.example.aiapplication.data

import androidx.room.*

@Entity(tableName = "scan_sessions")
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val handType: String,
    val timestamp: Long,
    val captureCount: Int
)

@Entity(
    tableName = "scan_captures",
    foreignKeys = [ForeignKey(
        entity = ScanSessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("sessionId")]
)
data class ScanCaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val captureType: String,
    val blurScore: Float,
    val brightnessScore: Float,
    val focusDistance: Float,
    val focalLength: Float,
    val apertureScore: Float,
    val lightCondition: String,
    val imagePath: String
)

data class SessionWithCaptures(
    @Embedded val session: ScanSessionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val captures: List<ScanCaptureEntity>
)