package dev.aarso.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private data class Subject(val starred: Boolean)

private val STARRED_FIELD = object : FacetField<Subject> {
    override val key = "starred"
    override val valueKind = FacetValueKind.BOOL
    override fun isBacked(value: String) = true
    override fun matches(subject: Subject, op: Op, value: String, ctx: EvalContext): Boolean {
        val want = value.toBoolean()
        return if (op == Op.NE) subject.starred != want else subject.starred == want
    }
}

private val REGISTRY = FieldRegistry(listOf(STARRED_FIELD))
private val CTX = EvalContext(nowMillis = 0)
private val STARRED = Subject(starred = true)
private val PLAIN = Subject(starred = false)

/**
 * Wave 66: `Not` over an `Or` that mixes a facet with lexical text used to evaluate to `false` for
 * every subject, contradicting [FacetEvaluator.matches]'s own "too-few, never wrong" guarantee for
 * lossy disjunctions (the guarantee only ever covered the un-negated case). Fixed by backing the
 * `Not` guard off to neutral whenever [FacetEvaluator.hasLossyDisjunction] flags the child, instead
 * of confidently negating a subtree whose evaluation is already known to be unreliable.
 */
class EvaluatorW66Test {
    private fun matches(subject: Subject, node: QueryNode) = FacetEvaluator.matches(subject, node, REGISTRY, CTX)

    private val gradleTerm = QueryNode.Term("gradle", prefix = false)
    private val starredFacet = QueryNode.Facet("starred", Op.EQ, "true")

    @Test fun W66_negatingAFacetOrdWithLexicalTextIsNeutralRatherThanRejectingEverySubject() {
        // -(gradle OR starred:true): before the fix this was `false` for both subjects, which is
        // not "too few" but flatly wrong. The subtree is lossy under negation, so it must fall back
        // to the same neutral `true` a bare negated term gets.
        val node = QueryNode.Not(QueryNode.Or(listOf(gradleTerm, starredFacet)))
        assertTrue("starred subject is not wrongly rejected", matches(STARRED, node))
        assertTrue("plain subject is not wrongly rejected either", matches(PLAIN, node))
    }

    @Test fun W66_negatingAFacetOrdWithLexicalTextIsStillFlaggedAsLossy() {
        val node = QueryNode.Or(listOf(gradleTerm, starredFacet))
        assertTrue(FacetEvaluator.hasLossyDisjunction(node))
    }

    @Test fun W66_negatingABareFacetStillRejectsPreciselyTheMatchingSubjects() {
        // Not(starred:true) has no lexical sibling, so it is not lossy and must still negate for
        // real — this is the existing, already-correct behaviour this fix must not regress.
        val node = QueryNode.Not(starredFacet)
        assertFalse("a starred subject is rejected", matches(STARRED, node))
        assertTrue("a plain subject passes", matches(PLAIN, node))
    }

    @Test fun W66_negatingAFacetAndedWithLexicalTextStillNegatesPreciselyTheFacet() {
        // Not(gradle AND starred:true): the AND's neutral lexical leaf does not corrupt the walk
        // the way the OR's did, so this must keep negating only the facet, as before.
        val node = QueryNode.Not(QueryNode.And(listOf(gradleTerm, starredFacet)))
        assertFalse("a starred subject is rejected", matches(STARRED, node))
        assertTrue("a plain subject passes", matches(PLAIN, node))
    }

    @Test fun W66_negatingABareLexicalTermStaysNeutral() {
        val node = QueryNode.Not(gradleTerm)
        assertTrue(matches(STARRED, node))
        assertTrue(matches(PLAIN, node))
    }
}
