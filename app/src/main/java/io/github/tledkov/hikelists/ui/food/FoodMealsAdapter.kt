package io.github.tledkov.hikelists.ui.food

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemFoodMealRowBinding
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealOption

/**
 * Список вариантов меню: бейдж типа приёма, превью состава, вес 1 порции.
 * Вес и превью считает фрагмент (по снапшотам справочников) — адаптер глупый.
 */
class FoodMealsAdapter(
    private val onClick: (MealOption) -> Unit,
    private val onLongClick: (View, MealOption) -> Unit,
) : RecyclerView.Adapter<FoodMealsAdapter.ViewHolder>() {

    data class MealRow(
        val option: MealOption,
        val weightGr: Int,
        val preview: String,
    )

    private var rows: List<MealRow> = emptyList()

    fun setItems(newRows: List<MealRow>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = rows.size
            override fun getNewListSize() = newRows.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos].option.id == newRows[newPos].option.id

            override fun areContentsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos] == newRows[newPos]
        })
        rows = newRows
        diff.dispatchUpdatesTo(this)
    }

    fun rowAt(position: Int): MealRow = rows[position]

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFoodMealRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(rows[position])
    }

    override fun getItemCount(): Int = rows.size

    inner class ViewHolder(
        private val binding: ItemFoodMealRowBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(row: MealRow) {
            val context = binding.root.context
            val type = row.option.mealType
            binding.foodMealRowStripe.setBackgroundColor(FoodText.mealTypeStripeColor(context, type))
            binding.foodMealRowBadge.setBackgroundColor(FoodText.mealTypeBadgeBg(context, type))
            binding.foodMealRowBadge.setTextColor(FoodText.mealTypeBadgeText(context, type))
            binding.foodMealRowBadge.text = FoodText.mealTypeLabel(context, type).uppercase()
            binding.foodMealRowName.text = row.option.name
            binding.foodMealRowPreview.text = row.preview
            binding.foodMealRowWeight.text = FoodText.weight(context, row.weightGr)
            binding.foodMealRowCount.text = context.getString(R.string.food_meal_count, row.option.ingredients.size)

            binding.root.setOnClickListener { onClick(row.option) }
            binding.root.setOnLongClickListener {
                onLongClick(binding.root, row.option)
                true
            }
        }
    }

    companion object {
        /** Превью состава: имена первых продуктов через запятую. */
        fun previewOf(option: MealOption, productsById: Map<Int, FoodProduct>): String =
            option.ingredients.mapNotNull { productsById[it.foodProductId]?.name }
                .joinToString(", ")
    }
}
