package io.github.tledkov.hikelists.ui.lists

import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.databinding.ListItemElementBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.ui.common.CheckCircleBinder
import io.github.tledkov.hikelists.ui.common.WeightFormatter

/**
 * Только отображение: состояние черновика хранится в ListsViewModel,
 * адаптер получает новые снимки через setItems.
 * Плюс локальное UI-состояние: какая строка сейчас редактирует количество.
 */
class ListItemsAdapter(
    private val itemClickListener: OnItemClickListener
) : RecyclerView.Adapter<ListItemsAdapter.ListItemViewHolder>() {

    private var items: List<InventoryList.UsedItem> = emptyList()

    private var editingPosition: Int = RecyclerView.NO_POSITION
    private var editingHolder: ListItemViewHolder? = null

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ListItemViewHolder {
        val binding: ListItemElementBinding = ListItemElementBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ListItemViewHolder(
            binding,
            itemClickListener,
            onCountClicked = { position -> openCountEditing(position) },
            onDismissRequested = { collapseCountEditing() },
        )
    }

    fun setItems(newItems: List<InventoryList.UsedItem>) {
        // Состав списка мог измениться извне (применение выбора, сброс отметок) —
        // редактируемая строка могла исчезнуть или сместиться.
        if (editingPosition >= newItems.size) {
            editingPosition = RecyclerView.NO_POSITION
            editingHolder = null
        }

        val oldItems = items
        items = newItems
        DiffUtil.calculateDiff(UsedItemDiffCallback(oldItems, newItems))
            .dispatchUpdatesTo(this)
    }

    fun isCountEditing(): Boolean = editingPosition != RecyclerView.NO_POSITION

    /**
     * Закрыть редактор количества, применив введённое значение.
     * Невалидный ввод откатывается к последнему валидному.
     */
    fun collapseCountEditing() {
        val position = editingPosition
        if (position == RecyclerView.NO_POSITION) return

        val usedItem = items.getOrNull(position)
        val parsed = editingHolder?.currentCountInput()?.trim()?.toIntOrNull()
        if (usedItem != null && parsed != null && parsed >= 1 && parsed != usedItem.count) {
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

    override fun onBindViewHolder(holder: ListItemViewHolder, position: Int) {
        val editing = position == editingPosition
        holder.bind(items[position], editing)

        if (editing) {
            editingHolder = holder
        } else if (editingHolder === holder) {
            editingHolder = null
        }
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
        private val itemClickListener: OnItemClickListener,
        private val onCountClicked: (Int) -> Unit,
        private val onDismissRequested: () -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(usedItem: InventoryList.UsedItem, editing: Boolean) {
            val context = binding.root.context

            binding.itemElementName.text = usedItem.item.name
            binding.itemElementCategory.text = usedItem.item.category?.name ?: ""
            binding.itemElementWeight.text = WeightFormatter.formatItemWeight(
                context,
                usedItem.item.weight.weightGr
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

            CheckCircleBinder.bind(
                binding.itemElementCheckBtn,
                usedItem.checked,
                usedItem.item.category?.color
            )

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

            binding.itemElementCount.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onCountClicked(position)
                }
            }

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

            // Тап по любой неактивной области строки (RecyclerView сам "съедает"
            // касания, поэтому до root-обработчика экрана они не доходят):
            // закрыть редактор количества с применением.
            binding.root.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onDismissRequested()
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

    interface OnItemClickListener {
        fun onItemChecked(position: Int, isChecked: Boolean)
        fun onItemRemoveClicked(position: Int)
        fun onItemCountChanged(position: Int, count: Int)
    }
}
