package io.github.tledkov.hikelists.ui.lists

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.databinding.ListItemBinding
import io.github.tledkov.hikelists.domain.InventoryList

class InventoryListsAdapter(
    private val itemClickListener: ListViewHolder.OnItemClickListener
) : RecyclerView.Adapter<ListViewHolder>() {

    private var lists: List<InventoryList> = emptyList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ListViewHolder {
        val binding: ListItemBinding = ListItemBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ListViewHolder(itemClickListener, binding)
    }

    fun setLists(newLists: List<InventoryList>) {
        val oldLists = lists
        lists = newLists
        DiffUtil.calculateDiff(ListsDiffCallback(oldLists, newLists))
            .dispatchUpdatesTo(this)
    }

    override fun onBindViewHolder(holder: ListViewHolder, position: Int) {
        holder.bind(lists[position])
    }

    override fun getItemCount() = lists.size

    private class ListsDiffCallback(
        private val oldLists: List<InventoryList>,
        private val newLists: List<InventoryList>
    ) : DiffUtil.Callback() {

        override fun getOldListSize() = oldLists.size

        override fun getNewListSize() = newLists.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int) =
            oldLists[oldPos].id == newLists[newPos].id

        override fun areContentsTheSame(oldPos: Int, newPos: Int) =
            oldLists[oldPos] == newLists[newPos]
    }
}
