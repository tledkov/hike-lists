package io.github.tledkov.hikelists.ui.food

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemFoodProductRowBinding
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodProduct

/** Строка продукта: полоска типа, имя, тип учёта; справа — имя типа. */
class FoodProductsAdapter(
    private val onClick: (FoodProduct) -> Unit,
    private val onLongClick: (View, FoodProduct) -> Unit,
) : RecyclerView.Adapter<FoodProductsAdapter.ViewHolder>() {

    data class ProductRow(
        val product: FoodProduct,
        val group: FoodGroup?,
        val measureInfo: String,
        val groupName: String,
    )

    private var rows: List<ProductRow> = emptyList()

    fun setItems(newRows: List<ProductRow>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = rows.size
            override fun getNewListSize() = newRows.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos].product.id == newRows[newPos].product.id

            override fun areContentsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos] == newRows[newPos]
        })
        rows = newRows
        diff.dispatchUpdatesTo(this)
    }

    fun rowAt(position: Int): ProductRow = rows[position]

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFoodProductRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(rows[position])
    }

    override fun getItemCount(): Int = rows.size

    inner class ViewHolder(
        private val binding: ItemFoodProductRowBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(row: ProductRow) {
            val context = binding.root.context
            binding.foodProductRowStripe.setBackgroundColor(
                row.group?.color ?: ContextCompat.getColor(context, R.color.stripe_uncategorized)
            )
            binding.foodProductRowName.text = row.product.name
            binding.foodProductRowMeasure.text = row.measureInfo
            binding.foodProductRowGroup.text = row.groupName

            binding.root.setOnClickListener { onClick(row.product) }
            binding.root.setOnLongClickListener {
                onLongClick(binding.root, row.product)
                true
            }
        }
    }
}
