package io.github.tledkov.hikelists.ui.settings

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemCategoryBinding
import io.github.tledkov.hikelists.domain.Category

class CategoriesAdapter(
    private val listener: OnCategoryClickListener
) : RecyclerView.Adapter<CategoriesAdapter.CategoryViewHolder>() {

    private var categories: List<Category> = emptyList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CategoryViewHolder {
        val binding: ItemCategoryBinding = ItemCategoryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return CategoryViewHolder(binding, listener)
    }

    fun setCategories(newCategories: List<Category>) {
        val oldCategories = categories
        categories = newCategories
        DiffUtil.calculateDiff(CategoriesDiffCallback(oldCategories, newCategories))
            .dispatchUpdatesTo(this)
    }

    /** Визуальный перенос строки во время drag (запись в БД — на отпускании). */
    fun moveRow(from: Int, to: Int) {
        categories = categories.toMutableList().apply { add(to, removeAt(from)) }
        notifyItemMoved(from, to)
    }

    /** Порядок id после drag — для записи в репозиторий. */
    fun currentIds(): List<Int> = categories.map { it.id }

    override fun onBindViewHolder(holder: CategoryViewHolder, position: Int) {
        holder.bind(categories[position])
    }

    override fun getItemCount() = categories.size

    /**
     * [areContentsTheSame] не сравнивает manualOrder: после drag-записи порядок
     * перезаписан у всех строк — перебиндивать карточки из-за этого не нужно.
     */
    private class CategoriesDiffCallback(
        private val oldCategories: List<Category>,
        private val newCategories: List<Category>
    ) : DiffUtil.Callback() {

        override fun getOldListSize() = oldCategories.size

        override fun getNewListSize() = newCategories.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int) =
            oldCategories[oldPos].id == newCategories[newPos].id

        override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean {
            val a = oldCategories[oldPos]
            val b = newCategories[newPos]
            return a.name == b.name && a.color == b.color &&
                a.isBigThree == b.isBigThree && a.isVariable == b.isVariable &&
                a.isFood == b.isFood
        }
    }

    class CategoryViewHolder(
        private val binding: ItemCategoryBinding,
        private val listener: OnCategoryClickListener
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(category: Category) {
            binding.categoryName.text = category.name
            binding.categoryColor.backgroundTintList =
                ColorStateList.valueOf(category.color)

            // Метки — только нестандартные флаги: у категории по умолчанию
            // («не большая тройка», не переменный вес, не еда) подписи нет.
            val labels = buildList<Int> {
                if (category.isBigThree) add(R.string.category_big_three)
                if (category.isVariable) add(R.string.stats_variable_short)
                if (category.isFood) add(R.string.category_food)
            }
            binding.categoryFlags.isVisible = labels.isNotEmpty()
            binding.categoryFlags.text = labels.joinToString(" · ") {
                binding.root.context.getString(it)
            }

            binding.root.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    listener.onCategoryEditClicked(category)
                }
            }

            binding.categoryDeleteBtn.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    listener.onCategoryDeleteClicked(category)
                }
            }
        }
    }

    interface OnCategoryClickListener {
        fun onCategoryEditClicked(category: Category)
        fun onCategoryDeleteClicked(category: Category)
    }
}
