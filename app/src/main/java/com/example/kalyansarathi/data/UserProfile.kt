/** The stored form answers ([UserProfile]) and the option enums (gender, category, income band, ...). */
package com.example.kalyansarathi.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The short eligibility form, as stored on the device (Room table user_profiles).
 * No phone number and no free-text "custom" fields: every field is a fixed option the rule filter understands.
 * Build the retrieval input with `toApplicant()` (see SessionCodec.kt).
 */
@Entity(tableName = "user_profiles")
data class UserProfile(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val state: String = "",              // canonical English name, see FormOptions.STATES
    val age: Int = 0,
    val gender: Gender = Gender.MALE,
    val category: Category = Category.GENERAL,
    val monthlyIncome: IncomeRange = IncomeRange.LESS_THAN_5000,   // monthly household income (rupees)
    val occupation: Occupation = Occupation.OTHER,
    val livingArea: LivingArea = LivingArea.RURAL,
    val isMinority: Boolean = false,
    val preferredLanguage: Language = Language.ENGLISH,
    val timestamp: Long = System.currentTimeMillis()
)

enum class Gender { MALE, FEMALE, OTHER }

enum class LivingArea { RURAL, URBAN }

/** Stored by name in Room, so adding a value needs no migration (renaming one does). */
enum class Occupation {
    FARMER, DAILY_WAGE_WORKER, SELF_EMPLOYED, STUDENT, SALARIED, UNEMPLOYED, HOMEMAKER, RETIRED, OTHER
}

enum class Category { GENERAL, OBC, SC, ST }

/**
 * The app's original MONTHLY household income buckets (<5000, 5000-10,000, 10,000-25,000, 25,000-50,000, >50,000).
 * minInr/maxInr are the ANNUAL range the rule filter uses (monthly x 12, docs/ARCHITECTURE.md "Income");
 * `maxInr == null` means no upper limit. Do not change the buckets.
 */
enum class IncomeRange(val minInr: Long, val maxInr: Long?) {
    LESS_THAN_5000(0, 59_999),
    BETWEEN_5000_10000(60_000, 120_000),
    BETWEEN_10000_25000(120_000, 300_000),
    BETWEEN_25000_50000(300_000, 600_000),
    MORE_THAN_50000(600_000, null)
}

enum class Language { ENGLISH, HINDI }
