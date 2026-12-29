/** Tests CorpusLoader on the fixture corpus and the real bundle. */
package com.example.kalyansarathi.rag

import org.junit.Assert.*
import org.junit.Test

class CorpusLoaderTest {
    private val json get() = javaClass.getResourceAsStream("/schemes_fixture.json")!!.readBytes()

    @Test fun loadsValidFixtureAndFillsMissingLists() {
        val c = CorpusLoader.load(json)   // the fixture also has the optional `embedding` block of tools/embed.py: ignored
        assertEquals(2, c.schemes.size)
        val a = c.schemes[0]
        assertTrue(a.benefits.isEmpty() && a.tags.isEmpty() && a.exclusions.isEmpty())
        assertTrue(a.helplines.isEmpty() && a.deadlines.isEmpty() && a.source_urls.isEmpty())
        assertNull(a.eligibility.states)
        assertTrue(a.eligibility.required_conditions.isEmpty())
    }

    @Test fun fillsMissingListsInsideAnyOfAlternatives() {
        val text = """{"schema_version": 2, "generated_at": "x", "attribution": {"source_name": "t", "source_site": "t", "note": "t"},
            "conditions": [], "schemes": [{"id": "t1", "name": "Fixture (not a real scheme)", "level": "central",
            "source_url": "https://example.gov.in", "fetched_at": "x", "last_verified": "x",
            "eligibility": {"any_of": [{"genders": ["female"]}], "categories_excluded": ["st"], "school_class_max": 10}}]}"""
        val e = CorpusLoader.load(text.toByteArray()).schemes.single().eligibility
        assertTrue(e.notes.isEmpty() && e.required_no_conditions.isEmpty())
        val alt = e.any_of!!.single()
        assertEquals(listOf("female"), alt.genders)
        assertTrue(alt.required_conditions.isEmpty() && alt.required_no_conditions.isEmpty() && alt.eligibility_quotes.isEmpty())
        assertEquals(listOf("st"), e.categories_excluded)
        assertEquals(10, e.school_class_max)
        // Rule filter works on it without null-pointer surprises.
        assertNotNull(RuleFilter.evaluate(CorpusLoader.load(text.toByteArray()).schemes.single(), testApplicant(age = 15)))
    }

    @Test fun acceptsSchemaVersion1() {
        val v1 = String(json).replace("\"schema_version\": 2", "\"schema_version\": 1").toByteArray()
        assertEquals(2, CorpusLoader.load(v1).schemes.size)
    }

    @Test fun invalidJsonAndWrongSchemaFail() {
        assertThrows(CorpusException::class.java) { CorpusLoader.load("not json".toByteArray()) }
        val v3 = String(json).replace("\"schema_version\": 2", "\"schema_version\": 3").toByteArray()
        assertThrows(CorpusException::class.java) { CorpusLoader.load(v3) }
    }

    @Test fun duplicateIdsFail() {
        val dup = String(json).replace("test-b", "test-a").toByteArray()
        assertThrows(CorpusException::class.java) { CorpusLoader.load(dup) }
    }

    @Test fun questionsComeFromTheirOwnFile() {
        val schemes = json   // the complete test fixture; its own conditions are replaced by the questions file
        val questions = """{"schema_version":2,"about":"...","conditions":[{"id":"widow","question_en":"Widow?","question_hi":"विधवा?"}]}"""
        val c = CorpusLoader.load(schemes, questions.toByteArray())
        assertEquals(listOf("widow"), c.conditions.map { it.id })
        assertTrue(c.conditions.single().members.isEmpty())
        assertThrows(CorpusException::class.java) { CorpusLoader.load(schemes, "nope".toByteArray()) }
    }

    @Test fun theRealBundleIsSplitIntoSchemesAndQuestions() {
        val schemesText = java.io.File("src/main/assets/schemes.json").readText()
        assertFalse(schemesText.contains("\"conditions\""))   // the questions live only in questions.json
        val c = realCorpus()
        assertTrue(c.conditions.isNotEmpty() && c.schemes.isNotEmpty())
        val asked = c.conditions.map { it.id }.toSet()
        c.schemes.forEach { s -> assertTrue(s.id, asked.containsAll(s.eligibility.required_conditions)) }
    }
}
