/**
 * Pure helpers for the adaptive conditional-question flow (SchemeFlowViewModel). After every answer the app asks the
 * rule filter again which questions can still change the result, so pointless questions are skipped.
 */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.rag.ConditionInfo

/** A skipped screening question means "maybe some apply": store Yes so its members are asked one by one. */
fun storedAnswer(question: ConditionInfo, answer: Boolean?): Boolean? =
    answer ?: if (question.members.isNotEmpty()) true else null

/** The questions up to and including [index] (already asked) followed by the still-pending ones not asked yet. */
fun nextQuestions(questions: List<ConditionInfo>, index: Int, pending: List<ConditionInfo>): List<ConditionInfo> {
    val asked = questions.take(index + 1)
    val askedIds = asked.map { it.id }.toSet()
    return asked + pending.filter { it.id !in askedIds }
}

/** Answers without those to questions that dropped out of the list (e.g. after going back and changing an answer). */
fun answersStillAsked(answers: Map<String, Boolean>, before: List<ConditionInfo>, after: List<ConditionInfo>): Map<String, Boolean> {
    val removed = before.map { it.id }.toSet() - after.map { it.id }.toSet()
    return answers - removed
}
