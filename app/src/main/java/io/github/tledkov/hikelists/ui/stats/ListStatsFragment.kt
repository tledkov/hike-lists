package io.github.tledkov.hikelists.ui.stats

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentListStatsBinding
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.ui.lists.ListsViewModel
import io.github.tledkov.hikelists.ui.lists.ListsViewModelFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Подробная статистика багажа (Q4/Q5 → a): диаграмма веса по категориям всего
 * дерева, большая тройка, базовое и расходуемое снаряжение, таблица по
 * категориям и мини-таблица «по подспискам» с их целевыми весами. Строится
 * по дереву черновика редактора (что видишь в редакторе — то и в отчёте),
 * без Save.
 */
class ListStatsFragment : Fragment() {

    private val args: ListStatsFragmentArgs by navArgs()

    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: FragmentListStatsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentListStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.listStatsToolbar.setNavigationOnClickListener { it.findNavController().popBackStack() }
        binding.listStatsToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_share_image -> {
                    shareImage()
                    true
                }
                else -> false
            }
        }

        // Если черновик уже загружен (пришли из редактора) — он и остаётся:
        // отчёт показывает несохранённые правки. После смерти процесса
        // загрузится сохранённое состояние.
        listsVm.loadDraft(args.listId)
        listsVm.editorTreeLd.observe(viewLifecycleOwner) { tree ->
            if (tree != null) render(tree)
        }
    }

    private fun render(tree: List<ListNode>) {
        ListStatsReport.bind(binding.listStatsReport, tree)
    }

    /** Отчёт картинкой (PNG): рендер в светлой теме → cacheDir/share → FileProvider. */
    private fun shareImage() {
        val tree = listsVm.editorTreeLd.value ?: return
        val context = requireContext()
        val bitmap = ListStatsReport.renderBitmap(context, tree)

        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "list-stats.png")
        FileOutputStream(file).use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.stats_share_via)))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
