package io.github.tledkov.hikelists.ui.inventory

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.databinding.ItemBinding
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.ui.common.CheckCircleBinder
import io.github.tledkov.hikelists.ui.common.WeightFormatter

class ItemViewHolder(
    private val itemClickListener: ItemAdapter.OnItemClickListener,
    private val binding: ItemBinding
) : RecyclerView.ViewHolder(binding.root) {

    fun bind(item: InventoryItem, checked: Boolean) {
        item.run {
            binding.itemNameText.text = name
            binding.itemDescriptionText.text = description
            binding.itemWeightText.text =
                WeightFormatter.formatItemWeight(itemView.context, weight.weightGr)

            CheckCircleBinder.bind(binding.itemSelectBtn, checked, category?.color)

            // Кружок кликабелен и "съедает" касание — вешаем тот же обработчик,
            // чтобы тап по любой области строки (включая кружок) работал одинаково.
            val onRowClick = View.OnClickListener { view ->
                itemClickListener.onItemClicked(view, item)
            }
            binding.root.setOnClickListener(onRowClick)
            binding.itemSelectBtn.setOnClickListener(onRowClick)
        }
    }
}
