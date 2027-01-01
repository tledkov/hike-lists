package io.github.tledkov.hikelists.domain.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Тесты чистых расчётов раскладки. Фикстура повторяет демо-набор прототипа
 * («Поход на Енисей — питание»: 3 035 г на 1 чел., дни 250–489 г).
 */
class FoodMathTest {

    private val groups = listOf(
        FoodGroup(1, "Крупы и макароны", 0xFFFFB74D.toInt(), 0),
        FoodGroup(2, "Мясо и белок", 0xFFE57373.toInt(), 1),
        FoodGroup(3, "Овощи и сухофрукты", 0xFFAED581.toInt(), 2),
        FoodGroup(4, "Сладости и перекус", 0xFFBA68C8.toInt(), 3),
        FoodGroup(5, "Напитки", 0xFF64B5F6.toInt(), 4),
        FoodGroup(6, "Масло и специи", 0xFFFFD54F.toInt(), 5),
    )

    private val products = listOf(
        FoodProduct(1, 1, "Греча", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(2, 1, "Овсяные хлопья", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(3, 1, "Кускус", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(4, 2, "Сушёное мясо", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(5, 2, "Сублим. курица", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(6, 2, "Сыр твёрдый", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(7, 3, "Сушёные овощи", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(8, 3, "Изюм", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(9, 4, "Конфеты А", FoodProduct.MeasureType.PIECE, unitWeightGr = 15, pieceUnitLabel = "шт"),
        FoodProduct(10, 4, "Орехи жареные", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(11, 4, "Шоколадный батончик", FoodProduct.MeasureType.PIECE, unitWeightGr = 40, pieceUnitLabel = "шт"),
        FoodProduct(12, 5, "Чай", FoodProduct.MeasureType.PIECE, unitWeightGr = 2, pieceUnitLabel = "пак."),
        FoodProduct(13, 5, "Кофе 3-в-1", FoodProduct.MeasureType.PIECE, unitWeightGr = 15, pieceUnitLabel = "пак."),
        FoodProduct(14, 5, "Молоко сухое", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(15, 6, "Масло топлёное", FoodProduct.MeasureType.WEIGHT),
        FoodProduct(16, 6, "Соль и специи", FoodProduct.MeasureType.WEIGHT),
        // Ненормируемый: банки тушёнки берутся на группу целиком
        FoodProduct(
            17, 2, "Тушёнка (банка)", FoodProduct.MeasureType.PIECE,
            unitWeightGr = 340, pieceUnitLabel = "банк.", notNormalizedPerPerson = true,
        ),
        FoodProduct(18, null, "Без типа", FoodProduct.MeasureType.WEIGHT),
    )

    private val options = listOf(
        MealOption(
            1, "Ужин 1: Греча с мясом", MealType.DINNER,
            ingredients = listOf(
                MealIngredient(foodProductId = 1, quantity = 90, sortOrder = 0),
                MealIngredient(foodProductId = 4, quantity = 35, sortOrder = 1),
                MealIngredient(foodProductId = 7, quantity = 5, sortOrder = 2),
                MealIngredient(foodProductId = 12, quantity = 2, sortOrder = 3),
                MealIngredient(foodProductId = 9, quantity = 2, sortOrder = 4),
            ),
        ),
        MealOption(
            2, "Ужин 2: Кускус с курицей", MealType.DINNER,
            ingredients = listOf(
                MealIngredient(foodProductId = 3, quantity = 95, sortOrder = 0),
                MealIngredient(foodProductId = 5, quantity = 40, sortOrder = 1),
                MealIngredient(foodProductId = 7, quantity = 8, sortOrder = 2),
                MealIngredient(foodProductId = 12, quantity = 2, sortOrder = 3),
                MealIngredient(foodProductId = 9, quantity = 2, sortOrder = 4),
            ),
        ),
        MealOption(
            3, "Завтрак 1: Овсянка с изюмом", MealType.BREAKFAST,
            ingredients = listOf(
                MealIngredient(foodProductId = 2, quantity = 80, sortOrder = 0),
                MealIngredient(foodProductId = 14, quantity = 20, sortOrder = 1),
                MealIngredient(foodProductId = 8, quantity = 25, sortOrder = 2),
                MealIngredient(foodProductId = 13, quantity = 1, sortOrder = 3),
            ),
        ),
        MealOption(
            4, "Перекус 1: Карманный набор", MealType.SNACK,
            ingredients = listOf(
                MealIngredient(foodProductId = 10, quantity = 50, sortOrder = 0),
                MealIngredient(foodProductId = 11, quantity = 1, sortOrder = 1),
                MealIngredient(foodProductId = 8, quantity = 20, sortOrder = 2),
            ),
        ),
        MealOption(
            5, "Обед 1: Сыр и мясо", MealType.LUNCH,
            ingredients = listOf(
                MealIngredient(foodProductId = 6, quantity = 40, sortOrder = 0),
                MealIngredient(foodProductId = 4, quantity = 20, sortOrder = 1),
                MealIngredient(foodProductId = 12, quantity = 1, sortOrder = 2),
            ),
        ),
    )

    /** Раскладка прототипа: 7 дней, 1 участник, даты не заданы. */
    private fun yeniseiPlan(
        participants: Int = 1,
        startDate: Long? = null,
        daysCount: Int = 7,
    ): FoodPlan {
        fun slot(day: Int, type: MealType, optionId: Int, order: Int) =
            PlanSlot(dayNumber = day, mealType = type, mealOptionId = optionId, sortOrder = order)

        val slots = mutableListOf<PlanSlot>()
        slots.add(slot(1, MealType.SNACK, 4, 0))
        slots.add(slot(1, MealType.DINNER, 1, 1))
        for (day in 2..6) {
            slots.add(slot(day, MealType.BREAKFAST, 3, 0))
            slots.add(slot(day, MealType.SNACK, 4, 1))
            slots.add(slot(day, MealType.LUNCH, 5, 2))
            slots.add(slot(day, MealType.DINNER, if (day % 2 == 0) 1 else 2, 3))
        }
        slots.add(slot(7, MealType.BREAKFAST, 3, 0))
        slots.add(slot(7, MealType.SNACK, 4, 1))
        slots.removeAll { it.dayNumber > daysCount }

        return FoodPlan(
            id = 1,
            name = "Поход на Енисей — питание",
            color = 0xFF4DB6AC.toInt(),
            daysCount = daysCount,
            participantsCount = participants,
            startDateEpochDay = startDate,
            slots = slots,
            extras = listOf(
                PlanExtra(foodProductId = 15, quantity = 70, sortOrder = 0),
                PlanExtra(foodProductId = 16, quantity = 35, sortOrder = 1),
            ),
        )
    }

    private val productsById = products.associateBy { it.id }
    private val optionsById = options.associateBy { it.id }
    private val groupsById = groups.associateBy { it.id }

    // --- Ингредиенты и варианты меню

    @Test
    fun weightIngredientGrams() {
        val buckwheat = productsById.getValue(1)
        val tea = productsById.getValue(12)
        assertEquals(90, FoodMath.ingredientGrams(buckwheat, 90))
        assertEquals(4, FoodMath.ingredientGrams(tea, 2)) // 2 пак. × 2 г
        assertEquals(0, FoodMath.ingredientGrams(buckwheat, 0))
        assertEquals(0, FoodMath.ingredientGrams(null, 90))
    }

    @Test
    fun mealWeightMatchesPrototype() {
        assertEquals(164, FoodMath.mealWeightGr(optionsById.getValue(1), productsById))
        assertEquals(177, FoodMath.mealWeightGr(optionsById.getValue(2), productsById))
        assertEquals(140, FoodMath.mealWeightGr(optionsById.getValue(3), productsById))
        assertEquals(110, FoodMath.mealWeightGr(optionsById.getValue(4), productsById))
        assertEquals(62, FoodMath.mealWeightGr(optionsById.getValue(5), productsById))
    }

    @Test
    fun unknownProductCountsAsZero() {
        val broken = MealOption(9, "Битый вариант", MealType.DINNER, ingredients = listOf(MealIngredient(foodProductId = 999, quantity = 100)))
        assertEquals(0, FoodMath.mealWeightGr(broken, productsById))
    }

    // --- Нормировка на участников

    @Test
    fun normalizedProductMultipliesByParticipants() {
        val buckwheat = productsById.getValue(1)
        assertEquals(4, FoodMath.groupMultiplier(buckwheat, 4))
        assertEquals(360, FoodMath.effectiveGrams(buckwheat, 90, 4))
    }

    @Test
    fun notNormalizedProductIgnoresParticipants() {
        val stew = productsById.getValue(17)
        assertEquals(1, FoodMath.groupMultiplier(stew, 4))
        assertEquals(680, FoodMath.effectiveGrams(stew, 2, 4))
        // Неизвестный продукт (битая ссылка) считается обычным — нормируемым
        assertEquals(4, FoodMath.groupMultiplier(null, 4))
    }

    @Test
    fun mixedNormalizationStats() {
        // 2 дня, 3 участника: каждый день — Ужин с гречей 100 г и тушёнкой 2 банки
        val stewPlan = FoodPlan(
            id = 2,
            name = "Смешанная нормировка",
            color = 0,
            daysCount = 2,
            participantsCount = 3,
            slots = (1..2).map {
                PlanSlot(dayNumber = it, mealType = MealType.DINNER, mealOptionId = 9, sortOrder = 0)
            },
        )
        val stewOption = MealOption(
            9, "Ужин с тушёнкой", MealType.DINNER,
            ingredients = listOf(
                MealIngredient(foodProductId = 1, quantity = 100), // нормируемая
                MealIngredient(foodProductId = 17, quantity = 2),  // банки на всех
            ),
        )
        val stats = FoodMath.stats(
            stewPlan,
            optionById = mapOf(9 to stewOption),
            productsById = productsById,
        )
        // На 1 человека — как введено (банки целиком считаются в порцию)
        assertEquals(listOf(780, 780), stats.daysGr)
        assertEquals(1560, stats.perPersonGr)
        // На группу: греча 100×3×2 дня, тушёнка 2 банки × 340 г один раз на день
        assertEquals(600 + 680 * 2, stats.groupGr)
    }

    // --- Статистика раскладки

    @Test
    fun statsMatchPrototype() {
        val stats = FoodMath.stats(yeniseiPlan(), optionsById, productsById)
        assertEquals(listOf(274, 476, 489, 476, 489, 476, 250), stats.daysGr)
        assertEquals(105, stats.extrasGr)
        assertEquals(3035, stats.perPersonGr)
        assertEquals(3035, stats.groupGr)
        assertEquals(250, stats.minDayGr)
        assertEquals(489, stats.maxDayGr)
        assertEquals(434, stats.avgPerDayPerPerson) // 3035/7 = 433.6 → 434
    }

    @Test
    fun statsGroupWeightWithParticipants() {
        val stats = FoodMath.stats(yeniseiPlan(participants = 4), optionsById, productsById)
        assertEquals(3035, stats.perPersonGr)
        assertEquals(3035 * 4, stats.groupGr) // все продукты нормируемые
    }

    @Test
    fun emptyPlanHasZeroStats() {
        val empty = FoodPlan(id = 3, name = "Пусто", color = 0, daysCount = 5)
        val stats = FoodMath.stats(empty, optionsById, productsById)
        assertEquals(0, stats.perPersonGr)
        assertEquals(0, stats.avgPerDayPerPerson)
        assertEquals(5, stats.daysCount)
    }

    // --- Закупка

    @Test
    fun shoppingAggregatesByProductAndGroup() {
        val shopping = FoodMath.shopping(yeniseiPlan(), optionsById, productsById, groupsById)
        val grand = shopping.sumOf { it.totalGr }
        assertEquals(3035, grand)

        val byProduct = shopping.flatMap { it.items }.associate { it.product.id to it }
        assertEquals(360, byProduct.getValue(1).totalGr) // греча: 4 ужина × 90
        assertEquals(480, byProduct.getValue(2).totalGr) // овсянка: 6 завтраков × 80
        assertEquals(190, byProduct.getValue(3).totalGr) // кускус: 2 ужина × 95
        assertEquals(17, byProduct.getValue(12).totalQuantity) // чай: 12 пак. из ужинов + 5 из обедов
        assertEquals(34, byProduct.getValue(12).totalGr)
        assertEquals(12, byProduct.getValue(9).totalQuantity) // конфеты: 6 ужинов × 2 шт
        assertEquals(180, byProduct.getValue(9).totalGr)

        val groups = shopping.associate { it.group?.id to it.totalGr }
        assertEquals(1030, groups[1]) // крупы
        assertEquals(520, groups[2]) // мясо и белок
        assertEquals(810, groups[4]) // сладости
        assertEquals(6, shopping.size) // все 6 типов, «без типа» в демо-наборе нет
    }

    @Test
    fun shoppingSortsGroupsAndItemsByWeight() {
        val shopping = FoodMath.shopping(yeniseiPlan(), optionsById, productsById, groupsById)
        assertEquals(shopping.sortedByDescending { it.totalGr }, shopping)
        shopping.forEach { group ->
            assertEquals(group.items.sortedByDescending { it.totalGr }, group.items)
        }
    }

    @Test
    fun shoppingProductWithoutGroupGetsNullGroup() {
        val plan = FoodPlan(
            id = 4, name = "Один продукт", color = 0, daysCount = 1,
            slots = listOf(
                PlanSlot(dayNumber = 1, mealType = MealType.DINNER, mealOptionId = 10, sortOrder = 0)
            ),
        )
        val option = MealOption(10, "Просто ужин", MealType.DINNER, ingredients = listOf(MealIngredient(foodProductId = 18, quantity = 50)))
        val shopping = FoodMath.shopping(plan, mapOf(10 to option), productsById, groupsById)
        assertEquals(1, shopping.size)
        assertNull(shopping[0].group)
        assertEquals("Без типа", shopping[0].items[0].product.name)
    }

    // --- Матрица

    @Test
    fun matrixCellsAndWeights() {
        val matrix = FoodMath.matrix(yeniseiPlan(), optionsById, productsById)
        assertEquals(7, matrix.size)

        val day1 = matrix[0]
        assertEquals(1, day1.dayNumber)
        assertNull(day1.epochDay)
        assertEquals(274, day1.dayGr)
        assertEquals(listOf("Перекус 1: Карманный набор"), day1.cells.getValue(MealType.SNACK).map { it.optionName })
        assertEquals(110, day1.cells.getValue(MealType.SNACK)[0].weightGr)
        assertEquals(164, day1.cells.getValue(MealType.DINNER)[0].weightGr)

        // 7-й день: завтрак + перекус, обеда и ужина нет
        val day7 = matrix[6]
        assertEquals(250, day7.dayGr)
        assertEquals(setOf(MealType.BREAKFAST, MealType.SNACK), day7.cells.keys)
    }

    @Test
    fun matrixEpochDayFromStartDate() {
        val matrix = FoodMath.matrix(yeniseiPlan(startDate = 20_000L), optionsById, productsById)
        assertEquals(20_000L, matrix[0].epochDay)
        assertEquals(20_006L, matrix[6].epochDay)
    }
}
