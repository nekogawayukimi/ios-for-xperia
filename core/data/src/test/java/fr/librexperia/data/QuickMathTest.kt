package fr.librexperia.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickMathTest {
    private fun eval(s: String) = QuickMath.evaluateOrNull(s)?.let { QuickMath.format(it) }

    @Test fun priorite() = assertEquals("23", eval("3+4*5"))
    @Test fun parentheses() = assertEquals("35", eval("(3+4)*5"))
    @Test fun virgule() = assertEquals("3,5", eval("7/2"))
    @Test fun multiplicationX() = assertEquals("84", eval("12x7"))
    @Test fun pourcentage() = assertEquals("50", eval("200*25%"))
    @Test fun pasUnCalcul() = assertNull(QuickMath.evaluateOrNull("météo"))
    @Test fun nombreSeul() = assertNull(QuickMath.evaluateOrNull("42"))
    @Test fun division0() = assertNull(QuickMath.evaluateOrNull("1/0"))
}
