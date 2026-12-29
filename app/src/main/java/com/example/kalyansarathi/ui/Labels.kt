/** Maps option enums, error causes and benefit words to string resources (English in values/, Hindi in values-hi/). */
package com.example.kalyansarathi.ui

import android.content.Context
import androidx.annotation.StringRes
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation
import com.example.kalyansarathi.network.ErrorReason
import com.example.kalyansarathi.rag.ReasonKind
import com.example.kalyansarathi.utils.SpeechLabels
import com.example.kalyansarathi.utils.SpeechPhrases
import com.example.kalyansarathi.viewmodel.FailureKind
import com.example.kalyansarathi.viewmodel.FormField

@StringRes
fun Gender.labelRes(): Int = when (this) {
    Gender.MALE -> R.string.gender_male
    Gender.FEMALE -> R.string.gender_female
    Gender.OTHER -> R.string.gender_other
}

@StringRes
fun Category.labelRes(): Int = when (this) {
    Category.GENERAL -> R.string.category_general
    Category.OBC -> R.string.category_obc
    Category.SC -> R.string.category_sc
    Category.ST -> R.string.category_st
}

@StringRes
fun IncomeRange.labelRes(): Int = when (this) {
    IncomeRange.LESS_THAN_5000 -> R.string.income_lt_5000
    IncomeRange.BETWEEN_5000_10000 -> R.string.income_5000_10000
    IncomeRange.BETWEEN_10000_25000 -> R.string.income_10000_25000
    IncomeRange.BETWEEN_25000_50000 -> R.string.income_25000_50000
    IncomeRange.MORE_THAN_50000 -> R.string.income_gt_50000
}

@StringRes
fun Occupation.labelRes(): Int = when (this) {
    Occupation.FARMER -> R.string.occupation_farmer
    Occupation.DAILY_WAGE_WORKER -> R.string.occupation_daily_wage
    Occupation.SELF_EMPLOYED -> R.string.occupation_self_employed
    Occupation.STUDENT -> R.string.occupation_student
    Occupation.SALARIED -> R.string.occupation_salaried
    Occupation.UNEMPLOYED -> R.string.occupation_unemployed
    Occupation.HOMEMAKER -> R.string.occupation_homemaker
    Occupation.RETIRED -> R.string.occupation_retired
    Occupation.OTHER -> R.string.occupation_other
}

@StringRes
fun LivingArea.labelRes(): Int =
    if (this == LivingArea.RURAL) R.string.area_rural else R.string.area_urban

@StringRes
fun FormField.errorRes(): Int = when (this) {
    FormField.AGE -> R.string.error_age
    else -> R.string.error_choose_one
}

@StringRes
fun FailureKind.messageRes(): Int = when (this) {
    FailureKind.OFFLINE -> R.string.error_offline
    FailureKind.SERVICE -> R.string.error_service
    FailureKind.DATA_UNAVAILABLE -> R.string.error_data
}

/** The specific message for an AI error cause; null for OTHER (the caller then shows the [FailureKind] text). */
@StringRes
fun ErrorReason.messageRes(): Int? = when (this) {
    ErrorReason.BUSY -> R.string.error_busy
    ErrorReason.TIMEOUT -> R.string.error_timeout
    ErrorReason.SERVER -> R.string.error_server
    ErrorReason.OFFLINE -> R.string.error_offline
    ErrorReason.BAD_OUTPUT, ErrorReason.REFUSED -> R.string.error_bad_output
    ErrorReason.NOT_CONFIGURED -> R.string.error_not_configured
    ErrorReason.OTHER -> null
}

/** Error text for a failed AI call: the specific [reason] when known, else the general [kind] text. */
@StringRes
fun errorMessageRes(kind: FailureKind, reason: ErrorReason?): Int = reason?.messageRes() ?: kind.messageRes()

/** Short "why the AI step was skipped" line on the results screen; null when there is nothing useful to say. */
@StringRes
fun ErrorReason.skippedRes(): Int? = when (this) {
    ErrorReason.OFFLINE -> R.string.ai_skipped_offline
    ErrorReason.BUSY -> R.string.ai_skipped_busy
    ErrorReason.TIMEOUT -> R.string.ai_skipped_timeout
    ErrorReason.SERVER -> R.string.ai_skipped_server
    ErrorReason.NOT_CONFIGURED -> R.string.ai_skipped_not_configured
    ErrorReason.BAD_OUTPUT, ErrorReason.REFUSED, ErrorReason.OTHER -> null
}

@StringRes
fun ReasonKind.qualifyRes(): Int = when (this) {
    ReasonKind.STATE_OK -> R.string.reason_state_ok
    ReasonKind.AGE_OK -> R.string.reason_age_ok
    ReasonKind.INCOME_OK -> R.string.reason_income_ok
    ReasonKind.GENDER_OK -> R.string.reason_gender_ok
    ReasonKind.CATEGORY_OK -> R.string.reason_category_ok
    ReasonKind.MINORITY_OK -> R.string.reason_minority_ok
    ReasonKind.OCCUPATION_OK -> R.string.reason_occupation_ok
    ReasonKind.RESIDENCE_OK -> R.string.reason_residence_ok
    ReasonKind.CONDITION_OK -> R.string.reason_condition_ok
}

/** Benefit kind and frequency as written in the corpus (English keys) -> localised words; null if unknown. */
@StringRes
fun benefitKindRes(kind: String?): Int? = when (kind) {
    "cash" -> R.string.kind_cash
    "loan" -> R.string.kind_loan
    "subsidy" -> R.string.kind_subsidy
    "insurance" -> R.string.kind_insurance
    "pension" -> R.string.kind_pension
    "scholarship" -> R.string.kind_scholarship
    "in_kind" -> R.string.kind_in_kind
    "service" -> R.string.kind_service
    else -> null
}

@StringRes
fun benefitFrequencyRes(frequency: String?): Int? = when (frequency) {
    "one_time" -> R.string.freq_one_time
    "monthly" -> R.string.freq_monthly
    "quarterly" -> R.string.freq_quarterly
    "yearly" -> R.string.freq_yearly
    "per_event" -> R.string.freq_per_event
    else -> null
}

/** Display names of the 36 states/UTs, keyed by the canonical English name stored in the profile. */
private val STATE_LABELS: Map<String, Int> = mapOf(
    "Andhra Pradesh" to R.string.state_andhra_pradesh,
    "Arunachal Pradesh" to R.string.state_arunachal_pradesh,
    "Assam" to R.string.state_assam,
    "Bihar" to R.string.state_bihar,
    "Chhattisgarh" to R.string.state_chhattisgarh,
    "Goa" to R.string.state_goa,
    "Gujarat" to R.string.state_gujarat,
    "Haryana" to R.string.state_haryana,
    "Himachal Pradesh" to R.string.state_himachal_pradesh,
    "Jharkhand" to R.string.state_jharkhand,
    "Karnataka" to R.string.state_karnataka,
    "Kerala" to R.string.state_kerala,
    "Madhya Pradesh" to R.string.state_madhya_pradesh,
    "Maharashtra" to R.string.state_maharashtra,
    "Manipur" to R.string.state_manipur,
    "Meghalaya" to R.string.state_meghalaya,
    "Mizoram" to R.string.state_mizoram,
    "Nagaland" to R.string.state_nagaland,
    "Odisha" to R.string.state_odisha,
    "Punjab" to R.string.state_punjab,
    "Rajasthan" to R.string.state_rajasthan,
    "Sikkim" to R.string.state_sikkim,
    "Tamil Nadu" to R.string.state_tamil_nadu,
    "Telangana" to R.string.state_telangana,
    "Tripura" to R.string.state_tripura,
    "Uttar Pradesh" to R.string.state_uttar_pradesh,
    "Uttarakhand" to R.string.state_uttarakhand,
    "West Bengal" to R.string.state_west_bengal,
    "Andaman and Nicobar Islands" to R.string.state_andaman_and_nicobar_islands,
    "Chandigarh" to R.string.state_chandigarh,
    "Dadra and Nagar Haveli and Daman and Diu" to R.string.state_dadra_and_nagar_haveli_and_daman_and_diu,
    "Delhi" to R.string.state_delhi,
    "Jammu and Kashmir" to R.string.state_jammu_and_kashmir,
    "Ladakh" to R.string.state_ladakh,
    "Lakshadweep" to R.string.state_lakshadweep,
    "Puducherry" to R.string.state_puducherry
)

@StringRes
fun stateLabelRes(state: String): Int? = STATE_LABELS[state]

/** Headings and small words for spoken scheme text, taken from string resources of [this] (a context in the voice's language). */
fun Context.speechPhrases() = SpeechPhrases(
    linkOnScreen = getString(R.string.speech_link_on_screen),
    rupees = getString(R.string.speech_rupees),
    lessThan = getString(R.string.speech_less_than),
    moreThan = getString(R.string.speech_more_than)
)

fun Context.speechLabels() = SpeechLabels(
    phrases = speechPhrases(),
    benefit = getString(R.string.label_benefit),
    whoQualifies = getString(R.string.label_eligibility),
    whoCannotApply = getString(R.string.label_exclusions),
    documents = getString(R.string.label_documents),
    howToApply = getString(R.string.label_how_to_apply),
    deadlines = getString(R.string.label_deadlines),
    helplines = getString(R.string.label_helplines),
    kind = { k -> benefitKindRes(k)?.let { getString(it) } },
    frequency = { f -> benefitFrequencyRes(f)?.let { getString(it) } }
)
