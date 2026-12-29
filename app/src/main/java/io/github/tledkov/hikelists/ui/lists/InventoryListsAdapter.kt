package io.github.tledkov.hikelists.ui.lists

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.databinding.ListItemBinding
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.domain.ListTree

/** Строки вкладки «Списки»: дерево в DFS-порядке, отступ = глубина. */
class InventoryListsAdapter(
    private val itemClickListener: ListViewHolder.OnItemClickListener,
    private val dragStartListener: ListViewHolder.OnDragStartListener,
) : RecyclerView.Adapter<ListViewHolder>() {

    private var nodes: List<ListNode> = emptyList()

    /**
     * Ручная сортировка: карточки показывают «ручку» и перетаскиваются.
     * Смена режима перебиндиивает строки — видимость «ручки» не в payload
     * DiffUtil, поэтому простой notifyItemRangeChanged без payload.
     */
    var dragEnabled: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            notifyItemRangeChanged(0, itemCount)
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ListViewHolder {
        val binding: ListItemBinding = ListItemBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ListViewHolder(itemClickListener, dragStartListener, binding)
    }

    fun setLists(newNodes: List<ListNode>) {
        val oldNodes = nodes
        nodes = newNodes
        DiffUtil.calculateDiff(ListsDiffCallback(oldNodes, newNodes))
            .dispatchUpdatesTo(this)
    }

    override fun onBindViewHolder(holder: ListViewHolder, position: Int) {
        holder.bind(nodes[position], dragEnabled)
    }

    override fun getItemCount() = nodes.size

    // --- Поддержка перетаскивания (ItemTouchHelper во ListsFragment).

    fun currentNodes(): List<ListNode> = nodes

    fun nodeAt(position: Int): ListNode? = nodes.getOrNull(position)

    /** Размер поддерева в плоских строках от позиции (строка + потомки подряд). */
    fun subtreeSizeAt(position: Int): Int = ListTree.subtreeSize(nodes, position)

    /**
     * Переносит блок «строка + её поддерево» ([from, from+span)) на цель
     * [to]: при движении вверх — перед строкой цели, при движении вниз —
     * за всё поддерево цели. Блок едет построчными notifyItemMoved — так
     * RecyclerView анимирует и многострочные переносы. Новая позиция блока
     * или null — перенос не нужен/невозможен.
     */
    fun moveDraggedBlock(from: Int, to: Int, span: Int): Int? {
        if (from !in nodes.indices || to !in nodes.indices) return null
        if (to == from || (to > from && to < from + span)) return null

        val movingUp = to < from
        val targetSpan = subtreeSizeAt(to)
        val newFrom = if (movingUp) to else to + targetSpan - span
        if (newFrom == from || newFrom < 0 || newFrom > nodes.size - span) return null

        val moved = nodes.toMutableList()
        if (movingUp) {
            for (j in 0 until span) {
                moved.add(newFrom + j, moved.removeAt(from + j))
                notifyItemMoved(from + j, newFrom + j)
            }
        } else {
            for (j in span - 1 downTo 0) {
                moved.add(newFrom + j, moved.removeAt(from + j))
                notifyItemMoved(from + j, newFrom + j)
            }
        }
        nodes = moved
        return newFrom
    }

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
