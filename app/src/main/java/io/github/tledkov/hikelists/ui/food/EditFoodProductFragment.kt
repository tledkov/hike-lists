package io.github.tledkov.hikelists.ui.food

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.MutableLiveData
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentEditFoodProductBinding
import io.github.tledkov.hikelists.domain.food.FoodProduct

/**
 * Редактор продукта справочника «Раскладки»: форма (имя, тип, Навес/Штуки,
 * вес единицы + подпись, «Не нормируется на человека», заметки). Save — назад.
 */
class EditFoodProductFragment : Fragment() {

    private var _binding: FragmentEditFoodProductBinding? = null
    private val binding get() = _binding!!

    private val args: EditFoodProductFragmentArgs by navArgs()

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    /** Продукт под редактированием (null — новый). */
    private var original: FoodProduct? = null

    /** Выбранная группа (null — «без типа»); флаг для dropdown. */
    private var selectedGroupId: Int? = null

    private val rerender = MutableLiveData<Unit>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEditFoodProductBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        original = if (args.productId == -1) null else foodVm.productsById[args.productId]
        if (args.productId != -1 && original == null) {
            // Продукт могли удалить — выходим.
            binding.root.findNavController().popBackStack()
            return
        }

        if (args.productId == -1) {
            binding.editProductToolbar.title = getString(R.string.food_product_editor_new)
        } else {
            binding.editProductToolbar.title = getString(R.string.food_product_editor_edit)
            binding.editProductToolbar.menu.findItem(R.id.action_product_delete).isVisible = true
        }

        binding.editProductToolbar.setNavigationOnClickListener {
            binding.root.findNavController().popBackStack()
        }
        binding.editProductToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_product_save -> {
                    save()
                    true
                }
                R.id.action_product_delete -> {
                    confirmDelete()
                    true
                }
                else -> false
            }
        }

        fillForm()
        setupGroupDropdown()

        binding.editProductMeasureWeight.setOnCheckedChangeListener { _, checked ->
            if (checked) updateMeasureVisibility()
        }
        binding.editProductMeasurePiece.setOnCheckedChangeListener { _, checked ->
            if (checked) updateMeasureVisibility()
        }

        rerender.observe(viewLifecycleOwner) { refreshGroupSelection() }
        foodVm.groupsLd.observe(viewLifecycleOwner) {
            foodVm.groups = it
            rerender.value = Unit
        }
        refreshActionsEnabled()
        binding.editProductNameInput.doAfterTextChanged { refreshActionsEnabled() }
    }

    private fun fillForm() {
        val product = original ?: return
        binding.editProductNameInput.setText(product.name)
        selectedGroupId = product.foodGroupId
        if (product.measureType == FoodProduct.MeasureType.PIECE) {
            binding.editProductMeasurePiece.isChecked = true
            binding.editProductUnitWeightInput.setText(product.unitWeightGr.toString())
            binding.editProductUnitLabelInput.setText(product.pieceUnitLabel)
        } else {
            binding.editProductMeasureWeight.isChecked = true
        }
        binding.editProductNotNormalizedCheck.isChecked = product.notNormalizedPerPerson
        binding.editProductDescInput.setText(product.description)
        updateMeasureVisibility()
    }

    private fun setupGroupDropdown() {
        refreshGroupSelection()
        binding.editProductGroupInput.setOnItemClickListener { _, _, position, _ ->
            // 0 — «без типа», далее — типы по порядку.
            selectedGroupId = if (position == 0) null else foodVm.groups[position - 1].id
        }
    }

    private fun refreshGroupSelection() {
        val labels = listOf(getString(R.string.food_product_group_none)) +
            foodVm.groups.map { it.name }
        val current = selectedGroupId?.let { id -> foodVm.groupsById[id]?.name }
            ?: getString(R.string.food_product_group_none)
        binding.editProductGroupInput.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        if (binding.editProductGroupInput.text.toString() != current) {
            binding.editProductGroupInput.setText(current, false)
        }
    }

    private fun updateMeasureVisibility() {
        val piece = binding.editProductMeasurePiece.isChecked
        binding.editProductUnitWeightLayout.visibility = if (piece) View.VISIBLE else View.GONE
        binding.editProductUnitLabelLayout.visibility = if (piece) View.VISIBLE else View.GONE
    }

    private fun refreshActionsEnabled() {
        binding.editProductToolbar.menu.findItem(R.id.action_product_save).isEnabled =
            !binding.editProductNameInput.text.isNullOrBlank()
    }

    private fun save() {
        val name = binding.editProductNameInput.text.toString().trim()
        if (name.isBlank()) return
        val piece = binding.editProductMeasurePiece.isChecked
        val product = FoodProduct(
            id = original?.id ?: 0,
            foodGroupId = selectedGroupId,
            name = name,
            measureType = if (piece) FoodProduct.MeasureType.PIECE else FoodProduct.MeasureType.WEIGHT,
            unitWeightGr = binding.editProductUnitWeightInput.text.toString().trim().toIntOrNull() ?: 0,
            pieceUnitLabel = binding.editProductUnitLabelInput.text.toString().trim(),
            notNormalizedPerPerson = binding.editProductNotNormalizedCheck.isChecked,
            description = binding.editProductDescInput.text.toString().trim(),
        )
        foodVm.upsertProduct(product)
        Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
        binding.root.findNavController().popBackStack()
    }

    private fun confirmDelete() {
        val product = original ?: return
        foodVm.productUsage(product.id) { usage ->
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(product.name)
                .setMessage(
                    getString(R.string.food_delete_product_confirm, usage.ingredientCount, usage.plansWithExtra)
                )
                .setPositiveButton(R.string.delete) { _, _ ->
                    foodVm.deleteProduct(product.id)
                    binding.root.findNavController().popBackStack()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }
}
