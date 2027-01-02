package io.github.tledkov.hikelists.ui.settings

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.DialogEditFoodGroupBinding
import io.github.tledkov.hikelists.databinding.FragmentFoodGroupsBinding
import io.github.tledkov.hikelists.databinding.ItemFoodGroupBinding
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.ui.common.ColorPickerDialogFragment
import io.github.tledkov.hikelists.ui.common.ListColorPalette
import io.github.tledkov.hikelists.ui.common.SwatchRow
import io.github.tledkov.hikelists.ui.food.FoodViewModel
import io.github.tledkov.hikelists.ui.food.FoodViewModelFactory

/**
 * Справочник типов продуктов — из настроек (рядом с категориями снаряжения).
 * Порядок ручной (drag, [DictionaryDragHelper]) и пишется сразу.
 */
class FoodGroupsFragment : Fragment() {

    private var _binding: FragmentFoodGroupsBinding? = null
    private val binding get() = _binding!!

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private lateinit var adapter: FoodGroupsAdapter

    /** Результат «ромашки» произвольного цвета (Fragment Result API). */
    private var onCustomColorPicked: ((Int) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentFoodGroupsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = FoodGroupsAdapter(
            onEdit = { showGroupDialog(it) },
            onDelete = { confirmDelete(it) },
        )
        binding.foodGroupsList.adapter = adapter
        binding.foodGroupsList.layoutManager = LinearLayoutManager(requireContext())

        DictionaryDragHelper.attach(
            binding.foodGroupsList,
            moveRow = adapter::moveRow,
            onDrop = { foodVm.reorderGroups(adapter.currentIds()) },
        )

        binding.foodGroupsToolbar.setNavigationOnClickListener {
            it.findNavController().popBackStack()
        }
        binding.foodGroupsToolbar.setOnMenuItemClickListener { menuItem ->
            if (menuItem.itemId == R.id.action_food_group_add) {
                showGroupDialog(null)
                true
            } else {
                false
            }
        }

        foodVm.groupsLd.observe(viewLifecycleOwner) { groups ->
            foodVm.groups = groups
            adapter.setItems(groups)
        }

        // «Ромашка» возвращает цвет через Fragment Result API (грабля 23).
        childFragmentManager.setFragmentResultListener(
            ColorPickerDialogFragment.RESULT_KEY, viewLifecycleOwner
        ) { _, bundle ->
            val color = bundle.getInt(ColorPickerDialogFragment.RESULT_COLOR)
            onCustomColorPicked?.invoke(color)
        }
    }

    private fun showGroupDialog(group: FoodGroup?) {
        val isNew = group == null
        val dialogBinding = DialogEditFoodGroupBinding.inflate(layoutInflater)
        var selectedColor = group?.color ?: ListColorPalette.random()

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (isNew) R.string.food_group_new else R.string.food_groups_manage)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        if (group != null) dialogBinding.editFoodGroupNameInput.setText(group.name)

        // Свотчи нельзя сослаться из своего же инициализатора — через var.
        var swatchRow: SwatchRow? = null
        swatchRow = SwatchRow.populate(
            dialogBinding.editFoodGroupSwatches,
            dialogBinding.editFoodGroupColorCustom,
            selectedColor,
            onSwatch = { color ->
                selectedColor = color
                swatchRow?.highlight(color)
            },
            onCustom = { ColorPickerDialogFragment.show(parentFragmentManager, selectedColor) },
        )
        onCustomColorPicked = { color ->
            selectedColor = color
            swatchRow?.highlight(color)
        }
        dialog.setOnDismissListener { onCustomColorPicked = null }

        dialog.setOnShowListener {
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            fun refreshSaveEnabled() {
                saveButton.isEnabled = !dialogBinding.editFoodGroupNameInput.text.isNullOrBlank()
            }
            dialogBinding.editFoodGroupNameInput.doAfterTextChanged { refreshSaveEnabled() }
            refreshSaveEnabled()
            saveButton.setOnClickListener {
                foodVm.upsertGroup(
                    FoodGroup(
                        id = group?.id ?: 0,
                        name = dialogBinding.editFoodGroupNameInput.text.toString().trim(),
                        color = selectedColor,
                        // Новый тип получает manualOrder = max+1 в репозитории.
                        manualOrder = group?.manualOrder ?: 0,
                    )
                )
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun confirmDelete(group: FoodGroup) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(group.name)
            .setMessage(R.string.food_delete_group_confirm)
            .setPositiveButton(R.string.delete) { _, _ -> foodVm.deleteGroup(group.id) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}

/**
 * Список типов: снимок + DiffUtil; тап по строке — редактирование, drag — порядок.
 * [DiffUtil.Callback.areContentsTheSame] не сравнивает manualOrder: после drag-записи
 * порядок перезаписан у всех строк — перебиндивать карточки из-за этого не нужно.
 */
class FoodGroupsAdapter(
    private val onEdit: (FoodGroup) -> Unit,
    private val onDelete: (FoodGroup) -> Unit,
) : RecyclerView.Adapter<FoodGroupsAdapter.ViewHolder>() {

    private var rows: List<FoodGroup> = emptyList()

    fun setItems(newRows: List<FoodGroup>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = rows.size
            override fun getNewListSize() = newRows.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos].id == newRows[newPos].id

            override fun areContentsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos].name == newRows[newPos].name &&
                    rows[oldPos].color == newRows[newPos].color
        })
        rows = newRows
        diff.dispatchUpdatesTo(this)
    }

    /** Визуальный перенос строки во время drag (запись в БД — на отпускании). */
    fun moveRow(from: Int, to: Int) {
        rows = rows.toMutableList().apply { add(to, removeAt(from)) }
        notifyItemMoved(from, to)
    }

    /** Порядок id после drag — для записи в репозиторий. */
    fun currentIds(): List<Int> = rows.map { it.id }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFoodGroupBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(rows[position])
    }

    override fun getItemCount(): Int = rows.size

    inner class ViewHolder(
        private val binding: ItemFoodGroupBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(group: FoodGroup) {
            // Кружок цвета (bg_swatch — oval): краска через tint, НЕ setBackgroundColor —
            // тот заменяет drawable целиком, и кружок становится квадратом.
            binding.foodGroupColor.backgroundTintList = ColorStateList.valueOf(group.color)
            binding.foodGroupName.text = group.name
            binding.root.setOnClickListener { onEdit(group) }
            binding.foodGroupDeleteBtn.setOnClickListener { onDelete(group) }
        }
    }
}
