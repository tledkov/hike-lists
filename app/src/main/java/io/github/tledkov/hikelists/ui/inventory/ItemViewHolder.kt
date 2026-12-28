package io.github.tledkov.hikelists.ui.inventory

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemBinding
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.ui.common.CategoryStripeBinder
import io.github.tledkov.hikelists.ui.common.WeightFormatter

class ItemViewHolder(
    private val itemClickListener: ItemAdapter.OnItemClickListener,
    private val binding: ItemBinding
) : RecyclerView.ViewHolder(binding.root) {

    fun bind(item: InventoryItem, selected: Boolean) {
        item.run {
            binding.itemNameText.text = name
            binding.itemDescriptionText.text = description
            binding.itemWeightText.text =
                WeightFormatter.formatItemWeight(itemView.context, weight.weightGr)

            CategoryStripeBinder.bind(binding.itemStripe, category?.color)

        // Выбранные строки подсвечиваются фоном (пикер и мультиселект инвентаря).
        binding.root.setBackgroundResource(if (selected) R.drawable.bg_row_selected else 0)

        binding.root.setOnClickListener { view ->
            itemClickListener.onItemClicked(view, item)
        }
        binding.root.setOnLongClickListener { view ->
            itemClickListener.onItemLongClicked(view, item)
        }
    }
}
}
