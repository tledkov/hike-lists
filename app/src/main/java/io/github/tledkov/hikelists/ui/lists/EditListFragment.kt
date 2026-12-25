package io.github.tledkov.hikelists.ui.lists

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ListMainEditBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.ui.common.SwatchRow
import io.github.tledkov.hikelists.ui.common.WeightFormatter

class EditListFragment : Fragment(), ListItemsAdapter.OnItemClickListener {

    private val args: EditListFragmentArgs by navArgs()

    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
        )
    }

    private var _binding: ListMainEditBinding? = null
    private val binding get() = _binding!!

    private lateinit var itemsAdapter: ListItemsAdapter

    /** Свотчи цвета: view -> цвет ARGB */
    private val colorSwatches = mutableListOf<Pair<View, Int>>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ListMainEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupNameField()
        setupRecyclerView()
        setupColorRow()
        setupStatsRow()
        setupCountEditingDismiss()

        binding.listMainEditToolbar.menu.findItem(R.id.action_delete).isVisible = args.listId != -1

        // Черновик живёт в ViewModel: пересоздание фрагмента (поворот, процесс)
        // не теряет введённые данные.
        listsVm.loadDraft(args.listId)

        listsVm.draftLd.observe(viewLifecycleOwner) { draft ->
            draft ?: return@observe
            if (binding.listMainEditNameInput.text.toString() != draft.name) {
                binding.listMainEditNameInput.setText(draft.name)
            }
            itemsAdapter.setItems(draft.items)
            updateColorSelection(draft.color)
            updateStats(draft)
            binding.listMainEditToolbar.menu.findItem(R.id.action_save)
                .isEnabled = draft.name.isNotBlank()
        }

        // Новый список: сразу открываем клавиатуру на имени в тулбаре.
        if (args.listId == -1) {
            focusNameInput()
        }
    }

    private fun setupColorRow() {
        colorSwatches.clear()
        colorSwatches.addAll(
            SwatchRow.populate(
                binding.listMainEditColorRow,
                listsVm.draftLd.value?.color,
            ) { color -> listsVm.setDraftColor(color) }
        )
    }

    private fun updateColorSelection(color: Int) {
        SwatchRow.highlight(colorSwatches, color)
    }

    /** Панель цвета показывается/скрывается кнопкой «палитра» в меню. */
    private fun toggleColorRow() {
        binding.listMainEditColorRow.visibility =
            if (binding.listMainEditColorRow.isVisible) View.GONE else View.VISIBLE
    }

    private fun hideColorRow() {
        binding.listMainEditColorRow.visibility = View.GONE
    }

    /**
     * Строка краткой статистики над списком: общий вес и «отмечено/всего».
     * Счётчик появляется с первой отметкой. Пока отмечены не все — яркая плашка,
     * по тапу прокручивает список к первой неотмеченной позиции; когда отмечены
     * все — спокойный зелёный текст без действия.
     */
    private fun updateStats(draft: InventoryList) {
        val context = requireContext()
        val total = draft.items.size
        val checked = draft.checkedCount()
        val inProgress = checked in 1 until total

        binding.listMainEditStatsRow.isVisible = total > 0
        binding.listMainEditStatsTotalWeight.text = context.getString(
            R.string.list_stats_total_weight,
            WeightFormatter.formatListWeight(context, draft.weight())
        )

        binding.listMainEditStatsChecked.apply {
            isVisible = checked > 0
            text = context.getString(R.string.list_stats_checked_progress, checked, total)
            contentDescription = context.getString(
                R.string.list_stats_checked_progress_a11y, checked, total
            )

            val tint = ContextCompat.getColorStateList(
                context,
                if (inProgress) android.R.color.white else R.color.stats_done_text
            )
            // 0 = убрать фон: когда всё отмечено, остаётся только цветной текст.
            setBackgroundResource(if (inProgress) R.drawable.bg_stats_pill else 0)
            setTextColor(tint)
            TextViewCompat.setCompoundDrawableTintList(this, tint)
            isClickable = inProgress
        }
    }

    /** Тап по счётчику «отмечено/всего»: прокрутить список к первой неотмеченной позиции. */
    private fun setupStatsRow() {
        binding.listMainEditStatsChecked.setOnClickListener {
            // Незакрытый редактор количества применяем — черновик станет актуальным.
            itemsAdapter.collapseCountEditing()
            val position = listsVm.draftLd.value?.firstUncheckedIndex()
                ?: return@setOnClickListener
            if (position == -1) return@setOnClickListener

            val layoutManager = binding.listMainEditItemsRecyclerView.layoutManager as? LinearLayoutManager
                ?: return@setOnClickListener
            // Первая неотмеченная позиция оказывается вверху списка: всё выше уже собрано.
            layoutManager.scrollToPositionWithOffset(position, 0)
        }
    }

    private fun focusNameInput() {
        binding.listMainEditNameInput.requestFocus()
        binding.listMainEditNameInput.post {
            val imm =
                requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(binding.listMainEditNameInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    /**
     * Делится списком текстом в Markdown (чек-лист `- [x]`, итог жирным) —
     * читается как plain text и красиво рендерится в Telegram/мессенджерах.
     */
    private fun shareDraft() {
        val draft = listsVm.draftLd.value ?: return
        val context = requireContext()

        val text = buildString {
            append("# ").append(draft.name.ifBlank { context.getString(R.string.edit_list_title) })
            append("\n\n")
            append("**")
            append(context.getString(R.string.share_total, WeightFormatter.formatListWeight(context, draft.weight())))
            append(" — ")
            append(
                context.resources.getQuantityString(
                    R.plurals.items_count_plural, draft.items.size, draft.items.size
                )
            )
            append("**")
            append("\n\n")
            draft.items.forEach { item ->
                append("- ").append(if (item.checked) "[x]" else "[ ]").append(" ")
                append(item.item.name)
                if (item.count > 1) append(" ×").append(item.count)
                append(" — ")
                append(WeightFormatter.formatItemWeight(context, item.item.weight.weightGr))
                append("\n")
            }
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, draft.name)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share_via)))
    }

    private fun setupToolbar() {
        binding.listMainEditToolbar.setNavigationOnClickListener { view ->
            // Уходя с экрана, применяем возможно незакрытый редактор количества
            // (изменение остаётся в черновике и попадёт в Save).
            itemsAdapter.collapseCountEditing()
            listsVm.resetDraft()
            view.findNavController().popBackStack()
        }

        binding.listMainEditToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_save -> {
                    // Сохраняем и остаёмся на экране (без навигации назад).
                    itemsAdapter.collapseCountEditing()
                    listsVm.saveDraft(binding.listMainEditNameInput.text.toString().trim())
                    Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.action_add_item -> {
                    itemsAdapter.collapseCountEditing()
                    requireView().findNavController()
                        .navigate(R.id.action_editListFragment_to_itemPickerFragment)
                    true
                }
                R.id.action_reset_checked -> {
                    itemsAdapter.collapseCountEditing()
                    listsVm.toggleAllDraftItemsChecked()
                    true
                }
                R.id.action_change_color -> {
                    toggleColorRow()
                    true
                }
                R.id.action_share -> {
                    itemsAdapter.collapseCountEditing()
                    shareDraft()
                    true
                }
                R.id.action_delete -> {
                    listsVm.deleteDraft()
                    listsVm.resetDraft()
                    requireView().findNavController().popBackStack()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupNameField() {
        binding.listMainEditNameInput.doAfterTextChanged { text ->
            binding.listMainEditToolbar.menu.findItem(R.id.action_save).isEnabled = !text.isNullOrBlank()
            listsVm.setDraftName(text?.toString().orEmpty())
        }
    }

    private fun setupRecyclerView() {
        itemsAdapter = ListItemsAdapter(this)
        binding.listMainEditItemsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = itemsAdapter
        }
    }

    private fun setupCountEditingDismiss() {
        // Системный back: если открыт редактор количества — закрыть его с применением,
        // иначе обычный выход с экрана.
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (itemsAdapter.isCountEditing()) {
                        itemsAdapter.collapseCountEditing()
                    } else {
                        listsVm.resetDraft()
                        requireView().findNavController().popBackStack()
                    }
                }
            }
        )

        // Клик по пустому месту экрана (вне строки) — закрыть редактор количества.
        binding.root.setOnClickListener {
            itemsAdapter.collapseCountEditing()
        }
    }

    override fun onItemChecked(position: Int, isChecked: Boolean) {
        listsVm.setDraftItemChecked(position, isChecked)
    }

    override fun onItemRemoveClicked(position: Int) {
        listsVm.removeDraftItemAt(position)
    }

    override fun onItemCountChanged(position: Int, count: Int) {
        listsVm.setDraftItemCount(position, count)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
