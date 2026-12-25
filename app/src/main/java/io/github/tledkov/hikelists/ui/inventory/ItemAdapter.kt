package io.github.tledkov.hikelists.ui.inventory

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.databinding.ItemBinding
import io.github.tledkov.hikelists.domain.InventoryItem

class ItemAdapter(private val itemClickListener: OnItemClickListener) :
    RecyclerView.Adapter<ItemViewHolder>() {

    private var items: List<InventoryItem> = emptyList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ItemViewHolder {
        val binding: ItemBinding = ItemBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )

        return ItemViewHolder(itemClickListener, binding)
    }

    fun setItems(newItems: List<InventoryItem>) {
        val oldItems = items
        items = newItems
        DiffUtil.calculateDiff(ItemsDiffCallback(oldItems, newItems))
            .dispatchUpdatesTo(this)
    }

    override fun onBindViewHolder(holder: ItemViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount() = items.size

    private class ItemsDiffCallback(
        private val oldItems: List<InventoryItem>,
        private val newItems: List<InventoryItem>
    ) : DiffUtil.Callback() {

        override fun getOldListSize() = oldItems.size

        override fun getNewListSize() = newItems.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int) =
            oldItems[oldPos].id == newItems[newPos].id

        override fun areContentsTheSame(oldPos: Int, newPos: Int) =
            oldItems[oldPos] == newItems[newPos]
    }

    interface OnItemClickListener {
        fun onItemClicked(view: View, item: InventoryItem)
    }
}
