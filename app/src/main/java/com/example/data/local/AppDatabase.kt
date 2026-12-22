package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PersonEntity::class,
        DailyProgressLogEntity::class,
        ForgettingPointEntity::class,
        NawawiMemorizationEntity::class,
        TasbeehLogEntity::class,
        FavoriteBookEntity::class,
        UserDhikrEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao
    abstract fun dailyProgressDao(): DailyProgressDao
    abstract fun forgettingPointDao(): ForgettingPointDao
    abstract fun nawawiMemorizationDao(): NawawiMemorizationDao
    abstract fun tasbeehDao(): TasbeehDao
    abstract fun favoriteBookDao(): FavoriteBookDao
    abstract fun userDhikrDao(): UserDhikrDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mueen_alhafiz.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
