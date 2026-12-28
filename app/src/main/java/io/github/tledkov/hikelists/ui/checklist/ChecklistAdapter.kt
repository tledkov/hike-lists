package io.github.tledkov.hikelists.ui.checklist

import android.content.Context
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemChecklistBinding
import io.github.tledkov.hikelists.databinding.ItemChecklistDividerBinding
import io.github.tledkov.hikelists.databinding.ItemListSectionBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.ui.common.WeightFormatter

/**
 * Чеклист «как в Google» по всему багажу (Q4 → a): неотмеченные предметы корня,
 * ниже секции подсписков (пустые тоже — видна структура багажа), разделитель,
 * за ним отмеченные — зачёркнутые и тусклые. Состояние хранит база, адаптер
 * получает снимки через setTree; переезд строки за разделитель анимируется
 * DiffUtil. Порядок внутри секции — порядок списка (Q3 → a).
 */
class ChecklistAdapter(
    private val onToggle: (listId: Int, usedItem: InventoryList.UsedItem) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed interface Row {
        val stableKey: String

        /** [listId] — список, в котором предмет лежит (отметка пишется в него). */
        data class Item(val listId: Int, val usedItem: InventoryList.UsedItem) : Row {
            override val stableKey get() = "item-$listId-${usedItem.item.id}"
        }

        /** Заголовок секции подсписка; [checkedZone] — раздел «собрано». */
        data class Section(val list: InventoryList, val checkedZone: Boolean) : Row {
            override val stableKey get() = "sec-${if (checkedZone) "c" else "u"}-${list.id}"
        }

        data object Divider : Row {
            override val stableKey = "divider"
        }
    }

    private var rows: List<Row> = emptyList()

    fun setTree(nodes: List<ListNode>) {
        val newRows = buildList {
            val root = nodes.firstOrNull() ?: return@buildList
            // Неотмеченные: свои предметы корня (без заголовка — экран и так его
            // имя), затем секции подсписков в DFS-порядке. Полностью собранный
            // подсписок уезжает в раздел «собрано» целиком, пустой остаётся
            // заголовком — место в багаже видно.
            root.list.items.filterNot { it.checked }
                .forEach { add(Row.Item(root.list.id, it)) }
            nodes.drop(1).forEach { node ->
                val unchecked = node.list.items.filterNot { it.checked }
                if (unchecked.isNotEmpty() || node.list.items.isEmpty()) {
                    add(Row.Section(node.list, checkedZone = false))
                    unchecked.forEach { add(Row.Item(node.list.id, it)) }
                }
            }
            val checkedRows = buildList {
                root.list.items.filter { it.checked }
                    .forEach { add(Row.Item(root.list.id, it)) }
                nodes.drop(1).forEach { node ->
                    val checked = node.list.items.filter { it.checked }
                    if (checked.isNotEmpty()) {
                        add(Row.Section(node.list, checkedZone = true))
                        checked.forEach { add(Row.Item(node.list.id, it)) }
                    }
                }
            }
            if (checkedRows.isNotEmpty()) {
                add(Row.Divider)
                addAll(checkedRows)
            }
        }
        val oldRows = rows
        rows = newRows
        DiffUtil.calculateDiff(DiffCallback(oldRows, newRows)).dispatchUpdatesTo(this)
    }

    override fun getItemViewType(position: Int) = when (rows[position]) {
        is Row.Item -> TYPE_ITEM
        is Row.Section -> TYPE_SECTION
        is Row.Divider -> TYPE_DIVIDER
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_DIVIDER -> DividerViewHolder(
                ItemChecklistDividerBinding.inflate(inflater, parent, false)
            )

            TYPE_SECTION -> SectionViewHolder(
                ItemListSectionBinding.inflate(inflater, parent, false)
            )

            else -> ItemViewHolder(
                ItemChecklistBinding.inflate(inflater, parent, false),
                onToggle,
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Item -> (holder as ItemViewHolder).bind(row.listId, row.usedItem)
            is Row.Section -> (holder as SectionViewHolder).bind(row.list)
            is Row.Divider -> Unit
        }
    }

    override fun getItemCount() = rows.size

    class ItemViewHolder(
        private val binding: ItemChecklistBinding,
        private val onToggle: (listId: Int, usedItem: InventoryList.UsedItem) -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        // Цвета строки из темы — чтобы снимать «тусклое» состояние отмеченной строки.
        private val defaultNameColors = binding.itemChecklistName.textColors
        private val defaultDetailsColors = binding.itemChecklistDetails.textColors

        fun bind(listId: Int, usedItem: InventoryList.UsedItem) {
            val context = binding.root.context
            binding.itemChecklistName.text = usedItem.item.name
            binding.itemChecklistDetails.text = details(context, usedItem)

            // Чекбокс сам переключается по тапу; слушателя изменений нет —
            // при рецикле ViewHolder программная установка не даёт ложных отметок.
            binding.itemChecklistCheckBox.isChecked = usedItem.checked

            val doneColors = ContextCompat.getColorStateList(context, R.color.checklist_done_text)
            binding.itemChecklistName.apply {
                paintFlags = if (usedItem.checked) {
                    paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                } else {
                    paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                }
                setTextColor(if (usedItem.checked) doneColors else defaultNameColors)
            }
            binding.itemChecklistDetails.setTextColor(
                if (usedItem.checked) doneColors else defaultDetailsColors
            )

            val toggle = View.OnClickListener { onToggle(listId, usedItem) }
            binding.root.setOnClickListener(toggle)
            binding.itemChecklistCheckBox.setOnClickListener(toggle)
        }

        /** «×2 · 140 g» — вес всегда, количество, если его больше одного. */
        private fun details(context: Context, usedItem: InventoryList.UsedItem): String {
            val weight = WeightFormatter.formatItemWeight(context, usedItem.item.weight.weightGr)
            return if (usedItem.count > 1) "×${usedItem.count} · $weight" else weight
        }
    }

    class SectionViewHolder(
        private val binding: ItemListSectionBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(list: InventoryList) {
            binding.sectionName.text = list.name
            binding.sectionStripe.setBackgroundColor(list.color)
            binding.sectionWeight.text = WeightFormatter.formatListWeight(
                binding.root.context, list.weight()
            )
        }
    }

    private class DividerViewHolder(
        binding: ItemChecklistDividerBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    private class DiffCallback(
        private val oldRows: List<Row>,
        private val newRows: List<Row>,
    ) : DiffUtil.Callback() {

        override fun getOldListSize() = oldRows.size

        override fun getNewListSize() = newRows.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int) =
            oldRows[oldPos].stableKey == newRows[newPos].stableKey

        override fun areContentsTheSame(oldPos: Int, newPos: Int) =
            oldRows[oldPos] == newRows[newPos]
    }

    private companion object {
        const val TYPE_ITEM = 0
        const val TYPE_DIVIDER = 1
        const val TYPE_SECTION = 2
    }
}
