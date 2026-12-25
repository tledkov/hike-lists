package io.github.tledkov.hikelists.ui.lists

import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.databinding.ListItemBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.ui.common.WeightFormatter

class ListViewHolder(
    private val itemClickListener: OnItemClickListener,
    private val binding: ListItemBinding
) : RecyclerView.ViewHolder(binding.root) {

    fun bind(inventoryList: InventoryList) {
        inventoryList.run {
            binding.listItemName.text = name
            binding.listItemDescription.text = description

            binding.listItemWeight.text =
                WeightFormatter.formatListWeight(itemView.context, weight())

            binding.listItemCount.text = "${items.size} items"

            binding.listItemColor.setBackgroundColor(color)

            binding.root.setOnClickListener {
                itemClickListener.onItemClicked(it, inventoryList)
            }
        }
    }

    interface OnItemClickListener {
        fun onItemClicked(view: android.view.View, item: InventoryList)
    }
}
