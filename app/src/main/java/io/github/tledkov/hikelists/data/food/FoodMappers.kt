package io.github.tledkov.hikelists.data.food

import io.github.tledkov.hikelists.data.entity.FoodGroupEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity
import io.github.tledkov.hikelists.data.entity.FoodProductEntity
import io.github.tledkov.hikelists.data.entity.MealOptionEntity
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodPlan
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealIngredient
import io.github.tledkov.hikelists.domain.food.MealOption
import io.github.tledkov.hikelists.domain.food.MealType
import io.github.tledkov.hikelists.domain.food.PlanExtra
import io.github.tledkov.hikelists.domain.food.PlanSlot

/** Entity ⇄ Domain для модуля «Раскладка»; enum-значения хранятся строками имени. */

fun FoodGroupEntity.toDomain(): FoodGroup =
    FoodGroup(id = id, name = name, color = color, manualOrder = manualOrder)

fun FoodGroup.toEntity(): FoodGroupEntity =
    FoodGroupEntity(id = id, name = name, color = color, manualOrder = manualOrder)

fun FoodProductEntity.toDomain(): FoodProduct =
    FoodProduct(
        id = id,
        foodGroupId = foodGroupId,
        name = name,
        measureType = measureType.toMeasureType(),
        unitWeightGr = unitWeightGr,
        pieceUnitLabel = pieceUnitLabel,
        notNormalizedPerPerson = notNormalizedPerPerson,
        description = description,
    )

fun FoodProduct.toEntity(): FoodProductEntity =
    FoodProductEntity(
        id = id,
        foodGroupId = foodGroupId,
        name = name,
        measureType = measureType.name,
        unitWeightGr = unitWeightGr,
        pieceUnitLabel = pieceUnitLabel,
        notNormalizedPerPerson = notNormalizedPerPerson,
        description = description,
    )

fun MealOptionEntity.toDomain(ingredients: List<MealIngredient>): MealOption =
    MealOption(
        id = id,
        name = name,
        mealType = mealType.toMealType(),
        description = description,
        savedAt = savedAt,
        ingredients = ingredients,
    )

fun MealOption.toEntity(): MealOptionEntity =
    MealOptionEntity(
        id = id,
        name = name,
        mealType = mealType.name,
        description = description,
        savedAt = savedAt,
    )

fun MealIngredient.toEntity(optionId: Int): MealOptionIngredientEntity =
    MealOptionIngredientEntity(
        id = id,
        mealOptionId = optionId,
        foodProductId = foodProductId,
        quantity = quantity,
        sortOrder = sortOrder,
    )

fun MealOptionIngredientEntity.toDomain(): MealIngredient =
    MealIngredient(
        id = id,
        foodProductId = foodProductId,
        quantity = quantity,
        sortOrder = sortOrder,
    )

fun FoodPlanEntity.toDomain(slots: List<PlanSlot>, extras: List<PlanExtra>): FoodPlan =
    FoodPlan(
        id = id,
        name = name,
        description = description,
        color = color,
        daysCount = daysCount,
        participantsCount = participantsCount,
        startDateEpochDay = startDate,
        savedAt = savedAt,
        slots = slots,
        extras = extras,
    )

fun FoodPlan.toEntity(): FoodPlanEntity =
    FoodPlanEntity(
        id = id,
        name = name,
        description = description,
        color = color,
        daysCount = daysCount,
        participantsCount = participantsCount,
        startDate = startDateEpochDay,
        savedAt = savedAt,
    )

fun PlanSlot.toEntity(planId: Int): FoodPlanSlotEntity =
    FoodPlanSlotEntity(
        id = id,
        foodPlanId = planId,
        dayNumber = dayNumber,
        mealType = mealType.name,
        mealOptionId = mealOptionId,
        sortOrder = sortOrder,
    )

fun FoodPlanSlotEntity.toDomain(): PlanSlot =
    PlanSlot(
        id = id,
        dayNumber = dayNumber,
        mealType = mealType.toMealType(),
        mealOptionId = mealOptionId,
        sortOrder = sortOrder,
    )

fun PlanExtra.toEntity(planId: Int): FoodPlanExtraEntity =
    FoodPlanExtraEntity(
        id = id,
        foodPlanId = planId,
        foodProductId = foodProductId,
        quantity = quantity,
        sortOrder = sortOrder,
    )

fun FoodPlanExtraEntity.toDomain(): PlanExtra =
    PlanExtra(
        id = id,
        foodProductId = foodProductId,
        quantity = quantity,
        sortOrder = sortOrder,
    )

/** Неизвестное значение строки (битые данные/старые копии) → WEIGHT — безопасный дефолт. */
fun String.toMeasureType(): FoodProduct.MeasureType =
    runCatching { FoodProduct.MeasureType.valueOf(this) }.getOrDefault(FoodProduct.MeasureType.WEIGHT)

/** Неизвестное значение строки (битые данные/старые копии) → BREAKFAST (первый тип). */
fun String.toMealType(): MealType =
    runCatching { MealType.valueOf(this) }.getOrDefault(MealType.BREAKFAST)
