/** "N of M answered" progress values for the form and the conditional questions. */
package com.example.kalyansarathi.viewmodel

/**
 * "N of M answered" for the whole question flow, as a pure value.
 * total = questions that apply to THIS user = the form questions + the conditional questions that are being asked.
 * done is clamped to 0..total so the bar can never pass 100%, even after the user goes back and edits answers
 * (conditional questions can disappear and the total shrinks).
 */
data class Progress(val done: Int, val total: Int) {
    val fraction: Float get() = if (total <= 0) 0f else done.toFloat() / total
}

/** [done] clamped to 0..[total] so the bar never passes 100%. */
fun progressOf(done: Int, total: Int): Progress {
    val safeTotal = total.coerceAtLeast(0)
    return Progress(done.coerceIn(0, safeTotal), safeTotal)
}

/** Form screen: only the 8 form questions are known until the form is submitted. */
fun formProgress(form: FormState): Progress = progressOf(form.answeredCount(), FORM_FIELD_COUNT)

/**
 * Conditional-question screen: its own count, "question N of M" (N = [index] + 1). The form's 8 answers are not
 * added in, so the denominator does not jump when these questions appear.
 */
fun conditionsProgress(index: Int, conditionCount: Int): Progress =
    progressOf(index + 1, conditionCount.coerceAtLeast(0))
