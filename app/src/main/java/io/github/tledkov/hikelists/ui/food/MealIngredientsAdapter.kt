package io.github.tledkov.hikelists.ui.food

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemMealIngredientBinding
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealIngredient

/**
 * Строки ингредиентов редактора меню. Локальное состояние editingIndex — какой
 * кластер ± открыт (как editingPosition в ListItemsAdapter); выделение CAB
 * ведёт фрагмент через setSelectedIndices.
 */
class MealIngredientsAdapter(
    private val onRowClick: () -> Unit,
    private val onQuantityChange: (index: Int, delta: Int) -> Unit,
    private val onLongClick: (index: Int) -> Unit,
) : RecyclerView.Adapter<MealIngredientsAdapter.ViewHolder>() {

    data class IngredientRow(
        val index: Int,
        val ingredient: MealIngredient,
        val product: FoodProduct?,
        val group: FoodGroup?,
        val qtyText: String,
    )

    private var rows: List<IngredientRow> = emptyList()
    private var editingIndex: Int? = null
    private var selectedIndices: Set<Int> = emptySet()

    fun setRows(newRows: List<IngredientRow>) {
        rows = newRows
        notifyDataSetChanged()
    }

    fun rowAt(position: Int): IngredientRow = rows[position]

    fun isCountEditing(): Boolean = editingIndex != null

    fun collapseCountEditing() {
        val old = editingIndex ?: return
        editingIndex = null
        notifyItemChanged(positionOfIngredient(old))
    }

    /** Открыть кластер у строки; повторный тап по ней же — закрыть. */
    fun toggleCountEditing(index: Int) {
        val old = editingIndex
        editingIndex = if (editingIndex == index) null else index
        old?.let { notifyItemChanged(positionOfIngredient(it)) }
        if (editingIndex != null) notifyItemChanged(positionOfIngredient(index))
    }

    fun setSelectedIndices(indices: Set<Int>) {
        selectedIndices = indices
        notifyDataSetChanged()
    }

    fun selectedIndices(): Set<Int> = selectedIndices

    private fun positionOfIngredient(index: Int): Int = rows.indexOfFirst { it.index == index }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMealIngredientBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(rows[position])
    }

    override fun getItemCount(): Int = rows.size

    inner class ViewHolder(
        private val binding: ItemMealIngredientBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(row: IngredientRow) {
            val context = binding.root.context
            binding.foodIngStripe.setBackgroundColor(
                row.group?.color ?: ContextCompat.getColor(context, R.color.stripe_uncategorized)
            )
            binding.foodIngName.text = row.product?.name ?: "—"
            binding.foodIngGroup.text = row.group?.name ?: context.getString(R.string.food_product_group_none)

            val editing = editingIndex == row.index
            val selected = row.index in selectedIndices
            binding.foodIngQtyStatic.visibility = if (editing) View.GONE else View.VISIBLE
            binding.foodIngCluster.visibility = if (editing) View.VISIBLE else View.GONE
            binding.foodIngQtyStatic.text = row.qtyText
            binding.foodIngQtyValue.text = row.ingredient.quantity.toString()

            binding.root.setBackgroundResource(if (selected) R.drawable.bg_row_selected else 0)

            binding.root.setOnClickListener {
                if (selectedIndices.isEmpty()) {
                    toggleCountEditing(row.index)
                    onRowClick()
                } else {
                    // Тап в режиме выбора — toggle
                    val newSet = if (row.index in selectedIndices) selectedIndices - row.index
                    else selectedIndices + row.index
                    setSelectedIndices(newSet)
                }
            }
            binding.root.setOnLongClickListener {
                if (selectedIndices.isEmpty()) {
                    collapseCountEditing()
                    onLongClick(row.index)
                    true
                } else {
                    false
                }
            }
            binding.foodIngMinus.setOnClickListener {
                onQuantityChange(row.index, -quantityStep(row.product))
            }
            binding.foodIngPlus.setOnClickListener {
                onQuantityChange(row.index, quantityStep(row.product))
            }
        }
    }

    companion object {
        /** Шаг кластера: граммы — ±5, штуки — ±1; минимум тот же. */
        fun quantityStep(product: FoodProduct?): Int =
            if (product?.measureType == FoodProduct.MeasureType.WEIGHT) 5 else 1

        fun minQuantity(product: FoodProduct?): Int =
            if (product?.measureType == FoodProduct.MeasureType.WEIGHT) 5 else 1
    }
}
