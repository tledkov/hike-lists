package io.github.tledkov.hikelists.ui.settings

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.setFragmentResultListener
import androidx.navigation.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.DialogEditCategoryBinding
import io.github.tledkov.hikelists.databinding.FragmentEditCategoriesBinding
import io.github.tledkov.hikelists.domain.Category
import io.github.tledkov.hikelists.ui.common.ColorPickerDialogFragment
import io.github.tledkov.hikelists.ui.common.ListColorPalette
import io.github.tledkov.hikelists.ui.common.SwatchRow

class EditCategoriesFragment : Fragment(), CategoriesAdapter.OnCategoryClickListener {

    private val vm: EditCategoriesViewModel by activityViewModels {
        EditCategoriesViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).categoryRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: FragmentEditCategoriesBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: CategoriesAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentEditCategoriesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.editCategoriesToolbar.setNavigationOnClickListener {
            it.findNavController().popBackStack()
        }
        // «+» в тулбаре — как на других экранах (FAB убран).
        binding.editCategoriesToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_add_category -> {
                    showCategoryDialog(null)
                    true
                }
                else -> false
            }
        }

        adapter = CategoriesAdapter(this)
        binding.editCategoriesList.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@EditCategoriesFragment.adapter
        }
        // Порядок категорий — ручной (drag, как у списков и типов продуктов);
        // пишется сразу, без черновика.
        DictionaryDragHelper.attach(
            binding.editCategoriesList,
            moveRow = adapter::moveRow,
            onDrop = { vm.reorder(adapter.currentIds()) },
        )

        vm.categoriesLd.observe(viewLifecycleOwner) { categories ->
            adapter.setCategories(categories)
        }

        // «Палитра» произвольного цвета отдаёт результат через Fragment Result API;
        // применяет его открытый диалог категории.
        setFragmentResultListener(ColorPickerDialogFragment.RESULT_KEY) { _, bundle ->
            onCustomColorPicked?.invoke(bundle.getInt(ColorPickerDialogFragment.RESULT_COLOR))
        }
    }

    /** Приём цвета из «палитры» для открытого диалога категории (null — диалог закрыт). */
    private var onCustomColorPicked: ((Int) -> Unit)? = null

    override fun onCategoryEditClicked(category: Category) {
        showCategoryDialog(category)
    }

    override fun onCategoryDeleteClicked(category: Category) {
        // Q4, вариант (b): предметы остаются в инвентаре «без категории».
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_category_title)
            .setMessage(
                getString(R.string.delete_category_message, category.name)
            )
            .setPositiveButton(R.string.delete) { _, _ -> vm.delete(category.id) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showCategoryDialog(category: Category?) {
        val dialogBinding = DialogEditCategoryBinding.inflate(layoutInflater)
        var selectedColor = category?.color ?: ListColorPalette.random()

        lateinit var swatchRow: SwatchRow
        swatchRow = SwatchRow.populate(
            dialogBinding.editCategorySwatches,
            dialogBinding.editCategoryColorCustom,
            selectedColor,
            onSwatch = { color ->
                selectedColor = color
                swatchRow.highlight(color)
            },
            onCustom = { ColorPickerDialogFragment.show(parentFragmentManager, selectedColor) },
        )
        // Цвет из «палитры» приходит, когда диалог категории уже открыт.
        onCustomColorPicked = { color ->
            selectedColor = color
            swatchRow.highlight(color)
        }

        dialogBinding.editCategoryNameInput.setText(category?.name.orEmpty())
        dialogBinding.editCategoryBigThreeCheck.isChecked = category?.isBigThree ?: false
        dialogBinding.editCategoryVariableCheck.isChecked = category?.isVariable ?: false
        dialogBinding.editCategoryFoodCheck.isChecked = category?.isFood ?: false

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(
                if (category == null) R.string.category_new else R.string.category_edit
            )
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            fun refreshSaveEnabled() {
                saveButton.isEnabled =
                    !dialogBinding.editCategoryNameInput.text.isNullOrBlank()
            }
            refreshSaveEnabled()

            dialogBinding.editCategoryNameInput.doAfterTextChanged { refreshSaveEnabled() }

            saveButton.setOnClickListener {
                val name = dialogBinding.editCategoryNameInput.text?.toString()?.trim().orEmpty()
                if (name.isBlank()) return@setOnClickListener

                vm.upsert(
                    Category(
                        id = category?.id ?: 0,
                        name = name,
                        description = category?.description ?: "",
                        color = selectedColor,
                        isBigThree = dialogBinding.editCategoryBigThreeCheck.isChecked,
                        isVariable = dialogBinding.editCategoryVariableCheck.isChecked,
                        isFood = dialogBinding.editCategoryFoodCheck.isChecked,
                    )
                )
                dialog.dismiss()
            }
        }

        dialog.setOnDismissListener { onCustomColorPicked = null }
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
