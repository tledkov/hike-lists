package io.github.tledkov.hikelists.ui.lists

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemListSectionBinding
import io.github.tledkov.hikelists.databinding.ListItemElementBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.ui.common.CategoryStripeBinder
import io.github.tledkov.hikelists.ui.common.WeightFormatter

/**
 * Строки редактора списка: свои предметы (редактор количества), ниже секции
 * подсписков (фаза 9): заголовок с именем и весом, под ним предметы подсписка.
 * Долгий тап на любом предмете включает массовый выбор (CAB шапки экрана):
 * тапы отмечают строки; действия — править (один выбранный), переложить,
 * убрать из списка.
 *
 * Состояние живёт в [ListsViewModel] (черновик + черновики подсписков);
 * адаптер только отображает, новые снимки приходят через setRows.
 * Свои предметы идут первыми — индекс строки OwnItem совпадает с индексом
 * в черновике.
 */
class ListItemsAdapter(
    private val itemClickListener: OnItemClickListener
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    sealed interface EditorRow {
        val stableKey: String

        data class OwnItem(val usedItem: InventoryList.UsedItem) : EditorRow {
            override val stableKey get() = "own-${usedItem.item.id}"
        }

        data class SublistHeader(val sublist: InventoryList) : EditorRow {
            override val stableKey get() = "hdr-${sublist.id}"
        }

        data class SublistItem(val sublistId: Int, val usedItem: InventoryList.UsedItem) : EditorRow {
            override val stableKey get() = "sub-$sublistId-${usedItem.item.id}"
        }
    }

    private var rows: List<EditorRow> = emptyList()

    /** Выбранные строки массового выбора (stableKey); пусто — режим выключен. */
    private var selectedKeys: Set<String> = emptySet()

    private var editingPosition: Int = RecyclerView.NO_POSITION
    private var editingHolder: ItemViewHolder? = null

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderViewHolder(
                ItemListSectionBinding.inflate(inflater, parent, false)
            )

            else -> ItemViewHolder(
                ListItemElementBinding.inflate(inflater, parent, false),
                itemClickListener,
                onCountClicked = { position -> openCountEditing(position) },
                onDismissRequested = { collapseCountEditing() },
            )
        }
    }

    /** Собирает строки: свои предметы, затем секции подсписков. */
    fun setRows(draft: InventoryList, sublists: List<ListsViewModel.SublistDraft>) {
        val newRows = buildList {
            draft.items.forEach { add(EditorRow.OwnItem(it)) }
            sublists.forEach { sub ->
                add(EditorRow.SublistHeader(sub.list))
                sub.list.items.forEach { add(EditorRow.SublistItem(sub.list.id, it)) }
            }
        }
        // Состав мог измениться извне (перенос предметов) — редактор количества
        // мог исчезнуть или сместиться.
        if (editingPosition != RecyclerView.NO_POSITION &&
            (editingPosition >= newRows.size || newRows[editingPosition] !is EditorRow.OwnItem)
        ) {
            editingPosition = RecyclerView.NO_POSITION
            editingHolder = null
        }
        val oldRows = rows
        rows = newRows
        DiffUtil.calculateDiff(RowsDiffCallback(oldRows, newRows)).dispatchUpdatesTo(this)
    }

    fun isCountEditing(): Boolean = editingPosition != RecyclerView.NO_POSITION

    /** Строка по позиции (клик/долгий тап фрагмент разрешает в строку). */
    fun rowAt(position: Int): EditorRow? = rows.getOrNull(position)

    /** Выбранные строки массового выбора (для действий CAB). */
    fun selectedRows(keys: Set<String>): List<EditorRow> = rows.filter { it.stableKey in keys }

    fun setSelectedKeys(keys: Set<String>) {
        selectedKeys = keys
        notifyDataSetChanged()
    }

    /**
     * Закрыть редактор количества, применив введённое значение.
     * Невалидный ввод откатывается к последнему валидному.
     */
    fun collapseCountEditing() {
        val position = editingPosition
        if (position == RecyclerView.NO_POSITION) return

        val row = rows.getOrNull(position) as? EditorRow.OwnItem ?: run {
            editingPosition = RecyclerView.NO_POSITION
            editingHolder = null
            return
        }
        val parsed = editingHolder?.currentCountInput()?.trim()?.toIntOrNull()
        if (parsed != null && parsed >= 1 && parsed != row.usedItem.count) {
            itemClickListener.onItemCountChanged(position, parsed)
        }

        editingPosition = RecyclerView.NO_POSITION
        editingHolder = null
        notifyItemChanged(position)
    }

    private fun openCountEditing(position: Int) {
        if (position == RecyclerView.NO_POSITION || position == editingPosition) return

        val previous = editingPosition
        editingPosition = position
        if (previous != RecyclerView.NO_POSITION) {
            notifyItemChanged(previous)
        }
        notifyItemChanged(position)
    }

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is EditorRow.SublistHeader -> TYPE_HEADER
        is EditorRow.OwnItem -> TYPE_OWN
        is EditorRow.SublistItem -> TYPE_SUBLIST_ITEM
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val selectionActive = selectedKeys.isNotEmpty()
        when (val row = rows[position]) {
            is EditorRow.SublistHeader -> (holder as HeaderViewHolder).bind(row.sublist)

            is EditorRow.OwnItem -> {
                val editing = position == editingPosition
                (holder as ItemViewHolder).bind(
                    row.usedItem,
                    editable = true,
                    editing = editing,
                    selected = row.stableKey in selectedKeys,
                    selectionActive = selectionActive,
                )
                if (editing) {
                    editingHolder = holder
                } else if (editingHolder === holder) {
                    editingHolder = null
                }
            }

            is EditorRow.SublistItem ->
                (holder as ItemViewHolder).bind(
                    row.usedItem,
                    editable = false,
                    editing = false,
                    sublistId = row.sublistId,
                    selected = row.stableKey in selectedKeys,
                    selectionActive = selectionActive,
                )
        }
    }

    override fun getItemCount() = rows.size

    class ItemViewHolder(
        private val binding: ListItemElementBinding,
        private val itemClickListener: OnItemClickListener,
        private val onCountClicked: (Int) -> Unit,
        private val onDismissRequested: () -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(
            usedItem: InventoryList.UsedItem,
            editable: Boolean,
            editing: Boolean,
            sublistId: Int? = null,
            selected: Boolean = false,
            selectionActive: Boolean = false,
        ) {
            val context = binding.root.context

            binding.itemElementName.text = usedItem.item.name
            // Вторая строка — описание предмета (категория видна цветом полоски);
            // пустого описания строки нет вовсе.
            val description = usedItem.item.description
            binding.itemElementCategory.isVisible = description.isNotEmpty()
            binding.itemElementCategory.text = description
            binding.itemElementWeight.text = WeightFormatter.formatItemWeight(
                context,
                usedItem.item.weight.weightGr
            )
            CategoryStripeBinder.bind(binding.itemElementStripe, usedItem.item.category?.color)

            // Предметы подсписка — с отступом от края, как вложение секции
            // (отступ равен полоске-заголовку секции).
            (binding.root.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
                params.marginStart =
                    if (sublistId != null) (SECTION_ITEM_INDENT_DP * context.resources.displayMetrics.density).toInt()
                    else 0
                binding.root.layoutParams = params
            }

            // Выбранные строки массового выбора подсвечиваются фоном (как в инвентаре).
            binding.root.setBackgroundResource(
                if (selected) R.drawable.bg_row_selected else 0
            )

            binding.itemElementNormalCluster.isVisible = !editing
            binding.itemElementEditCluster.isVisible = editing

            if (editing) {
                val countText = usedItem.count.toString()
                if (binding.itemElementCountInput.text.toString() != countText) {
                    binding.itemElementCountInput.setText(countText)
                    binding.itemElementCountInput.setSelection(countText.length)
                }
            } else {
                binding.itemElementCount.text = "×${usedItem.count}"
            }

            // В подсписках предмет не редактируется: без ввода количества.
            // Во время массового выбора количество не трогаем — тап по строке
            // переключает выбор.
            binding.itemElementCount.setOnClickListener(
                if (editable && !selectionActive) View.OnClickListener {
                    onCountClicked(adapterPosition)
                } else null
            )

            binding.itemElementCountMinusBtn.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    itemClickListener.onItemCountChanged(position, maxOf(1, usedItem.count - 1))
                }
            }

            binding.itemElementCountPlusBtn.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    itemClickListener.onItemCountChanged(position, usedItem.count + 1)
                }
            }

            binding.itemElementCountInput.doAfterTextChanged { text ->
                val position = adapterPosition
                val value = text?.toString()?.trim()?.toIntOrNull()
                if (position != RecyclerView.NO_POSITION &&
                    value != null && value >= 1 && value != usedItem.count
                ) {
                    itemClickListener.onItemCountChanged(position, value)
                }
            }

            // Done на клавиатуре закрывает редактор количества с применением.
            binding.itemElementCountInput.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    onDismissRequested()
                    true
                } else {
                    false
                }
            }

            // Тап по строке: в режиме выбора — переключить отметку; иначе закрыть
            // редактор количества с применением (RecyclerView сам "съедает"
            // касания, поэтому до root-обработчика экрана они не доходят).
            binding.root.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    if (selectionActive) {
                        itemClickListener.onItemClicked(position)
                    } else {
                        onDismissRequested()
                    }
                }
            }

            // Долгий тап — включить массовый выбор этой строкой (CAB шапки).
            binding.root.setOnLongClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    itemClickListener.onItemLongClicked(position)
                    true
                } else {
                    false
                }
            }

            if (editing) {
                binding.itemElementCountInput.requestFocus()
            } else {
                binding.itemElementCountInput.clearFocus()
            }
        }

        fun currentCountInput(): String? = binding.itemElementCountInput.text?.toString()
    }

    class HeaderViewHolder(
        private val binding: ItemListSectionBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(sublist: InventoryList) {
            binding.sectionName.text = sublist.name
            binding.sectionStripe.setBackgroundColor(sublist.color)
            binding.sectionWeight.text = WeightFormatter.formatListWeight(
                binding.root.context, sublist.weight()
            )
        }
    }

    private class RowsDiffCallback(
        private val oldRows: List<EditorRow>,
        private val newRows: List<EditorRow>,
    ) : DiffUtil.Callback() {

        override fun getOldListSize() = oldRows.size

        override fun getNewListSize() = newRows.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int) =
            oldRows[oldPos].stableKey == newRows[newPos].stableKey

        override fun areContentsTheSame(oldPos: Int, newPos: Int) =
            oldRows[oldPos] == newRows[newPos]
    }

    interface OnItemClickListener {
        /** Тап по строке в режиме массового выбора: переключить отметку. */
        fun onItemClicked(position: Int)

        /** Количество своего предмета; [position] — индекс в черновике. */
        fun onItemCountChanged(position: Int, count: Int)

        /** Долгий тап: включить массовый выбор этой строкой. */
        fun onItemLongClicked(position: Int)
    }

    private companion object {
        const val TYPE_OWN = 0
        const val TYPE_HEADER = 1
        const val TYPE_SUBLIST_ITEM = 2

        /** Отступ строк предметов подсписка — как у полоски заголовка секции. */
        const val SECTION_ITEM_INDENT_DP = 20
    }
}
