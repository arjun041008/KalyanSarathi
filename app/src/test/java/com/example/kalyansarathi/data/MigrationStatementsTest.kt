/** Tests the migration SQL text against the current enums (no SQLite on the JVM). */
package com.example.kalyansarathi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The JVM test classpath has no SQLite, so this only checks the migration SQL text against the enums.
 * Executing it is covered by MigrationTest.
 */
class MigrationStatementsTest {
    private val sql = MIGRATION_1_2_STATEMENTS.joinToString("\n")

    @Test fun migrationIsFromOneToTwo() {
        assertEquals(1, MIGRATION_1_2.startVersion)
        assertEquals(2, MIGRATION_1_2.endVersion)
    }

    @Test fun nothingDestructiveExceptRebuildingProfiles() {
        val drops = MIGRATION_1_2_STATEMENTS.filter { it.trim().startsWith("DROP", ignoreCase = true) }
        assertEquals(listOf("DROP TABLE user_profiles"), drops)
        assertTrue("chat_messages untouched", "chat_messages" !in sql)
    }

    @Test fun everyTargetEnumNameAppearsInTheSql() {
        for (b in IncomeRange.entries.filter { it != IncomeRange.MORE_THAN_50000 }) assertTrue(b.name, "'${b.name}'" in sql)
        for (c in listOf(Category.SC, Category.ST, Category.OBC, Category.GENERAL)) assertTrue(c.name, "'${c.name}'" in sql)
        for (o in listOf(Occupation.DAILY_WAGE_WORKER, Occupation.SELF_EMPLOYED, Occupation.STUDENT, Occupation.SALARIED, Occupation.OTHER)) assertTrue(o.name, "'${o.name}'" in sql)
    }

    @Test fun everyOldIncomeValueIsMapped() {
        for (old in listOf("LESS_THAN_5000", "BETWEEN_5000_10000", "BETWEEN_10000_25000", "BETWEEN_25000_50000", "MORE_THAN_50000"))
            assertTrue(old, "'$old'" in sql)
    }

    @Test fun newProfileTableHasNoPhoneOrCustomColumns() {
        val create = MIGRATION_1_2_STATEMENTS.first()
        assertTrue("phoneNumber" !in create)
        assertTrue("custom" !in create)
        assertTrue("monthlyIncome" in create && "category" in create)
    }

    @Test fun sessionsGetNewColumns() {
        assertTrue("ALTER TABLE chat_sessions ADD COLUMN schemeIds" in sql)
        assertTrue("ALTER TABLE chat_sessions ADD COLUMN conditionAnswers" in sql)
    }

    @Test fun migrationThreeToFourOnlyAddsTheCitedIdsColumn() {
        assertEquals(3, MIGRATION_3_4.startVersion)
        assertEquals(4, MIGRATION_3_4.endVersion)
        assertEquals(listOf("ALTER TABLE chat_messages ADD COLUMN citedIds TEXT NOT NULL DEFAULT ''"), MIGRATION_3_4_STATEMENTS)
    }

    @Test fun migrationTwoToThreeOnlyAddsTheAdviceColumn() {
        assertEquals(2, MIGRATION_2_3.startVersion)
        assertEquals(3, MIGRATION_2_3.endVersion)
        assertEquals(listOf("ALTER TABLE chat_sessions ADD COLUMN adviceJson TEXT NOT NULL DEFAULT ''"), MIGRATION_2_3_STATEMENTS)
    }

    @Test fun migrationFourToFiveOnlyAddsTheWebColumn() {
        assertEquals(4, MIGRATION_4_5.startVersion)
        assertEquals(5, MIGRATION_4_5.endVersion)
        assertEquals(listOf("ALTER TABLE chat_messages ADD COLUMN webJson TEXT NOT NULL DEFAULT ''"), MIGRATION_4_5_STATEMENTS)
    }
}
