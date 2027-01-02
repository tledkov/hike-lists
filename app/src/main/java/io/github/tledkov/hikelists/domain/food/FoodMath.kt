package io.github.tledkov.hikelists.domain.food

import kotlin.math.roundToInt

/**
 * Чистые расчёты раскладки: веса ингредиентов/меню/дней, сводка закупки и
 * матрица «Дни × Приёмы пищи». Без импортов android.* — покрывается JVM-тестами
 * (грабля 1), по аналогии с ListStats/ListTree.
 */
object FoodMath {

    /** Базовый вес количества продукта, г: WEIGHT — само число, PIECE — × вес единицы. */
    fun ingredientGrams(product: FoodProduct?, quantity: Int): Int {
        if (product == null || quantity <= 0) return 0
        return if (product.measureType == FoodProduct.MeasureType.PIECE) {
            quantity * product.unitWeightGr
        } else {
            quantity
        }
    }

    /**
     * Множитель на группу: обычные продукты нормируются на человека
     * (×participantsCount), ненормируемые ([FoodProduct.notNormalizedPerPerson])
     * берутся на весь поход один раз.
     */
    fun groupMultiplier(product: FoodProduct?, participants: Int): Int =
        if (product != null && product.notNormalizedPerPerson) 1 else participants.coerceAtLeast(1)

    /** Вес количества продукта на группу, г (с учётом нормировки и участников). */
    fun effectiveGrams(product: FoodProduct?, quantity: Int, participants: Int): Int =
        ingredientGrams(product, quantity) * groupMultiplier(product, participants)

    /** Вес 1 порции варианта меню, г (как введено, без множителя участников). */
    fun mealWeightGr(option: MealOption, productsById: Map<Int, FoodProduct>): Int =
        option.ingredients.sumOf { ingredientGrams(productsById[it.foodProductId], it.quantity) }

    /** Вес варианта меню на группу, г (ненормируемые продукты не умножаются). */
    fun effectiveMealWeightGr(
        option: MealOption,
        productsById: Map<Int, FoodProduct>,
        participants: Int,
    ): Int = option.ingredients.sumOf {
        effectiveGrams(productsById[it.foodProductId], it.quantity, participants)
    }

    /** Вес дня по его слотам, г (с учётом участников); пустые слоты — 0. */
    fun dayWeightGr(
        slots: List<PlanSlot>,
        optionById: Map<Int, MealOption>,
        productsById: Map<Int, FoodProduct>,
        participants: Int,
    ): Int = slots.sumOf { slot ->
        val option = slot.mealOptionId?.let(optionById::get) ?: return@sumOf 0
        effectiveMealWeightGr(option, productsById, participants)
    }

    /** Вес «Общего на поход», г (правило нормировки то же, что у приёмов пищи). */
    fun extrasWeightGr(
        extras: List<PlanExtra>,
        productsById: Map<Int, FoodProduct>,
        participants: Int,
    ): Int = extras.sumOf { effectiveGrams(productsById[it.foodProductId], it.quantity, participants) }

    /**
     * Сводка раскладки: веса дней на 1 человека (как введено в меню), вес
     * «Общего на поход» на 1 человека и общий вес на группу (с учётом
     * participantsCount и ненормируемых продуктов).
     */
    fun stats(
        plan: FoodPlan,
        optionById: Map<Int, MealOption>,
        productsById: Map<Int, FoodProduct>,
    ): FoodPlanStats {
        val days = (1..plan.daysCount.coerceAtLeast(0)).map { day ->
            dayWeightGr(plan.slots.filter { it.dayNumber == day }, optionById, productsById, 1)
        }
        val extras = extrasWeightGr(plan.extras, productsById, 1)
        val group =
            dayWeightGr(plan.slots, optionById, productsById, plan.participantsCount) +
                extrasWeightGr(plan.extras, productsById, plan.participantsCount)
        return FoodPlanStats(
            daysGr = days,
            extrasGr = extras,
            perPersonGr = days.sum() + extras,
            groupGr = group,
        )
    }

    /**
     * Сводка закупки: ингредиенты всех слотов и «Общего на поход», агрегированные
     * по продуктам (количество и вес — на группу), сгруппированные по типам.
     * Группы и продукты внутри — по убыванию веса; продукты без типа — в группе
     * null. Незнакомые продукты (битые ссылки) пропускаются.
     */
    fun shopping(
        plan: FoodPlan,
        optionById: Map<Int, MealOption>,
        productsById: Map<Int, FoodProduct>,
        groupsById: Map<Int, FoodGroup>,
    ): List<ShoppingGroup> {
        class Acc(val product: FoodProduct) {
            var qty = 0
            var gr = 0
        }

        val acc = LinkedHashMap<Int, Acc>()

        fun add(productId: Int, quantity: Int) {
            val product = productsById[productId] ?: return
            val entry = acc.getOrPut(productId) { Acc(product) }
            entry.qty += quantity * groupMultiplier(product, plan.participantsCount)
            entry.gr += effectiveGrams(product, quantity, plan.participantsCount)
        }

        plan.extras.forEach { add(it.foodProductId, it.quantity) }
        plan.slots.forEach { slot ->
            slot.mealOptionId?.let(optionById::get)?.ingredients?.forEach { add(it.foodProductId, it.quantity) }
        }

        val byGroup = LinkedHashMap<Int?, MutableList<ShoppingItem>>()
        acc.values
            .map { ShoppingItem(it.product, it.qty, it.gr) }
            .sortedByDescending { it.totalGr }
            .forEach { item ->
                byGroup.getOrPut(item.product.foodGroupId) { mutableListOf() }.add(item)
            }

        return byGroup.entries
            .map { (groupId, items) ->
                ShoppingGroup(groupId?.let(groupsById::get), items.toList(), items.sumOf { it.totalGr })
            }
            .sortedByDescending { it.totalGr }
    }

    /**
     * Матрица «Дни × Приёмы пищи»: по слоту на ячейку (несколько слотов одного
     * типа — несколько ячеек), веса — на группу. Дни без слотов дают пустую
     * карту ячеек.
     */
    fun matrix(
        plan: FoodPlan,
        optionById: Map<Int, MealOption>,
        productsById: Map<Int, FoodProduct>,
    ): List<MatrixDay> = (1..plan.daysCount.coerceAtLeast(0)).map { day ->
        val cells = linkedMapOf<MealType, MutableList<MatrixCell>>()
        plan.slots
            .filter { it.dayNumber == day }
            .sortedBy { it.sortOrder }
            .forEach { slot ->
                val option = slot.mealOptionId?.let(optionById::get) ?: return@forEach
                cells.getOrPut(slot.mealType) { mutableListOf() }.add(
                    MatrixCell(
                        optionId = option.id,
                        optionName = option.name,
                        weightGr = effectiveMealWeightGr(option, productsById, plan.participantsCount),
                    )
                )
            }
        MatrixDay(
            dayNumber = day,
            epochDay = plan.startDateEpochDay?.plus((day - 1).toLong()),
            cells = cells,
            dayGr = cells.values.sumOf { column -> column.sumOf { it.weightGr } },
        )
    }

    /** Суммарный вес «Общего на поход» на группу — для строки матрицы/экспорта. */
    fun extrasGroupGr(plan: FoodPlan, productsById: Map<Int, FoodProduct>): Int =
        extrasWeightGr(plan.extras, productsById, plan.participantsCount)
}

/** Итоги раскладки (см. [FoodMath.stats]). */
data class FoodPlanStats(
    /** Вес каждого дня на 1 человека, г. */
    val daysGr: List<Int>,
    /** «Общее на поход» на 1 человека, г. */
    val extrasGr: Int,
    /** Весь поход на 1 человека, г. */
    val perPersonGr: Int,
    /** Весь поход на группу (участники и ненормируемые учтены), г. */
    val groupGr: Int,
) {
    val daysCount: Int get() = daysGr.size

    /** Средний вес в день на 1 человека, г (округление до целого). */
    val avgPerDayPerPerson: Int
        get() = if (daysGr.isEmpty()) 0 else (perPersonGr.toDouble() / daysGr.size).roundToInt()

    val minDayGr: Int get() = daysGr.minOrNull() ?: 0
    val maxDayGr: Int get() = daysGr.maxOrNull() ?: 0
}

/** Строка закупки по продукту: количество и вес на группу. */
data class ShoppingItem(
    val product: FoodProduct,
    /** Суммарное количество: г для WEIGHT, шт/пак для PIECE. */
    val totalQuantity: Int,
    val totalGr: Int,
)

/** Закупка, сгруппированная по типу продуктов; [group] = null — «без типа». */
data class ShoppingGroup(
    val group: FoodGroup?,
    val items: List<ShoppingItem>,
    val totalGr: Int,
)

/** Ячейка матрицы: назначенный вариант меню и его вес на группу. */
data class MatrixCell(
    val optionId: Int,
    val optionName: String,
    val weightGr: Int,
)

/** Строка матрицы по дню; [epochDay] = null, если даты не заданы. */
data class MatrixDay(
    val dayNumber: Int,
    val epochDay: Long?,
    /** Непустые колонки приёма пищи (в порядке добавления типов). */
    val cells: Map<MealType, List<MatrixCell>>,
    val dayGr: Int,
)
