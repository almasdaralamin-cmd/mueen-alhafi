package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {
    @Query("SELECT * FROM persons ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM persons WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PersonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(person: PersonEntity): Long

    @Update
    suspend fun update(person: PersonEntity)

    @Query("DELETE FROM persons WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DailyProgressDao {
    @Query("SELECT * FROM daily_progress_logs WHERE dateEpochDay = :epochDay")
    fun observeByDay(epochDay: Long): Flow<List<DailyProgressLogEntity>>

    @Query("SELECT * FROM daily_progress_logs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<DailyProgressLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: DailyProgressLogEntity): Long
}

@Dao
interface ForgettingPointDao {
    @Query("SELECT * FROM forgetting_points ORDER BY resolved ASC, createdAt DESC")
    fun observeAll(): Flow<List<ForgettingPointEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(point: ForgettingPointEntity): Long

    @Query("UPDATE forgetting_points SET resolved = :resolved WHERE id = :id")
    suspend fun setResolved(id: Long, resolved: Boolean)

    @Query("DELETE FROM forgetting_points WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface NawawiMemorizationDao {
    @Query("SELECT * FROM nawawi_memorization WHERE isMemorized = 1")
    fun observeAllMemorized(): Flow<List<NawawiMemorizationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NawawiMemorizationEntity)
}

@Dao
interface TasbeehDao {
    @Query("SELECT * FROM tasbeeh_logs WHERE phraseId = :phraseId AND dateEpochDay = :epochDay LIMIT 1")
    suspend fun getTodayRecord(phraseId: String, epochDay: Long): TasbeehLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TasbeehLogEntity)
}

@Dao
interface FavoriteBookDao {
    @Query("SELECT * FROM favorite_books ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<FavoriteBookEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteBookEntity): Long

    @Query("DELETE FROM favorite_books WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface UserDhikrDao {
    @Query("SELECT * FROM user_dhikrs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<UserDhikrEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: UserDhikrEntity): Long

    @Update
    suspend fun update(entity: UserDhikrEntity)

    @Query("DELETE FROM user_dhikrs WHERE id = :id")
    suspend fun deleteById(id: Long)
}


