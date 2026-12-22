package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "persons")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val categoryCode: String,
    val dailyMemTarget: Int,
    val dailyRevTarget: Int,
    val totalMemPages: Int = 0,
    val totalRevPages: Int = 0,
    val streakDays: Int = 0,
    val lastActivityEpochDay: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "daily_progress_logs",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("personId"), Index("dateEpochDay")]
)
data class DailyProgressLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val personId: Long,
    val dateEpochDay: Long,
    val memorizedPages: Int,
    val reviewedPages: Int,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "forgetting_points",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("personId")]
)
data class ForgettingPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val personId: Long,
    val locationText: String,
    val mistakeType: String,
    val resolved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "nawawi_memorization",
    primaryKeys = ["hadithNumber", "personId"],
    indices = [Index("personId")]
)
data class NawawiMemorizationEntity(
    val hadithNumber: Int,
    val personId: Long,
    val isMemorized: Boolean,
    val memorizedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tasbeeh_logs",
    indices = [Index("dateEpochDay"), Index("phraseId")]
)
data class TasbeehLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val phraseId: String,
    val dateEpochDay: Long,
    val count: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorite_books")
data class FavoriteBookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val author: String,
    val url: String,
    val sourceReference: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_dhikrs")
data class UserDhikrEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val text: String,
    val bookName: String,
    val hadithOrPage: String,
    val reviewUrl: String,
    val hadithGrade: String,
    val gradedBy: String,
    val userConfirmedReview: Boolean,
    val statusCode: String,
    val createdAt: Long = System.currentTimeMillis()
)


