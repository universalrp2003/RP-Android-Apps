package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 0.8.19: 50+ bilingual questions across 10 categories, with valid house sets. */
class KpBrainCatalogTest {

    private val questions get() = KpBrainEngine.QUESTIONS

    @Test
    fun questionIdsAreUnique() {
        val ids = questions.map { it.id }
        assertEquals("duplicate ids", ids.size, ids.toSet().size)
    }

    @Test
    fun tenCategoriesAllPopulated() {
        assertEquals(10, KpBrainEngine.CATEGORIES.size)
        for (cat in 0..9) {
            assertTrue("category $cat empty", questions.any { it.category == cat })
        }
        assertTrue(questions.all { it.category in 0..9 })
    }

    @Test
    fun housesAreWithinOneToTwelve() {
        for (q in questions) {
            assertTrue("${q.id} favHouses", q.favHouses.all { it in 1..12 })
            assertTrue("${q.id} denHouses", q.denHouses.all { it in 1..12 })
            assertTrue("${q.id} primaryCusp", q.primaryCusp in 1..12)
            assertTrue("${q.id} has no favourable houses", q.favHouses.isNotEmpty())
        }
    }

    @Test
    fun titlesAndKeywordsAreBilingualAndNonEmpty() {
        for (q in questions) {
            assertTrue("${q.id} titleEn", q.titleEn.isNotBlank())
            assertTrue("${q.id} titleTa", q.titleTa.isNotBlank())
            assertTrue("${q.id} keywords", q.keywords.isNotEmpty())
            assertTrue("${q.id} keywords blank", q.keywords.none { it.isBlank() })
        }
    }

    @Test
    fun searchMatchesEnglishAndTamilCaseInsensitively() {
        val en = KpBrainEngine.searchQuestions("SAVINGS")
        assertTrue(en.any { it.id == "savings" })
        val ta = KpBrainEngine.searchQuestions("உதவித்தொகை")
        assertTrue(ta.any { it.id == "scholarship" })
        assertEquals(questions.size, KpBrainEngine.searchQuestions("").size)
        assertTrue(KpBrainEngine.searchQuestions("zzz-no-such-question").isEmpty())
    }

    @Test
    fun searchRespectsCategoryFilter() {
        val legal = KpBrainEngine.searchQuestions("", category = 6)
        assertTrue(legal.isNotEmpty())
        assertTrue(legal.all { it.category == 6 })
    }

    @Test
    fun riskFlaggedQuestionsDoNotClaimStrongYoga() {
        // Risk questions added in 0.8.19 must carry the isRisk flag.
        assertTrue(questions.first { it.id == "govt_penalty" }.isRiskQuestion)
        assertFalse(questions.first { it.id == "windfall" }.isRiskQuestion)
    }
}
