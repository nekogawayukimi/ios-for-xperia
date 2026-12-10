package fr.librexperia.phone.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLogicTest {
    @Test fun normalizeFrenchForms() {
        assertEquals("0162457890", PhoneNumbers.normalize("+33 1 62 45 78 90"))
        assertEquals("0162457890", PhoneNumbers.normalize("0033 162457890"))
        assertEquals("0162457890", PhoneNumbers.normalize("01.62.45.78.90"))
        assertEquals("0612345678", PhoneNumbers.normalize("+33 (0)6 12 34 56 78"))
        assertEquals("+447911123456", PhoneNumbers.normalize("0044 7911 123456"))
        assertEquals("+447911123456", PhoneNumbers.normalize("+44 7911 123456"))
    }

    @Test fun sameNumber() {
        assertTrue(PhoneNumbers.same("+33612345678", "06 12 34 56 78"))
        assertFalse(PhoneNumbers.same("0612345678", "0612345679"))
        assertFalse(PhoneNumbers.same("", "0612345678"))
    }

    @Test fun formatDisplay() {
        assertEquals("06 12 34 56 78", PhoneNumbers.format("0612345678"))
        assertEquals("06 12 34 5", PhoneNumbers.format("0612345"))
        assertEquals("+33 6 12 34 56 78", PhoneNumbers.format("+33612345678"))
        assertEquals("*#21#", PhoneNumbers.format("*#21#"))
        assertEquals("112", PhoneNumbers.format("112"))
        assertEquals("01 23 45 67 89,1234#", PhoneNumbers.format("0123456789,1234#"))
        assertEquals("0123456789;12", PhoneNumbers.dialable("01 23 45 67 89 ; 12"))
    }

    @Test fun initials() {
        assertEquals("SM", PhoneNumbers.initials("Sarah Martin"))
        assertEquals("M", PhoneNumbers.initials("Maman"))
        assertEquals("", PhoneNumbers.initials("+33 6"))
    }

    @Test fun prefixRuleMatchesAllForms() {
        val r = BlockRule("a", RuleKind.StartsWith, "0162")
        assertTrue(r.matches("01 62 45 78 90"))
        assertTrue(r.matches("+33 1 62 45 78 90"))
        assertTrue(r.matches("0033162457890"))
        assertFalse(r.matches("0163123456"))
        val intl = BlockRule("b", RuleKind.StartsWith, "+44 7")
        assertTrue(intl.matches("0044 7911 123456"))
    }

    @Test fun containsAndRange() {
        assertTrue(BlockRule("c", RuleKind.Contains, "7845").matches("0612784590"))
        val range = BlockRule("r", RuleKind.Range, "01 62 00 00 00", "01 62 99 99 99")
        assertTrue(range.matches("+33162457890"))
        assertFalse(range.matches("0163000000"))
        assertFalse(range.matches("016200000"))
    }

    @Test fun configDecisions() {
        val cfg = BlockConfig(
            rules = listOf(BlockRule("s", RuleKind.StartsWith, "0975", applyToSms = false)),
            blockArcep = true, blockHidden = true, blockSms = true,
        )
        assertTrue(cfg.decide("0162457890", isContact = false) is BlockDecision.Block)
        assertTrue(cfg.decide("0947612345", isContact = false) is BlockDecision.Block)
        assertEquals(BlockDecision.Allow, cfg.decide("0162457890", isContact = true))
        assertTrue(cfg.decide(null, isContact = false) is BlockDecision.Block)
        assertEquals(BlockDecision.Allow, cfg.decide("112", isContact = false))
        assertTrue(cfg.decide("0975000000", isContact = false) is BlockDecision.Block)
        assertEquals(BlockDecision.Allow, cfg.decide("0975000000", isContact = false, forSms = true))
        assertEquals(BlockDecision.Allow, cfg.copy(blockSms = false).decide("0162457890", false, forSms = true))
    }

    @Test fun rulesJsonRoundTrip() {
        val rules = listOf(BlockRule("x", RuleKind.Range, "0162000000", "0162999999", keepTrace = false))
        assertEquals(rules, BlockRule.listFromJson(BlockRule.listToJson(rules)))
        assertEquals(emptyList<BlockRule>(), BlockRule.listFromJson("pas du json"))
    }

    @Test fun gsmCodes() {
        assertEquals("**21*0612345678#", GsmCodes.enableForward(GsmCodes.Forward.Always, "06 12 34 56 78"))
        assertEquals("**61*+33612345678**20#", GsmCodes.enableForward(GsmCodes.Forward.NoReply, "+33 6 12 34 56 78", 20))
        assertEquals("##67#", GsmCodes.disableForward(GsmCodes.Forward.Busy))
        assertEquals("*#62#", GsmCodes.queryForward(GsmCodes.Forward.Unreachable))
        assertEquals("#31#0612345678", GsmCodes.withHiddenNumber("06 12 34 56 78"))
        assertEquals("112", GsmCodes.withHiddenNumber("112"))
        assertEquals("*#21#", GsmCodes.withHiddenNumber("*#21#"))
        assertTrue(GsmCodes.isServiceCode("*#06#"))
        assertFalse(GsmCodes.isServiceCode("0612345678"))
    }

    @Test fun t9() {
        assertEquals(listOf("532", "382647"), T9.digitsOfName("Léa Dubois"))
        assertTrue(T9.nameMatches("Léa Dubois", "3826"))
        assertFalse(T9.nameMatches("Léa Dubois", "99"))
        val c = listOf(
            T9.Candidate("Thomas Robert", "06 98 76 54 32"),
            T9.Candidate("Léa Dubois", "07 11 22 33 44"),
        )
        assertEquals("Thomas Robert", T9.suggest("069876", c).first().name)
        assertEquals("Léa Dubois", T9.suggest("532", c).first().name)
        assertTrue(T9.suggest("1", c).isEmpty())
    }
}
