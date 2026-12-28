package io.github.tledkov.hikelists.ui.lists

import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.Menu
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentListsBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.domain.ListTree
import io.github.tledkov.hikelists.ui.common.MenuIcons

class ListsFragment : Fragment(), ListViewHolder.OnItemClickListener {

    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: FragmentListsBinding? = null

    private val binding get() = _binding!!

    private lateinit var listsAdapter: InventoryListsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentListsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initRecyclerView()
        attachSwipeToReparent()

        listsVm.treeRowsLd.observe(viewLifecycleOwner) { rows ->
            listsAdapter.setLists(rows)
            updateIdleMessage(rows)
        }

        listsVm.duplicateCreatedLd.observe(viewLifecycleOwner) { event ->
            event.getIfNotHandled()?.let { newId ->
                openEditor(newId)
            }
        }

        binding.listsToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_add_item -> {
                    val action = ListsFragmentDirections.actionNavigationListsToEditListFragment()
                    requireView().findNavController().navigate(action)
                    true
                }
                R.id.action_duplicate_list -> {
                    showDuplicateDialog()
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Свайпы переносят списки в иерархии (фаза 9): вправо — подсписок «списка
     * сверху» (семантика аутлайнера, Q2 → a), влево — на уровень родителя.
     * Перенос — вместе с поддеревом; недействительные свайпы просто возвращают
     * строку на место (первый список, корень при повышении).
     */
    private fun attachSwipeToReparent() {
        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val callback = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {

            // Перетаскивание не используется — только свайпы.
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder,
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                if (position == RecyclerView.NO_POSITION) return
                // Строку возвращаем на место сразу: ItemTouchHelper анимировал её
                // за экран (translation + alpha=0) и сам не вернёт — свайп здесь
                // действие, а не удаление. Дальше реальные перестановки анимирует
                // поток БД, недействительный свайп не меняет ничего.
                viewHolder.itemView.animate().cancel()
                viewHolder.itemView.translationX = 0f
                viewHolder.itemView.alpha = 1f
                listsAdapter.notifyItemChanged(position)

                val rows: List<ListNode> = listsVm.treeRowsLd.value.orEmpty()
                val row = rows.getOrNull(position) ?: return
                when (direction) {
                    ItemTouchHelper.RIGHT ->
                        ListTree.indentParent(rows, position)?.let { parent ->
                            listsVm.moveListUnder(row.list.id, parent.id)
                        }
                    ItemTouchHelper.LEFT ->
                        listsVm.promoteList(row.list.id)
                }
            }

            override fun onChildDraw(
                c: Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean,
            ) {
                val itemView = viewHolder.itemView
                if (dX != 0f && isCurrentlyActive) {
                    if (dX > 0) {
                        c.drawRect(
                            itemView.left.toFloat(), itemView.top.toFloat(),
                            itemView.left + dX, itemView.bottom.toFloat(),
                            hintPaint.apply { color = SWIPE_INDENT_HINT },
                        )
                        drawHint(
                            c, itemView.left + hintEdge(itemView), itemView,
                            R.drawable.baseline_chevron_right_24, "#1B5E20".toColorInt()
                        )
                    } else {
                        c.drawRect(
                            itemView.right + dX, itemView.top.toFloat(),
                            itemView.right.toFloat(), itemView.bottom.toFloat(),
                            hintPaint.apply { color = SWIPE_PROMOTE_HINT },
                        )
                        drawHint(
                            c, itemView.right - hintEdge(itemView) - iconSize(itemView), itemView,
                            R.drawable.baseline_chevron_left_24, "#455A64".toColorInt()
                        )
                    }
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(binding.listsList)
    }

    /** Шеврон-подсказка у края строки; x — левый край иконки. */
    private fun drawHint(c: Canvas, x: Float, itemView: View, iconRes: Int, tint: Int) {
        val icon = ContextCompat.getDrawable(requireContext(), iconRes) ?: return
        icon.setTint(tint)
        val size = iconSize(itemView)
        val top = itemView.top + (itemView.height - size) / 2
        icon.setBounds(x.toInt(), top, (x + size).toInt(), top + size)
        icon.draw(c)
    }

    private fun iconSize(itemView: View): Int = (24 * itemView.resources.displayMetrics.density).toInt()

    private fun hintEdge(itemView: View): Float = itemView.height / 4f

    private fun showDuplicateDialog() {
        val rows = listsVm.treeRowsLd.value.orEmpty()
        if (rows.isEmpty()) return

        // Подсписки помечаем отступом, чтобы имя было однозначным.
        val names = rows.map { "— ".repeat(it.depth) + it.list.name }.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.duplicate_list)
            .setItems(names) { _, which ->
                listsVm.duplicateList(rows[which].list)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openEditor(listId: Int) {
        val action = ListsFragmentDirections.actionNavigationListsToEditListFragment(listId)
        requireView().findNavController().navigate(action)
    }

    private fun initRecyclerView() {
        listsAdapter = InventoryListsAdapter(this)

        with(binding.listsList) {
            layoutManager = LinearLayoutManager(context)
            adapter = listsAdapter
            // ВАЖНО: setHasFixedSize(true) здесь нельзя — высота списка зависит
            // от содержимого, и с флагом RecyclerView перестаёт переразмечаться
            // при приходе данных (пустой экран после рестарта).
        }
    }

    private fun updateIdleMessage(rows: List<ListNode>) {
        binding.listsIdleMessageText.isVisible = rows.isEmpty()
        // Дублировать нечего — прячем пункт меню.
        binding.listsToolbar.menu.findItem(R.id.action_duplicate_list).isVisible = rows.isNotEmpty()
    }

    override fun onItemClicked(view: View, item: InventoryList) {
        openEditor(item.id)
    }

    override fun onItemLongClicked(view: View, item: InventoryList): Boolean {
        showListMenu(view, item)
        return true
    }

    /**
     * Контекстное меню карточки списка (долгий тап): прямой вход в чеклист
     * без захода в редактор и удаление списка (каскад — с поддеревом, как
     * Delete в редакторе, без подтверждения). Иконки слева от названий —
     * правило интерфейса (MenuIcons + тинт темы).
     */
    private fun showListMenu(anchor: View, item: InventoryList) {
        val popup = PopupMenu(requireContext(), anchor)
        MenuIcons.show(popup.menu)
        val iconTint = MaterialColors.getColor(anchor, android.R.attr.colorControlNormal)

        fun menuItem(id: Int, titleRes: Int, iconRes: Int) {
            popup.menu.add(Menu.NONE, id, Menu.NONE, titleRes).icon =
                AppCompatResources.getDrawable(requireContext(), iconRes)
                    ?.apply { setTint(iconTint) }
        }
        menuItem(MENU_CHECKLIST, R.string.checklist, R.drawable.checklist_24px)
        menuItem(MENU_DELETE, R.string.delete, R.drawable.baseline_delete_24)

        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                MENU_CHECKLIST -> {
                    requireView().findNavController().navigate(
                        ListsFragmentDirections.actionNavigationListsToChecklistFragment(item.id)
                    )
                    true
                }
                MENU_DELETE -> {
                    listsVm.deleteList(item.id)
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        /** Спокойные подсказки фона при свайпе: вправо — «углубить», влево — «поднять». */
        const val SWIPE_INDENT_HINT = 0xFFC8E6C9.toInt()
        const val SWIPE_PROMOTE_HINT = 0xFFCFD8DC.toInt()

        /** Пункты контекстного меню карточки списка. */
        const val MENU_CHECKLIST = Menu.FIRST
        const val MENU_DELETE = Menu.FIRST + 1
    }
}
