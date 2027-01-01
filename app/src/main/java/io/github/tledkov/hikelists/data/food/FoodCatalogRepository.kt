package io.github.tledkov.hikelists.data.food

import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodProduct
import kotlinx.coroutines.flow.Flow

/** Справочники «Раскладки»: типы продуктов и продукты. */
interface FoodCatalogRepository {

    fun getAllGroups(): Flow<List<FoodGroup>>

    fun getAllProducts(): Flow<List<FoodProduct>>

    suspend fun upsertGroup(group: FoodGroup): Long

    /**
     * Удаление типа: продукты остаются в справочнике, отвязываясь от него
     * («без типа») — по аналогии с detachCategory у категорий снаряжения.
     */
    suspend fun deleteGroup(groupId: Int)

    /** Ручной порядок справочника после drag: id в новом порядке, перенумерация — в impl. */
    suspend fun reorderGroups(ids: List<Int>)

    suspend fun upsertProduct(product: FoodProduct): Long

    /**
     * Каскадное удаление продукта (Q4): чистит его ингредиенты в вариантах
     * меню и строки «Общего на поход» — внешних ключей нет (грабля 14).
     */
    suspend fun deleteProduct(productId: Int)

    /** Использование продукта: (ингредиентов в меню, раскладок с «Общим на поход»). */
    suspend fun productUsage(productId: Int): ProductUsage
}

data class ProductUsage(
    val ingredientCount: Int,
    val plansWithExtra: Int,
) {
    val isUsed: Boolean get() = ingredientCount > 0 || plansWithExtra > 0
}
