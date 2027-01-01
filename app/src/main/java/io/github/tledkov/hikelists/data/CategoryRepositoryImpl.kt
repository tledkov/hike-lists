package io.github.tledkov.hikelists.data

import io.github.tledkov.hikelists.data.entity.CategoryEntity
import io.github.tledkov.hikelists.domain.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CategoryRepositoryImpl(
    private val categoryDao: CategoryDao
) : CategoryRepository {

    override suspend fun insert(category: Category): Long {
        return categoryDao.insert(convert(category))
    }

    override suspend fun upsert(category: Category): Long {
        return categoryDao.upsert(convert(category))
    }

    override suspend fun delete(category: Category) {
        categoryDao.deleteById(category.id)
    }

    override suspend fun deleteById(id: Int) {
        categoryDao.deleteById(id)
    }

    override suspend fun getById(id: Int): Category? {
        return categoryDao.getById(id)?.let { convert(it) }
    }

    override fun getAllCategories(): Flow<List<Category>> {
        return categoryDao.getAllCategories().map { it.map { convert(it) } }
    }

    private fun convert(cat: CategoryEntity): Category =
        Category(
            cat.id,
            cat.name,
            cat.description,
            cat.color,
            cat.isBigThree,
            cat.isVariable,
            cat.isFood,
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
        )
}
