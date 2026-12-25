package io.github.tledkov.hikelists.ui.lists

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ListItemElementBinding
import io.github.tledkov.hikelists.domain.InventoryList

/**
 * Только отображение: состояние черновика хранится в ListsViewModel,
 * адаптер получает новые снимки через setItems.
 */
class ListItemsAdapter(
    private val itemClickListener: OnItemClickListener
) : RecyclerView.Adapter<ListItemsAdapter.ListItemViewHolder>() {

    private var items: List<InventoryList.UsedItem> = emptyList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ListItemViewHolder {
        val binding: ListItemElementBinding = ListItemElementBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ListItemViewHolder(binding, itemClickListener)
    }

    fun setItems(newItems: List<InventoryList.UsedItem>) {
        val oldItems = items
        items = newItems
        DiffUtil.calculateDiff(UsedItemDiffCallback(oldItems, newItems))
            .dispatchUpdatesTo(this)
    }

    override fun onBindViewHolder(holder: ListItemViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount() = items.size

    private class UsedItemDiffCallback(
        private val oldItems: List<InventoryList.UsedItem>,
        private val newItems: List<InventoryList.UsedItem>
    ) : DiffUtil.Callback() {

        override fun getOldListSize() = oldItems.size

        override fun getNewListSize() = newItems.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int) =
            oldItems[oldPos].item.id == newItems[newPos].item.id

        override fun areContentsTheSame(oldPos: Int, newPos: Int) =
            oldItems[oldPos] == newItems[newPos]
    }

    class ListItemViewHolder(
        private val binding: ListItemElementBinding,
        private val itemClickListener: OnItemClickListener
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(usedItem: InventoryList.UsedItem) {
            binding.itemElementName.text = usedItem.item.name
            binding.itemElementCategory.text = usedItem.item.category?.name ?: ""
            binding.itemElementWeight.text = binding.root.context.getString(
                io.github.tledkov.hikelists.R.string.weight_gram,
                usedItem.item.weight.weightGr
            )
            binding.itemElementCount.text = "×${usedItem.count}"

            updateCheckCircle(usedItem)

            binding.itemElementCheckBtn.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    itemClickListener.onItemChecked(position, !usedItem.checked)
                }
            }

            binding.itemElementRemoveBtn.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    itemClickListener.onItemRemoveClicked(position)
                }
            }
        }

        private fun updateCheckCircle(usedItem: InventoryList.UsedItem) {
            val context = binding.root.context

            if (usedItem.checked) {
                binding.itemElementCheckBtn.setImageDrawable(
                    ContextCompat.getDrawable(context, R.drawable.baseline_green_check_24)
                )
                binding.itemElementCheckBtn.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(context, android.R.color.background_light)
                )
            } else {
                binding.itemElementCheckBtn.setImageDrawable(null)
                binding.itemElementCheckBtn.backgroundTintList = ColorStateList.valueOf(
                    usedItem.item.category?.color
                        ?: ContextCompat.getColor(context, android.R.color.background_light)
                )
            }
        }
    }

    interface OnItemClickListener {
        fun onItemChecked(position: Int, isChecked: Boolean)
        fun onItemRemoveClicked(position: Int)
    }
}
