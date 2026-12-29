/** Room schema migrations v1 to v5; the SQL lives in lists so a JVM test can check it. */
package com.example.kalyansarathi.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * DB v1 -> v2.
 *  - user_profiles is rebuilt (SQLite cannot drop columns portably on old Android): phoneNumber and the
 *    custom* columns go away, caste -> category (monthlyIncome keeps its name and values).
 *  - chat_sessions gets schemeIds + conditionAnswers so history can reopen the results.
 *
 * Old values are mapped best effort (the SQL lives in this list so a test can run it on a plain SQLite DB):
 *  monthlyIncome: the v1 enum (IncomeRange) is unchanged in v2, so values are copied as-is. Any unexpected value
 *             falls back to LESS_THAN_5000.
 *  caste:     SCHEDULED_CASTE -> SC, SCHEDULED_TRIBE -> ST, BACKWARD_CASTE / OTHER_BACKWARD_CASTE -> OBC,
 *             GENERAL_CATEGORY / OTHER_CASTE / anything else -> GENERAL
 *  occupation: DAILY_WAGE_LABOR -> DAILY_WAGE_WORKER, ENTREPRENEUR / INFORMAL_SECTOR -> SELF_EMPLOYED,
 *             STUDENT -> STUDENT, EMPLOYED -> SALARIED, anything else -> OTHER
 */
val MIGRATION_1_2_STATEMENTS: List<String> = listOf(
    """CREATE TABLE user_profiles_new (
        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        state TEXT NOT NULL,
        age INTEGER NOT NULL,
        gender TEXT NOT NULL,
        category TEXT NOT NULL,
        monthlyIncome TEXT NOT NULL,
        occupation TEXT NOT NULL,
        livingArea TEXT NOT NULL,
        isMinority INTEGER NOT NULL,
        preferredLanguage TEXT NOT NULL,
        timestamp INTEGER NOT NULL
    )""",
    """INSERT INTO user_profiles_new
        (id, state, age, gender, category, monthlyIncome, occupation, livingArea, isMinority, preferredLanguage, timestamp)
        SELECT id, state, age, gender,
          CASE caste
            WHEN 'SCHEDULED_CASTE' THEN 'SC'
            WHEN 'SCHEDULED_TRIBE' THEN 'ST'
            WHEN 'BACKWARD_CASTE' THEN 'OBC'
            WHEN 'OTHER_BACKWARD_CASTE' THEN 'OBC'
            ELSE 'GENERAL' END,
          CASE WHEN monthlyIncome IN ('LESS_THAN_5000', 'BETWEEN_5000_10000', 'BETWEEN_10000_25000',
                                      'BETWEEN_25000_50000', 'MORE_THAN_50000')
               THEN monthlyIncome ELSE 'LESS_THAN_5000' END,
          CASE occupation
            WHEN 'DAILY_WAGE_LABOR' THEN 'DAILY_WAGE_WORKER'
            WHEN 'ENTREPRENEUR' THEN 'SELF_EMPLOYED'
            WHEN 'INFORMAL_SECTOR' THEN 'SELF_EMPLOYED'
            WHEN 'STUDENT' THEN 'STUDENT'
            WHEN 'EMPLOYED' THEN 'SALARIED'
            ELSE 'OTHER' END,
          livingArea, isMinorityReligion, preferredLanguage, timestamp
        FROM user_profiles""",
    "DROP TABLE user_profiles",
    "ALTER TABLE user_profiles_new RENAME TO user_profiles",
    "ALTER TABLE chat_sessions ADD COLUMN schemeIds TEXT NOT NULL DEFAULT ''",
    "ALTER TABLE chat_sessions ADD COLUMN conditionAnswers TEXT NOT NULL DEFAULT ''"
)

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2_STATEMENTS.forEach { db.execSQL(it) }
    }
}

/** DB v2 -> v3: saved searches also keep the generated advice (empty for older rows). Nothing is dropped or rebuilt. */
val MIGRATION_2_3_STATEMENTS: List<String> = listOf(
    "ALTER TABLE chat_sessions ADD COLUMN adviceJson TEXT NOT NULL DEFAULT ''"
)

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_2_3_STATEMENTS.forEach { db.execSQL(it) }
    }
}

/** DB v3 -> v4: saved chat answers also keep the ids of the schemes they cited (empty for older rows). Nothing is dropped. */
val MIGRATION_3_4_STATEMENTS: List<String> = listOf(
    "ALTER TABLE chat_messages ADD COLUMN citedIds TEXT NOT NULL DEFAULT ''"
)

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_3_4_STATEMENTS.forEach { db.execSQL(it) }
    }
}

/** DB v4 -> v5: saved chat answers also keep their internet part (empty for older rows). Nothing is dropped. */
val MIGRATION_4_5_STATEMENTS: List<String> = listOf(
    "ALTER TABLE chat_messages ADD COLUMN webJson TEXT NOT NULL DEFAULT ''"
)

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_4_5_STATEMENTS.forEach { db.execSQL(it) }
    }
}
