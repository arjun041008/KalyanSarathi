/** Room database definition (version 5) and its singleton builder with explicit migrations only. */
package com.example.kalyansarathi.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Room database holding saved profiles, chat messages and search sessions. */
@Database(
    entities = [UserProfile::class, ChatMessage::class, ChatSession::class],
    version = 5,
    exportSchema = false
)
abstract class KalyanSarathiDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun chatSessionDao(): ChatSessionDao

    companion object {
        @Volatile
        private var INSTANCE: KalyanSarathiDatabase? = null

        /** The single database instance (explicit migrations only, never destructive). */
        fun getDatabase(context: Context): KalyanSarathiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KalyanSarathiDatabase::class.java,
                    "kalyan_sarathi_database"
                )
                    // Explicit migration only: never wipe a user's saved searches.
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

