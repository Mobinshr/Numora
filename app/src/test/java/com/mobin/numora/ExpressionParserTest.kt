package com.mobin.numora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExpressionParserTest {
    @Test
    fun multiplicationHasHigherPrecedenceThanAddition() {
        assertEquals(14.0, ExpressionParser("2+3×4").parse(), 0.000001)
    }

    @Test
    fun repeatedThreeDigitMultiplicationReturnsExpectedResult() {
        assertEquals(12321.0, ExpressionParser("111×111").parse(), 0.000001)
    }

    @Test
    fun parenthesesOverridePrecedence() {
        assertEquals(20.0, ExpressionParser("(2+3)×4").parse(), 0.000001)
    }

    @Test
    fun percentageIsConvertedToFraction() {
        assertEquals(0.25, ExpressionParser("25%").parse(), 0.000001)
    }

    @Test
    fun divisionByZeroIsRejected() {
        assertThrows(ArithmeticException::class.java) {
            ExpressionParser("10÷0").parse()
        }
    }

    @Test
    fun additionUsesRelativePercentage() {
        assertEquals(220.0, ExpressionParser("200+10%").parse(), 0.000001)
    }

    @Test
    fun subtractionUsesRelativePercentage() {
        assertEquals(180.0, ExpressionParser("200-10%").parse(), 0.000001)
    }

    @Test
    fun multiplicationUsesFractionalPercentage() {
        assertEquals(20.0, ExpressionParser("200×10%").parse(), 0.000001)
    }
}
