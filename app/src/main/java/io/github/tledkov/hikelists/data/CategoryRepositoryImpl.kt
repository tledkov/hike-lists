package io.github.tledkov.hikelists.data

import androidx.room.withTransaction
import io.github.tledkov.hikelists.data.entity.CategoryEntity
import io.github.tledkov.hikelists.domain.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CategoryRepositoryImpl(
    private val db: HikeListsDatabase
) : CategoryRepository {

    override suspend fun insert(category: Category): Long {
        return db.categoryDao().insert(convert(withAutoOrder(category)))
    }

    override suspend fun upsert(category: Category): Long {
        return db.categoryDao().upsert(convert(withAutoOrder(category)))
    }

    override suspend fun delete(category: Category) {
        db.categoryDao().deleteById(category.id)
    }

    override suspend fun deleteById(id: Int) {
        db.categoryDao().deleteById(id)
    }

    override suspend fun getById(id: Int): Category? {
        return db.categoryDao().getById(id)?.let { convert(it) }
    }

    override fun getAllCategories(): Flow<List<Category>> {
        return db.categoryDao().getAllCategories().map { it.map { convert(it) } }
    }

    /** Ручной порядок справочника: плоская перенумерация 0..n-1 одной транзакцией. */
    override suspend fun reorder(ids: List<Int>) {
        db.withTransaction {
            ids.forEachIndexed { index, id -> db.categoryDao().updateManualOrder(id, index) }
        }
    }

    /** Новая категория (id = 0) становится последней в ручной сортировке. */
    private suspend fun withAutoOrder(category: Category): Category =
        if (category.id != 0) category
        else category.copy(manualOrder = (db.categoryDao().maxManualOrder() ?: -1) + 1)

    private fun convert(cat: CategoryEntity): Category =
        Category(
            cat.id,
            cat.name,
            cat.description,
            cat.color,
            cat.isBigThree,
            cat.isVariable,
            cat.isFood,
            cat.manualOrder,
        )

    private fun convert(cat: Category): CategoryEntity =
        CategoryEntity(
            cat.id,
            cat.name,
            cat.description,
            cat.color,
            cat.isBigThree,
            cat.isVariable,
            cat.isFood,
            cat.manualOrder,
        )
}
