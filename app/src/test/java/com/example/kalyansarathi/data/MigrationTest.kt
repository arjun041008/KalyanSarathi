/** A hand-built v1 database opens through every Room migration (Robolectric supplies Android and SQLite). */
package com.example.kalyansarathi.data

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Builds a v1 database file by hand (exportSchema is false, so no exported v1 schema exists), then opens it
 * through Room with every migration (1->2->3->4->5). A plain Application is used so the app's own start-up does not run.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MigrationTest {
    private val name = "migration-test.db"
    private lateinit var context: Context

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(name)
        val path = context.getDatabasePath(name)
        path.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(path, null)
        db.execSQL("CREATE TABLE user_profiles (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, phoneNumber TEXT NOT NULL, gender TEXT NOT NULL, customGender TEXT NOT NULL, livingArea TEXT NOT NULL, customLivingArea TEXT NOT NULL, occupation TEXT NOT NULL, customOccupation TEXT NOT NULL, age INTEGER NOT NULL, caste TEXT NOT NULL, customCaste TEXT NOT NULL, state TEXT NOT NULL, isMinorityReligion INTEGER NOT NULL, customMinorityReligion TEXT NOT NULL, monthlyIncome TEXT NOT NULL, customIncome TEXT NOT NULL, preferredLanguage TEXT NOT NULL, timestamp INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE chat_messages (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, userProfileId INTEGER NOT NULL, message TEXT NOT NULL, isFromUser INTEGER NOT NULL, timestamp INTEGER NOT NULL, language TEXT NOT NULL)")
        db.execSQL("CREATE TABLE chat_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, userProfileId INTEGER NOT NULL, title TEXT NOT NULL, timestamp INTEGER NOT NULL, language TEXT NOT NULL)")
        db.execSQL("INSERT INTO user_profiles VALUES (1,'9999999999','FEMALE','','RURAL','','DAILY_WAGE_LABOR','',34,'SCHEDULED_CASTE','','Bihar',1,'','BETWEEN_10000_25000','','HINDI',1000)")
        db.execSQL("INSERT INTO chat_messages VALUES (1,1,'hello',1,1000,'HINDI')")
        db.execSQL("INSERT INTO chat_sessions VALUES (1,1,'Old session',1000,'HINDI')")
        db.version = 1
        db.close()
    }

    @After fun tearDown() { context.deleteDatabase(name) }

    @Test fun v1DataSurvivesMigration() = runBlocking {
        val db = Room.databaseBuilder(context, KalyanSarathiDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            val raw = db.openHelper.writableDatabase
            raw.query("SELECT state, age, category, monthlyIncome, occupation, isMinority, preferredLanguage FROM user_profiles WHERE id = 1").use {
                it.moveToFirst()
                assertEquals("Bihar", it.getString(0))
                assertEquals(34, it.getInt(1))
                assertEquals(Category.SC.name, it.getString(2))
                assertEquals(IncomeRange.BETWEEN_10000_25000.name, it.getString(3))
                assertEquals(Occupation.DAILY_WAGE_WORKER.name, it.getString(4))
                assertEquals(1, it.getInt(5))
                assertEquals("HINDI", it.getString(6))
            }
            raw.query("SELECT title, schemeIds, conditionAnswers FROM chat_sessions WHERE id = 1").use {
                it.moveToFirst()
                assertEquals("Old session", it.getString(0))
                assertEquals("", it.getString(1))
                assertEquals("", it.getString(2))
            }
            raw.query("SELECT message, citedIds FROM chat_messages WHERE id = 1").use {
                it.moveToFirst(); assertEquals("hello", it.getString(0)); assertEquals("", it.getString(1))
            }
        } finally { db.close() }
    }
}
