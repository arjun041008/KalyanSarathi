/** The form's options and their order (single source of truth for the form). */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation

/**
 * Single source of truth for the form: which options exist and in what order.
 * Labels (English/Hindi) are looked up in the UI layer (ui/Labels.kt); values here are plain enums/strings
 * so the form logic stays testable on the JVM.
 */
object FormOptions {
    const val AGE_MIN = 0
    const val AGE_MAX = 120

    /** Canonical names (docs/ARCHITECTURE.md): 28 states then 8 union territories. */
    val STATES: List<String> = listOf(
        "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chhattisgarh", "Goa", "Gujarat",
        "Haryana", "Himachal Pradesh", "Jharkhand", "Karnataka", "Kerala", "Madhya Pradesh",
        "Maharashtra", "Manipur", "Meghalaya", "Mizoram", "Nagaland", "Odisha", "Punjab", "Rajasthan",
        "Sikkim", "Tamil Nadu", "Telangana", "Tripura", "Uttar Pradesh", "Uttarakhand", "West Bengal",
        "Andaman and Nicobar Islands", "Chandigarh", "Dadra and Nagar Haveli and Daman and Diu", "Delhi",
        "Jammu and Kashmir", "Ladakh", "Lakshadweep", "Puducherry"
    )

    val GENDERS: List<Gender> = listOf(Gender.MALE, Gender.FEMALE, Gender.OTHER)
    val CATEGORIES: List<Category> = listOf(Category.GENERAL, Category.OBC, Category.SC, Category.ST)
    val INCOME_RANGES: List<IncomeRange> = IncomeRange.entries
    val OCCUPATIONS: List<Occupation> = listOf(
        Occupation.FARMER, Occupation.DAILY_WAGE_WORKER, Occupation.SELF_EMPLOYED, Occupation.STUDENT,
        Occupation.SALARIED, Occupation.UNEMPLOYED, Occupation.HOMEMAKER, Occupation.RETIRED, Occupation.OTHER
    )
    val LIVING_AREAS: List<LivingArea> = listOf(LivingArea.RURAL, LivingArea.URBAN)
}
