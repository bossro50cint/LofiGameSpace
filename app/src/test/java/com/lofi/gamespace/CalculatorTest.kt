package com.lofi.gamespace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculatorTest {
    @Test
    fun basics() {
        assertEquals("15", Calculator.evaluate("7+8"))
        assertEquals("14", Calculator.evaluate("2+3×4"))
        assertEquals("0.3", Calculator.evaluate("0.1+0.2"))
        assertEquals("-6", Calculator.evaluate("-2×3"))
        assertEquals("2.5", Calculator.evaluate("10÷4"))
        assertEquals("0", Calculator.evaluate("5-5"))
        assertEquals("100", Calculator.evaluate("10×10"))
    }

    @Test
    fun errors() {
        assertNull(Calculator.evaluate("5÷0"))
        assertNull(Calculator.evaluate("5+"))
        assertNull(Calculator.evaluate(""))
        assertNull(Calculator.evaluate("..2"))
        assertNull(Calculator.evaluate("1.2.3"))
    }
}
