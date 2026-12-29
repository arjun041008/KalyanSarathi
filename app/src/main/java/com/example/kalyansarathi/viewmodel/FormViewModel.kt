/**
 * Form logic, split so tests need no Android:
 *  - FormState: immutable answers. Reducer functions (withState, withAge, ...) return a new state.
 *  - FormState.errors(): fields still missing/invalid. FormState.toProfile(language): UserProfile or null.
 *  - parseAge(text): Int? (accepts Latin and Devanagari digits, 0..120, else null).
 *  - FormViewModel: holds the state in a StateFlow; submit(language) turns on error display and returns the
 *    profile only when everything is valid. The state survives going back from Results to edit answers.
 */
package com.example.kalyansarathi.viewmodel

import androidx.lifecycle.ViewModel
import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation
import com.example.kalyansarathi.data.UserProfile
import com.example.kalyansarathi.data.answersKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class FormField { STATE, AGE, GENDER, CATEGORY, INCOME, OCCUPATION, LIVING_AREA, MINORITY }

/** Number of questions on the form (used for the progress bar). */
const val FORM_FIELD_COUNT = 8

data class FormState(
    val state: String? = null,
    val ageText: String = "",
    val gender: Gender? = null,
    val category: Category? = null,
    val income: IncomeRange? = null,
    val occupation: Occupation? = null,
    val livingArea: LivingArea? = null,
    val minority: Boolean? = null,
    /** Errors are only shown after the first submit attempt. */
    val showErrors: Boolean = false,
    /** The answers last searched (submitted, or loaded from a saved search); null if none yet. */
    val searched: UserProfile? = null
) {
    fun withState(value: String) = copy(state = value)
    fun withAge(text: String): FormState {
        // Trim and drop leading zeros first so "0012" is 12. One extra character is kept so a too long
        // paste like "1200" stays invalid instead of being cut into another age.
        val trimmed = text.trim()
        val noZeros = trimmed.dropWhile { Character.digit(it, 10) == 0 }
        val clean = if (noZeros.isEmpty() && trimmed.isNotEmpty()) trimmed.take(1) else noZeros
        return copy(ageText = clean.take(4))
    }
    fun withGender(value: Gender) = copy(gender = value)
    fun withCategory(value: Category) = copy(category = value)
    fun withIncome(value: IncomeRange) = copy(income = value)
    fun withOccupation(value: Occupation) = copy(occupation = value)
    fun withLivingArea(value: LivingArea) = copy(livingArea = value)
    fun withMinority(value: Boolean) = copy(minority = value)

    /** Fields that are still missing or invalid (shown only after a submit, see [visibleErrors]). */
    fun errors(): Set<FormField> = buildSet {
        if (state !in FormOptions.STATES) add(FormField.STATE)
        if (parseAge(ageText) == null) add(FormField.AGE)
        if (gender == null) add(FormField.GENDER)
        if (category == null) add(FormField.CATEGORY)
        if (income == null) add(FormField.INCOME)
        if (occupation == null) add(FormField.OCCUPATION)
        if (livingArea == null) add(FormField.LIVING_AREA)
        if (minority == null) add(FormField.MINORITY)
    }

    /** Errors to draw: none before the first submit; after it, exactly the fields that are still invalid. */
    fun visibleErrors(): Set<FormField> = if (showErrors) errors() else emptySet()

    /** True once any question has been touched (used to confirm before discarding). */
    fun isStarted(): Boolean =
        state != null || ageText.isNotBlank() || gender != null || category != null || income != null ||
            occupation != null || livingArea != null || minority != null

    /**
     * True when going back would lose answers: something is filled in that has not been searched yet. After a search
     * (which saves the answers to history) or when editing a saved search without changes, nothing would be lost.
     */
    fun needsDiscardConfirm(): Boolean {
        if (!isStarted()) return false
        val saved = searched ?: return true
        return toProfile(Language.ENGLISH)?.answersKey() != saved.answersKey()
    }

    /** How many of the 8 questions have a valid answer. */
    fun answeredCount(): Int = FORM_FIELD_COUNT - errors().size

    /** The profile to search with, or null while any field is invalid. */
    fun toProfile(language: Language): UserProfile? {
        if (errors().isNotEmpty()) return null
        return UserProfile(
            state = state!!,
            age = parseAge(ageText)!!,
            gender = gender!!,
            category = category!!,
            monthlyIncome = income!!,
            occupation = occupation!!,
            livingArea = livingArea!!,
            isMinority = minority!!,
            preferredLanguage = language
        )
    }

    companion object {
        /** Builds a form pre-filled from a stored profile (used when editing answers of an old search). */
        fun fromProfile(p: UserProfile) = FormState(
            state = p.state.takeIf { it in FormOptions.STATES },
            ageText = p.age.toString(), gender = p.gender, category = p.category, income = p.monthlyIncome,
            occupation = p.occupation, livingArea = p.livingArea, minority = p.isMinority
        )
    }
}

/** Parses an age typed by the user. Returns null for empty, non-numeric or out-of-range input. */
fun parseAge(text: String): Int? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.length > 3) return null
    // Character.digit also understands Devanagari digits typed on a Hindi keyboard.
    var value = 0
    for (c in trimmed) {
        val d = Character.digit(c, 10)
        if (d < 0) return null
        value = value * 10 + d
    }
    return value.takeIf { it in FormOptions.AGE_MIN..FormOptions.AGE_MAX }
}

class FormViewModel : ViewModel() {
    private val _form = MutableStateFlow(FormState())
    val form: StateFlow<FormState> = _form.asStateFlow()

    fun setState(value: String) = _form.update { it.withState(value) }
    fun setAge(text: String) = _form.update { it.withAge(text) }
    fun setGender(value: Gender) = _form.update { it.withGender(value) }
    fun setCategory(value: Category) = _form.update { it.withCategory(value) }
    fun setIncome(value: IncomeRange) = _form.update { it.withIncome(value) }
    fun setOccupation(value: Occupation) = _form.update { it.withOccupation(value) }
    fun setLivingArea(value: LivingArea) = _form.update { it.withLivingArea(value) }
    fun setMinority(value: Boolean) = _form.update { it.withMinority(value) }

    /** Returns the profile if the form is complete; otherwise turns on error display and returns null. */
    fun submit(language: Language): UserProfile? {
        val profile = _form.value.toProfile(language)
        if (profile == null) _form.update { it.copy(showErrors = true) } else _form.update { it.copy(searched = profile) }
        return profile
    }

    /** Empties the form for a new search. */
    fun reset() {
        _form.value = FormState()
    }

    /** Pre-fills the form from a searched profile (marked as searched, so going back asks nothing). */
    fun load(profile: UserProfile) {
        _form.value = FormState.fromProfile(profile).copy(searched = profile)
    }
}
