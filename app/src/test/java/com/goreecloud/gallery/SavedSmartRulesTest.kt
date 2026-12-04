package com.goreecloud.gallery
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class SavedSmartRulesTest {
    private fun photo(id: Int, name: String = "Trip.png") = MediaEntry("content://media/external/images/media/$id",name,"Camera","image/png",0,1048576,100,100)
    @Test fun savedRulesRoundTripAndEdit() {
        val rules = requireNotNull(updateSavedRule(emptyList(),null,"Family trip","type:png \"Trip\""))
        assertEquals(rules,decodeSavedRules(encodeSavedRules(rules)))
        val edited = requireNotNull(updateSavedRule(rules,rules.single().id,"Trips","minmb:1"))
        assertEquals(rules.single().id,edited.single().id)
        assertNull(updateSavedRule(rules,null,"family trip","type:png"))
        assertNull(updateSavedRule(rules,null,"Recent","type:png"))
        assertNull(updateSavedRule(rules,null,"Invalid","type:bad"))
        assertNull(updateSavedRule(rules,null,"Blank"," "))
        assertNull(decodeSavedRules(setOf("v2|bad")))
    }
    @Test fun evaluatesOnlyCurrentVisibleAndAuthorizedMedia() {
        val a = photo(1); val b = photo(2); val c = photo(3,"Other.png")
        val rule = requireNotNull(updateSavedRule(emptyList(),null,"Trips","type:png Trip")).single()
        assertEquals(listOf(a,b),savedRuleMedia(rule,listOf(a,b,c),emptyList(),ZoneOffset.UTC))
        val scoped = scopedCollection(listOf(a,b,c),setOf(a.uri),emptySet(),LibraryScope.Visible)
        assertEquals(listOf(b),savedRuleMedia(rule,scoped,emptyList(),ZoneOffset.UTC))
        assertTrue(savedRuleMedia(rule,listOf(c),emptyList(),ZoneOffset.UTC).isEmpty())
        assertTrue(savedRuleMedia(rule.copy(query=""),listOf(a),emptyList(),ZoneOffset.UTC).isEmpty())
    }
    @Test fun matchingTagsChangeWithoutStoredMembership() {
        val a = photo(1); val rule = requireNotNull(updateSavedRule(emptyList(),null,"Family photos","tag:Family")).single()
        val tags = requireNotNull(changeTag(emptyList(),"Family",listOf(a),true))
        assertEquals(listOf(a),savedRuleMedia(rule,listOf(a),tags,ZoneOffset.UTC))
        assertTrue(savedRuleMedia(rule,listOf(a),emptyList(),ZoneOffset.UTC).isEmpty())
        assertTrue(savedRuleMedia(rule,listOf(a.copy(bytes=99)),tags,ZoneOffset.UTC).isEmpty())
    }
}
