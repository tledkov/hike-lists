package io.github.tledkov.hikelists.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WeightTest {

    @Test
    fun `gram value returns stored grams`() {
        assertEquals(1800, Weight(1800).value(WeightUnit.GRAM))
    }

    @Test
    fun `ounce value rounds to nearest instead of truncating`() {
        assertEquals(63, Weight(1800).value(WeightUnit.OUNCE)) // 63.497 -> 63
        // 63.53: старое усечение давало бы 63, округление даёт 64
        assertEquals(64, Weight(1801).value(WeightUnit.OUNCE))
    }

    @Test
    fun `pound value rounds to nearest instead of truncating`() {
        assertEquals(10, Weight(4536).value(WeightUnit.POUND)) // 10.0002 -> 10
        // 11.001: старое усечение давало бы 10, округление даёт 11
        assertEquals(11, Weight(4989).value(WeightUnit.POUND))
    }

    @Test
    fun `from grams keeps value in metric`() {
        assertEquals(1500, Weight.from(1500, WeightUnit.GRAM).weightGr)
    }

    @Test
    fun `negative input is normalized by from`() {
        assertEquals(1500, Weight.from(-1500, WeightUnit.GRAM).weightGr)
    }
}
