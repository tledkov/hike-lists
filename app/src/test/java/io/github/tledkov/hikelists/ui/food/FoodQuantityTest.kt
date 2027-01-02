package io.github.tledkov.hikelists.ui.food

import io.github.tledkov.hikelists.domain.WeightUnit
import io.github.tledkov.hikelists.domain.food.FoodProduct
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FoodQuantityTest {

    private val en = Locale.US

    private val weightProduct = FoodProduct(id = 1, foodGroupId = null, name = "Rice")
    private val pieceProduct = FoodProduct(
        id = 2, foodGroupId = null, name = "Can", measureType = FoodProduct.MeasureType.PIECE,
        unitWeightGr = 338, pieceUnitLabel = "can",
    )

    @Test
    fun `metric step and minimum are 5 grams`() {
        assertEquals(5, FoodQuantity.step(weightProduct, WeightUnit.GRAM))
        assertEquals(5, FoodQuantity.min(weightProduct, WeightUnit.GRAM))
    }

    @Test
    fun `unknown product behaves like piece`() {
        // Строка «—» (продукт удалён): шаг/минимум 1, как у штучных.
        for (unit in WeightUnit.entries) {
            assertEquals(1, FoodQuantity.step(null, unit))
            assertEquals(1, FoodQuantity.min(null, unit))
        }
    }

    @Test
    fun `imperial step and minimum are half an ounce in grams`() {
        assertEquals(14, FoodQuantity.step(weightProduct, WeightUnit.OUNCE))
        assertEquals(14, FoodQuantity.min(weightProduct, WeightUnit.OUNCE))
        // Имперская система мер и весов считается в унциях даже при фунтах на итогах.
        assertEquals(14, FoodQuantity.step(weightProduct, WeightUnit.POUND))
    }

    @Test
    fun `piece products always step by one regardless of unit`() {
        for (unit in WeightUnit.entries) {
            assertEquals(1, FoodQuantity.step(pieceProduct, unit))
            assertEquals(1, FoodQuantity.min(pieceProduct, unit))
        }
    }

    @Test
    fun `cluster value is whole grams in metric`() {
        assertEquals("90", FoodQuantity.text(90, weightProduct, WeightUnit.GRAM, en))
        assertEquals("0", FoodQuantity.text(0, weightProduct, WeightUnit.GRAM, en))
    }

    @Test
    fun `cluster value is ounces with one decimal in imperial`() {
        assertEquals("3.2", FoodQuantity.text(90, weightProduct, WeightUnit.OUNCE, en))
        // 0.5 oz = 14 г — шаг даёт чистые значения на одном знаке
        assertEquals("0.5", FoodQuantity.text(14, weightProduct, WeightUnit.OUNCE, en))
        assertEquals("1.0", FoodQuantity.text(28, weightProduct, WeightUnit.OUNCE, en))
        assertEquals("17.6", FoodQuantity.text(500, weightProduct, WeightUnit.POUND, en))
    }

    @Test
    fun `cluster value of piece products is plain count`() {
        assertEquals("3", FoodQuantity.text(3, pieceProduct, WeightUnit.OUNCE, en))
        assertEquals("3", FoodQuantity.text(3, pieceProduct, WeightUnit.GRAM, en))
    }

    @Test
    fun `floor never pulls legacy gram values up to the imperial minimum`() {
        // Сид в граммах (5 г) при imperial-настройке: вниз не подтягиваем, вверх можно.
        assertEquals(5, FoodQuantity.floor(weightProduct, WeightUnit.OUNCE, 5))
        assertEquals(14, FoodQuantity.floor(weightProduct, WeightUnit.OUNCE, 90))
        assertEquals(1, FoodQuantity.floor(pieceProduct, WeightUnit.OUNCE, 3))
    }
}
