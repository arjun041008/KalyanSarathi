/**
 * Parses assets/schemes.json (the schemes) and assets/questions.json (the yes/no follow-up questions)
 * into one [Corpus], filling absent lists with empty ones, and adds the Hindi texts of assets/schemes_hi.json.
 */
package com.example.kalyansarathi.rag

import com.google.gson.Gson
import com.google.gson.JsonParser

class CorpusException(message: String) : Exception(message)

/** assets/questions.json: the condition (follow-up question) list, kept apart from the schemes for readability. */
private data class QuestionsFile(val schema_version: Int = 0, val conditions: List<ConditionInfo>? = null)

/** Pure Kotlin (no Android) so JVM tests can use it. */
object CorpusLoader {
    private val gson = Gson()

    /**
     * Throws [CorpusException] only if schemes.json or questions.json is unusable.
     * [questionsJson] (assets/questions.json) supplies the conditions; without it the conditions are read from
     * schemes.json itself (older single-file bundles and small test fixtures keep them there).
     * [hindiJson] (assets/schemes_hi.json) maps each English text to its Hindi. A text without an entry stays English, so
     * an edited English text is never shown with an outdated translation.
     */
    fun load(schemesJson: ByteArray, questionsJson: ByteArray? = null, hindiJson: ByteArray? = null): Corpus {
        val text = schemesJson.toString(Charsets.UTF_8)
        val raw = try {
            gson.fromJson(text, Corpus::class.java)
        } catch (e: Exception) {
            throw CorpusException("schemes.json is not valid JSON: ${e.message}")
        } ?: throw CorpusException("schemes.json is empty")
        // v1 entries are compatible with the v2 models (Fact fields are a subset of Benefit/ApplyStep).
        if (raw.schema_version !in 1..2) throw CorpusException("Unsupported schema_version ${raw.schema_version} (expected 1 or 2)")

        val conditions = questionsJson?.let { readQuestions(it) } ?: raw.conditions
        val corpus = fillGsonNulls(raw.copy(conditions = conditions))
        val ids = corpus.schemes.map { it.id }
        if (ids.toSet().size != ids.size) throw CorpusException("Duplicate scheme ids in schemes.json")
        if (hindiJson == null) return corpus
        val hindi = JsonParser.parseString(hindiJson.toString(Charsets.UTF_8)).asJsonObject.entrySet()
            .associate { it.key to it.value.asString }
        return corpus.copy(
            attribution = corpus.attribution.copy(source_name_hi = hindi[corpus.attribution.source_name]),
            schemes = corpus.schemes.map { it.copy(hindi = translated(it, hindi)) }
        )
    }

    private fun translated(s: Scheme, hindi: Map<String, String>): Scheme {
        fun t(text: String) = hindi[text] ?: text
        fun List<Fact>.t() = map { it.copy(text = t(it.text)) }
        return s.copy(
            ministry = s.ministry?.let { t(it) },
            description = s.description?.let { it.copy(text = t(it.text)) },
            summary = s.summary?.let { it.copy(text = t(it.text)) },
            benefits = s.benefits.map { it.copy(text = t(it.text)) },
            apply_steps = s.apply_steps.map { it.copy(text = t(it.text)) },
            eligibility_text = s.eligibility_text.t(), exclusions = s.exclusions.t(),
            documents = s.documents.t(), deadlines = s.deadlines.t(),
            helplines = s.helplines.map { it.copy(label = t(it.label)) },
            eligibility = s.eligibility.copy(unclear_rules = s.eligibility.unclear_rules.t(), notes = s.eligibility.notes.t())
        )
    }

    private fun readQuestions(bytes: ByteArray): List<ConditionInfo> {
        val q = try {
            gson.fromJson(bytes.toString(Charsets.UTF_8), QuestionsFile::class.java)
        } catch (e: Exception) {
            throw CorpusException("questions.json is not valid JSON: ${e.message}")
        } ?: throw CorpusException("questions.json is empty")
        return q.conditions ?: throw CorpusException("questions.json has no conditions")
    }

    // Gson skips Kotlin default values for classes without a no-arg constructor, so absent
    // lists/objects arrive as null. Turn them back into empty values.
    private fun <T> nn(x: List<T>?): List<T> = x ?: emptyList()

    private fun fillGsonNulls(c: Corpus) = c.copy(
        conditions = nn(c.conditions).map { it.copy(members = nn(it.members)) },
        schemes = nn(c.schemes).map { s ->
            s.copy(
                tags = nn(s.tags), benefits = nn(s.benefits), eligibility_text = nn(s.eligibility_text),
                exclusions = nn(s.exclusions), documents = nn(s.documents), apply_steps = nn(s.apply_steps),
                helplines = nn(s.helplines), deadlines = nn(s.deadlines), source_urls = nn(s.source_urls),
                eligibility = fillEligibility(s.eligibility)
            )
        }
    )

    /** Same for an eligibility block and its any_of alternatives. */
    private fun fillEligibility(e: Eligibility?): Eligibility = (e ?: Eligibility()).let {
        it.copy(
            required_conditions = nn(it.required_conditions), unclear_rules = nn(it.unclear_rules),
            eligibility_quotes = (it.eligibility_quotes as Map<String, String>?) ?: emptyMap(),
            required_no_conditions = nn(it.required_no_conditions), notes = nn(it.notes),
            any_of = it.any_of?.map { alt -> fillEligibility(alt) }
        )
    }
}
