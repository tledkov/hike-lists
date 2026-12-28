package io.github.tledkov.hikelists.ui.checklist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentChecklistBinding
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.ui.lists.ListsViewModel
import io.github.tledkov.hikelists.ui.lists.ListsViewModelFactory

/**
 * Чеклист багажа: свои предметы корня + предметы всех подсписков секциями
 * (Q4 → a). Отметки «собрано» пишутся в базу сразу. Открывается из меню
 * редактора списка, который перед этим сохраняет черновик (Q1 → вариант a).
 * Возврат — стрелка в тулбаре или системный back, без Save.
 */
class ChecklistFragment : Fragment() {

    private val args: ChecklistFragmentArgs by navArgs()

    private val checklistVm: ChecklistViewModel by viewModels {
        ChecklistViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
            args.listId,
        )
    }

    /** Черновик редактора: при выходе из чеклиста перечитывается из БД. */
    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: FragmentChecklistBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: ChecklistAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentChecklistBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.checklistToolbar.setNavigationOnClickListener { it.findNavController().popBackStack() }
        binding.checklistToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_toggle_checked -> {
                    checklistVm.toggleAllChecked()
                    true
                }
                else -> false
            }
        }

        adapter = ChecklistAdapter { listId, usedItem ->
            checklistVm.setItemChecked(listId, usedItem.item.id, !usedItem.checked)
        }
        binding.checklistList.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@ChecklistFragment.adapter
        }

        checklistVm.treeLd.observe(viewLifecycleOwner) { tree -> render(tree) }
    }

    private fun render(tree: List<ListNode>?) {
        val root = tree?.firstOrNull()
        binding.checklistToolbar.title = root?.list?.name.orEmpty()
        updateProgress(tree)
        // Совсем пустой багаж: нет ни своих предметов, ни подсписков.
        binding.checklistEmptyText.isVisible =
            tree == null || (tree.size == 1 && root?.list?.items.isNullOrEmpty())

        // Грабля: когда с самого верха списка уезжает первая строка (её отметили),
        // LinearLayoutManager после перестановки утягивает список вниз почти на
        // строку — первый неотмеченный предмет прячется под шапкой. Если список
        // был прокручен к началу — якорим начало явно. Синхронно, без post():
        // пост-скролл поверх move-анимации выглядел как «моргание» всего
        // списка, а явный якорь применяется тем же layout-проходом, что и diff.
        val recyclerView = binding.checklistList
        val stayAtTop = !recyclerView.canScrollVertically(-1)
        adapter.setTree(tree.orEmpty())
        if (stayAtTop) {
            (recyclerView.layoutManager as? LinearLayoutManager)
                ?.scrollToPositionWithOffset(0, 0)
        }
    }

    /**
     * Счётчик «отмечено/всего» в шапке — по всему багажу (Q4 → a): пока собрано
     * не всё — яркая плашка, когда всё — спокойный зелёный текст. Действия по
     * тапу нет: неотмеченные всегда сверху.
     */
    private fun updateProgress(tree: List<ListNode>?) {
        val context = requireContext()
        val total = tree?.sumOf { it.list.items.size } ?: 0
        val checked = tree?.sumOf { it.list.checkedCount() } ?: 0
        val inProgress = checked < total

        binding.checklistProgress.apply {
            isVisible = total > 0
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
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Отметки менялись прямо в базе: черновик редактора за спиной устарел,
        // и его Save перезаписал бы их. Перечитываем из БД.
        listsVm.reloadDraft(args.listId)
        _binding = null
    }
}
