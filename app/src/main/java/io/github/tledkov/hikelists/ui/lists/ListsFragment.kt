package io.github.tledkov.hikelists.ui.lists

import android.app.AlertDialog
import android.os.Bundle
import android.view.Menu
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.appcompat.content.res.AppCompatResources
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
import io.github.tledkov.hikelists.domain.ListSort
import io.github.tledkov.hikelists.domain.ListTree
import io.github.tledkov.hikelists.ui.common.MenuIcons
import kotlin.math.abs
import kotlin.math.roundToInt

class ListsFragment : Fragment(),
    ListViewHolder.OnItemClickListener {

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
    private lateinit var itemTouchHelper: ItemTouchHelper
    private lateinit var dragCallback: DragReorderCallback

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
        attachDragToReorder()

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
                R.id.action_sort_lists -> {
                    showSortPopup()
                    true
                }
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
     * Перетаскивание списков (все режимы сортировки): вертикально — порядок
     * (сохраняется только в ручной сортировке), горизонтальный сдвиг карточки —
     * глубина в иерархии (семантика аутлайнера: «ниже и правее родителя» →
     * подсписок). Блок едет вместе с поддеревом; иерархия без перетаскивания —
     * «Переместить список» в контекстном меню карточки. Свайпов нет.
     *
     * Тянуть можно с любого места карточки: слушатель ниже ловит движение
     * за порогом slop и запускает drag раньше, чем RecyclerView включил бы
     * прокрутку.
     */
    private fun attachDragToReorder() {
        dragCallback = DragReorderCallback()
        attachDragFromCardBody()
        itemTouchHelper = ItemTouchHelper(dragCallback)
        itemTouchHelper.attachToRecyclerView(binding.listsList)
    }

    /**
     * Запуск перетаскивания движением с любого места карточки. Слушатель
     * добавляется ДО ItemTouchHelper: когда мы вызвали startDrag и вернули
     * false, ItemTouchHelper перехватывает ЭТОТ же MOVE (mSelected уже
     * установлен) и ведёт drag — RecyclerView не успевает включить прокрутку.
     * Порог slop оставляет тап (открытие редактора) и долгий тап (контекстное
     * меню) карточки нетронутыми.
     */
    private fun attachDragFromCardBody() {
        val slop = ViewConfiguration.get(requireContext()).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var downChild: View? = null

        binding.listsList.addOnItemTouchListener(object : RecyclerView.OnItemTouchListener {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.x
                        downY = e.y
                        downChild = rv.findChildViewUnder(e.x, e.y)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val child = downChild
                        if (dragCallback.drag == null && child != null &&
                            (abs(e.x - downX) > slop || abs(e.y - downY) > slop)
                        ) {
                            val holder = rv.findContainingViewHolder(child) as? ListViewHolder
                            if (holder != null) {
                                downChild = null
                                itemTouchHelper.startDrag(holder)
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> downChild = null
                }
                return false
            }

            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {}

            override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
        })
    }

    /**
     * Колбэк перетаскивания. [drag] — состояние активного жеста (null —
     * карточку не тянут): его видит и RV-слушатель с тела карточки, чтобы
     * не запустить drag повторно поверх уже идущего (за «ручку»).
     */
    private inner class DragReorderCallback : ItemTouchHelper.Callback() {

        var drag: DragState? = null

        override fun getMovementFlags(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
        ): Int {
            // Горизонталь обязательна: смещение карточки вправо при
            // перетаскивании кодирует глубину («ниже и правее родителя»).
            // Без флагов START/END ItemTouchHelper зануляет dX в updateDxDy
            // и карточка не едет вбок. Флаги — во всех режимах сортировки:
            // drag меняет иерархию везде, порядок — только в ручной
            // (решает ListsViewModel.applyDrag). Свайпов нет (второй аргумент 0).
            return makeMovementFlags(
                ItemTouchHelper.UP or ItemTouchHelper.DOWN or
                    ItemTouchHelper.START or ItemTouchHelper.END,
                0,
            )
        }

        // Старт drag — из кода (ручка или движение по карточке): долгий тап
        // занят контекстным меню.
        override fun isLongPressDragEnabled() = false

        override fun canDropOver(
            recyclerView: RecyclerView,
            current: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder,
        ): Boolean {
            val from = current.adapterPosition
            val to = target.adapterPosition
            val span = drag?.span ?: return super.canDropOver(recyclerView, current, target)
            if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
            // Внутрь собственного поддерева не кладём.
            if (to > from && to < from + span) return false
            return super.canDropOver(recyclerView, current, target)
        }

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder,
        ): Boolean {
            val st = drag ?: return false
            val from = viewHolder.adapterPosition
            val to = target.adapterPosition
            if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
            return listsAdapter.moveDraggedBlock(from, to, st.span) != null
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
            // Свайпов нет (swipeDirs = 0) — сюда не попасть, но переопределение
            // обязательно: onSwiped абстрактен в базовом Callback.
        }

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                val position = viewHolder.adapterPosition
                val node = listsAdapter.nodeAt(position) ?: return
                drag = DragState(
                    draggedId = node.list.id,
                    originalDepth = node.depth,
                    span = listsAdapter.subtreeSizeAt(position),
                    originalIds = listsAdapter.currentNodes().map { it.list.id },
                )
            } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
                drag?.let(::finalizeDrag)
                drag = null
            }
        }

        override fun onChildDraw(
            c: android.graphics.Canvas,
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            dX: Float,
            dY: Float,
            actionState: Int,
            isCurrentlyActive: Boolean,
        ) {
            // Последний сдвиг перед отпусканием задаёт «глубину», на которую
            // пользователь положил карточку.
            drag?.lastDx = dX
            super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
        }
    }

    /** Отпускание карточки: план (пути + порядок) считает ListTree.dragPlan. */
    private fun finalizeDrag(state: DragState) {
        val rows = listsAdapter.currentNodes()
        val stepPx = 16 * resources.displayMetrics.density
        val visualDepth = state.originalDepth + (state.lastDx / stepPx).roundToInt()

        // Никуда не уехали и глубина та же — ничего не пишем.
        if (rows.map { it.list.id } == state.originalIds && visualDepth == state.originalDepth) {
            return
        }
        listsVm.applyDrag(rows, state.draggedId, state.span, visualDepth)
    }

    /** Состояние активного перетаскивания карточки. */
    private class DragState(
        val draggedId: Int,
        val originalDepth: Int,
        /** Размер блока: строка + потомки, едут вместе. */
        val span: Int,
        /** Порядок строк до перетаскивания — детект no-op. */
        val originalIds: List<Int>,
    ) {
        /** Последний горизонтальный сдвиг карточки (px), «глубина» на отпускании. */
        var lastDx: Float = 0f
    }

    private fun showSortPopup() {
        val popup = PopupMenu(requireContext(), binding.listsToolbar)
        popup.menuInflater.inflate(R.menu.menu_lists_sort, popup.menu)

        when (listsVm.currentSortMode()) {
            ListSort.NAME_ASC -> popup.menu.findItem(R.id.sort_lists_name_asc).isChecked = true
            ListSort.NAME_DESC -> popup.menu.findItem(R.id.sort_lists_name_desc).isChecked = true
            ListSort.WEIGHT_ASC -> popup.menu.findItem(R.id.sort_lists_weight_asc).isChecked = true
            ListSort.WEIGHT_DESC -> popup.menu.findItem(R.id.sort_lists_weight_desc).isChecked = true
            ListSort.SAVED_AT_DESC -> popup.menu.findItem(R.id.sort_lists_date_desc).isChecked = true
            ListSort.SAVED_AT_ASC -> popup.menu.findItem(R.id.sort_lists_date_asc).isChecked = true
            ListSort.MANUAL -> popup.menu.findItem(R.id.sort_lists_manual).isChecked = true
        }

        popup.setOnMenuItemClickListener { item ->
            val mode = when (item.itemId) {
                R.id.sort_lists_name_desc -> ListSort.NAME_DESC
                R.id.sort_lists_weight_asc -> ListSort.WEIGHT_ASC
                R.id.sort_lists_weight_desc -> ListSort.WEIGHT_DESC
                R.id.sort_lists_date_asc -> ListSort.SAVED_AT_ASC
                R.id.sort_lists_date_desc -> ListSort.SAVED_AT_DESC
                R.id.sort_lists_manual -> ListSort.MANUAL
                else -> ListSort.NAME_ASC
            }
            listsVm.setSortMode(mode)
            true
        }

        popup.show()
    }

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

    /**
     * «Переместить список» из контекстного меню: выбор нового родителя
     * (дерево с отступами) или «Верхний уровень». Себя и своё поддерево
     * не показываем — недопустимые цели.
     */
    private fun showMoveDialog(item: InventoryList) {
        val rows = listsVm.treeRowsLd.value.orEmpty()
        if (rows.isEmpty()) return

        val p = rows.indexOfFirst { it.list.id == item.id }
        if (p < 0) return
        val span = ListTree.subtreeSize(rows, p)
        val targets = rows.subList(0, p) + rows.subList(p + span, rows.size)

        val names = mutableListOf(getString(R.string.move_list_to_root))
        targets.forEach { names.add("— ".repeat(it.depth) + it.list.name) }

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.move_list)
            .setItems(names.toTypedArray()) { _, which ->
                if (which == 0) {
                    listsVm.moveListTo(item.id, null)
                } else {
                    listsVm.moveListTo(item.id, targets[which - 1].list.id)
                }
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
     * без захода в редактор, копирование списка, перемещение в иерархии и
     * удаление (каскад — с поддеревом, без подтверждения). Иконки слева
     * от названий — правило интерфейса (MenuIcons + тинт темы).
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
        menuItem(MENU_COPY, R.string.copy, R.drawable.baseline_content_copy_24)
        menuItem(MENU_MOVE, R.string.move_list, R.drawable.baseline_move_24)
        menuItem(MENU_DELETE, R.string.delete, R.drawable.baseline_delete_24)

        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                MENU_CHECKLIST -> {
                    requireView().findNavController().navigate(
                        ListsFragmentDirections.actionNavigationListsToChecklistFragment(item.id)
                    )
                    true
                }
                // Глубокая копия со всем поддеревом; событие duplicateCreatedLd
                // открывает копию в редакторе (как Duplicate из тулбара).
                MENU_COPY -> {
                    listsVm.duplicateList(item)
                    true
                }
                MENU_MOVE -> {
                    showMoveDialog(item)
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
        /** Пункты контекстного меню карточки списка. */
        const val MENU_CHECKLIST = Menu.FIRST
        const val MENU_COPY = Menu.FIRST + 1
        const val MENU_MOVE = Menu.FIRST + 2
        const val MENU_DELETE = Menu.FIRST + 3
    }
}
