package io.github.tledkov.hikelists.ui.common

import io.github.tledkov.hikelists.domain.Weight
import io.github.tledkov.hikelists.domain.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs

class WeightInputTest {

    private val en = Locale.US
    private val ru = Locale("ru", "RU")

    @Test
    fun `grams are formatted and parsed as whole numbers`() {
        assertEquals("2600", WeightInput.format(Weight(2600), WeightUnit.GRAM, en))
        assertEquals(Weight(2600), WeightInput.parse("2600", WeightUnit.GRAM))
        assertEquals(Weight(7), WeightInput.parse(" 7 ", WeightUnit.GRAM))
    }

    @Test
    fun `grams field does not accept fractions`() {
        assertNull(WeightInput.parse("12.5", WeightUnit.GRAM))
        assertNull(WeightInput.parse("12,5", WeightUnit.GRAM))
    }

    @Test
    fun `ounces are shown to one decimal and without trailing zeros`() {
        assertEquals("63.5", WeightInput.format(Weight(1800), WeightUnit.OUNCE, en))
        assertEquals("91.7", WeightInput.format(Weight(2600), WeightUnit.OUNCE, en))
        assertEquals("6", WeightInput.format(Weight(170), WeightUnit.OUNCE, en))    // 5.9966 oz
        assertEquals("0.7", WeightInput.format(Weight(20), WeightUnit.OUNCE, en))
        // В точность поля такие граммы не укладываются — показываем округлённо
        assertEquals("11.6", WeightInput.format(Weight(330), WeightUnit.OUNCE, en)) // 11.640 oz
        assertEquals("0.1", WeightInput.format(Weight(2), WeightUnit.OUNCE, en))    // 0.0705 oz
        assertEquals("0", WeightInput.format(Weight(0), WeightUnit.OUNCE, en))
        assertEquals("5.7", WeightInput.format(Weight(2600), WeightUnit.POUND, en)) // 5.732 lb
    }

    @Test
    fun `decimal separator follows locale`() {
        assertEquals("91,7", WeightInput.format(Weight(2600), WeightUnit.OUNCE, ru))
        assertEquals("0,7", WeightInput.format(Weight(20), WeightUnit.OUNCE, ru))
    }

    @Test
    fun `parse accepts both decimal separators`() {
        val expected = Weight.fromFractional(91.7, WeightUnit.OUNCE)
        assertEquals(expected, WeightInput.parse("91.7", WeightUnit.OUNCE))
        assertEquals(expected, WeightInput.parse("91,7", WeightUnit.OUNCE))
    }

    @Test
    fun `ounces are converted to whole grams`() {
        assertEquals(Weight(2600), WeightInput.parse("91.7", WeightUnit.OUNCE)) // 2599.6
        assertEquals(Weight(99), WeightInput.parse("3.5", WeightUnit.OUNCE))    // 99.22
        assertEquals(Weight(0), WeightInput.parse("0", WeightUnit.OUNCE))
    }

    @Test
    fun `typed value is shown again after saving`() {
        // 10.5 oz = 297.67 г → хранится 298 г; поле снова показывает «10.5», а не «10.51»
        val saved = WeightInput.parse("10.5", WeightUnit.OUNCE)!!
        assertEquals(Weight(298), saved)
        assertEquals("10.5", WeightInput.format(saved, WeightUnit.OUNCE, en))
    }

    @Test
    fun `invalid input is rejected`() {
        assertNull(WeightInput.parse("", WeightUnit.OUNCE))
        assertNull(WeightInput.parse("abc", WeightUnit.OUNCE))
        assertNull(WeightInput.parse("-5", WeightUnit.OUNCE))
        assertNull(WeightInput.parse("1e3", WeightUnit.OUNCE))
        assertNull(WeightInput.parse("91.", WeightUnit.OUNCE))
        assertNull(WeightInput.parse("99999999", WeightUnit.OUNCE)) // больше 999 999 г
        assertNull(WeightInput.parse("1000000", WeightUnit.GRAM))
    }

    @Test
    fun `every gram value round-trips in grams`() {
        for (weightGr in 0..100_000 step 7) {
            val text = WeightInput.format(Weight(weightGr), WeightUnit.GRAM, en)
            assertEquals("'$text'", weightGr, WeightInput.parse(text, WeightUnit.GRAM)?.weightGr)
        }
    }

    /** «7», «7.3» — число десятых [tenths], записанное так, как его ввёл бы пользователь. */
    private fun tenths(tenths: Int): String =
        if (tenths % 10 == 0) (tenths / 10).toString() else "${tenths / 10}.${tenths % 10}"

    @Test
    fun `typed tenths of an ounce are shown again unchanged`() {
        // Любое введённое значение с точностью 0.1 oz читается обратно в те же граммы
        for (locale in listOf(en, ru)) {
            for (value in 0..20_000) { // 0 oz … 2000 oz с шагом 0.1
                val text = tenths(value)
                val saved = WeightInput.parse(text, WeightUnit.OUNCE)!!
                assertEquals("'$text'", saved, WeightInput.parse(
                    WeightInput.format(saved, WeightUnit.OUNCE, locale), WeightUnit.OUNCE
                ))
            }
        }
    }

    @Test
    fun `shown value never moves the weight by more than a gram`() {
        // Граммы, не кратные шагу 0.1 oz, в поле округляются. Повторный пересчёт текста
        // поля меняет вес не более чем на 1 г; сам вес при этом не меняется — поле
        // не редактировалось, и EditItemFragment.readWeight оставляет его как есть.
        for (weightGr in 0..100_000) {
            val shown = WeightInput.format(Weight(weightGr), WeightUnit.OUNCE, en)
            val reread = WeightInput.parse(shown, WeightUnit.OUNCE)!!.weightGr
            assertTrue("$weightGr -> '$shown' -> $reread", abs(reread - weightGr) <= 1)
        }
    }

    // --- «Итоговые» единицы (целевой вес списка): кг в метрике, lb в имперской.

    @Test
    fun `list units are kilograms and pounds`() {
        assertEquals(Weight(20_000), WeightInput.parseList("20", WeightUnit.GRAM))
        assertEquals(Weight(8_600), WeightInput.parseList("8.6", WeightUnit.GRAM))
        assertEquals(Weight(8_600), WeightInput.parseList("8,6", WeightUnit.GRAM))
        assertEquals(Weight(9_072), WeightInput.parseList("20", WeightUnit.POUND)) // 20 lb
        assertEquals(Weight(2_268), WeightInput.parseList("5", WeightUnit.OUNCE)) // 5 lb
    }

    @Test
    fun `list units format without trailing zeros and follow locale`() {
        assertEquals("20", WeightInput.formatList(Weight(20_000), WeightUnit.GRAM, en))
        assertEquals("8.6", WeightInput.formatList(Weight(8_600), WeightUnit.GRAM, en))
        assertEquals("8,6", WeightInput.formatList(Weight(8_600), WeightUnit.GRAM, ru))
        assertEquals("20", WeightInput.formatList(Weight(9_072), WeightUnit.POUND, en))
    }

    @Test
    fun `list units round-trip and reject garbage`() {
        // До 999.9 кг круговой пересчёт сходится; у самой границы (999 999 г)
        // показанное «1000» уже выше лимита поля и парсером отсекается.
        for (locale in listOf(en, ru)) {
            for (weightGr in 0..999_900 step 7) {
                val shown = WeightInput.formatList(Weight(weightGr), WeightUnit.GRAM, locale)
                val reread = WeightInput.parseList(shown, WeightUnit.GRAM)!!.weightGr
                // Шаг 0.1 кг = 100 г крупнее грамма: показанное значение может
                // отличаться, но не более чем на 50 г — половина шага.
                assertTrue("$weightGr -> '$shown' -> $reread", abs(reread - weightGr) <= 50)
            }
        }
        assertNull(WeightInput.parseList("", WeightUnit.GRAM))
        assertNull(WeightInput.parseList("abc", WeightUnit.POUND))
        assertNull(WeightInput.parseList("-5", WeightUnit.GRAM))
        assertNull(WeightInput.parseList("1000", WeightUnit.GRAM)) // выше MAX_WEIGHT_GR
    }
}
