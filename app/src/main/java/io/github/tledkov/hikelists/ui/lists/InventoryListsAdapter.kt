package io.github.tledkov.hikelists.ui.lists

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.databinding.ListItemBinding
import io.github.tledkov.hikelists.domain.ListNode

/** Строки вкладки «Списки»: дерево в DFS-порядке, отступ = глубина. */
class InventoryListsAdapter(
    private val itemClickListener: ListViewHolder.OnItemClickListener
) : RecyclerView.Adapter<ListViewHolder>() {

    private var nodes: List<ListNode> = emptyList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ListViewHolder {
        val binding: ListItemBinding = ListItemBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ListViewHolder(itemClickListener, binding)
    }

    fun setLists(newNodes: List<ListNode>) {
        val oldNodes = nodes
        nodes = newNodes
        DiffUtil.calculateDiff(ListsDiffCallback(oldNodes, newNodes))
            .dispatchUpdatesTo(this)
    }

    override fun onBindViewHolder(holder: ListViewHolder, position: Int) {
        holder.bind(nodes[position])
    }

    override fun getItemCount() = nodes.size

    private class ListsDiffCallback(
        private val oldNodes: List<ListNode>,
        private val newNodes: List<ListNode>
    ) : DiffUtil.Callback() {

        override fun getOldListSize() = oldNodes.size

        override fun getNewListSize() = newNodes.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int) =
            oldNodes[oldPos].list.id == newNodes[newPos].list.id

        // Поддерево в сравнение обязательно: когда ребёнок переезжает под список
        // (или уезжает), собственный список узла не меняется — без веса/счёта
        // поддерева карточка корня не перебиндится и покажет старые числа.
        override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean {
            val old = oldNodes[oldPos]
            val new = newNodes[newPos]
            return old.list == new.list &&
                old.depth == new.depth &&
                old.subtreeWeightGr == new.subtreeWeightGr &&
                old.subtreeItemCount == new.subtreeItemCount
        }
    }
}
