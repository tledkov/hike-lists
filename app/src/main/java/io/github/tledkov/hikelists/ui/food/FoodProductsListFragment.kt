package io.github.tledkov.hikelists.ui.food

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.appcompat.content.res.AppCompatResources
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentFoodProductsBinding
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.ui.common.MenuIcons

/** Таб «Продукты»: чипы-фильтры по типам + строки продуктов (тап — редактор). */
class FoodProductsListFragment : Fragment() {

    private var _binding: FragmentFoodProductsBinding? = null
    private val binding get() = _binding!!

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private lateinit var adapter: FoodProductsAdapter

    /** Выбранный фильтр-тип: null = «Все», id группы или NO_GROUP = «без типа». */
    private var filterGroupId: Int? = null

    private var syncingChips = false

    private companion object {
        const val ALL = -2
        const val NO_GROUP = -1
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentFoodProductsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = FoodProductsAdapter(
            onClick = { product ->
                binding.root.findNavController().navigate(
                    FoodHubFragmentDirections.actionNavigationFoodToEditFoodProductFragment(product.id)
                )
            },
            onLongClick = { anchor, product -> showProductMenu(anchor, product) },
        )
        binding.foodProductsRv.adapter = adapter

        foodVm.groupsLd.observe(viewLifecycleOwner) {
            foodVm.groups = it
            rebuildChips()
            render()
        }
        foodVm.productsLd.observe(viewLifecycleOwner) {
            foodVm.products = it
            render()
        }
    }

    /** Чипы пересобираются при изменении справочника типов; «без типа» — последним. */
    private fun rebuildChips() {
        syncingChips = true
        binding.foodProductsChips.removeAllViews()

        fun addChip(tag: Int, title: String) {
            val chip = Chip(requireContext()).apply {
                text = title
                isCheckable = true
                isChecked = tag == (filterGroupId ?: ALL)
                setOnCheckedChangeListener { _, checked ->
                    if (checked && !syncingChips) {
                        filterGroupId = if (tag == ALL) null else tag
                        render()
                        syncChips()
                    }
                }
            }
            chip.tag = tag
            binding.foodProductsChips.addView(chip)
        }

        addChip(ALL, getString(R.string.food_filter_all))
        foodVm.groups.forEach { group -> addChip(group.id, group.name) }
        addChip(NO_GROUP, getString(R.string.food_product_group_none))
        syncingChips = false
    }

    private fun syncChips() {
        syncingChips = true
        val current = filterGroupId ?: ALL
        for (i in 0 until binding.foodProductsChips.childCount) {
            val chip = binding.foodProductsChips.getChildAt(i) as Chip
            chip.isChecked = (chip.tag as Int) == current
        }
        syncingChips = false
    }

    private fun render() {
        val products = foodVm.productsLd.value ?: return
        val rows = products
            .filter { filterGroupId == null || it.foodGroupId == filterGroupId }
            .map { product ->
                val group = product.foodGroupId?.let { id -> foodVm.groupsById[id] }
                FoodProductsAdapter.ProductRow(
                    product = product,
                    group = group,
                    measureInfo = measureInfo(product),
                    groupName = group?.name ?: "",
                )
            }
        adapter.setItems(rows)
        binding.foodProductsEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun measureInfo(product: FoodProduct): String =
        if (product.measureType == FoodProduct.MeasureType.PIECE) {
            getString(R.string.food_product_info_piece, product.pieceUnitLabel, product.unitWeightGr)
        } else {
            getString(R.string.food_product_info_weight)
        }

    private fun showProductMenu(anchor: View, product: FoodProduct) {
        val popup = PopupMenu(requireContext(), anchor)
        MenuIcons.show(popup.menu)
        val iconTint = MaterialColors.getColor(anchor, android.R.attr.colorControlNormal)
        popup.menu.add(Menu.NONE, Menu.FIRST, Menu.NONE, R.string.delete).icon =
            AppCompatResources.getDrawable(requireContext(), R.drawable.baseline_delete_24)
                ?.apply { setTint(iconTint) }

        popup.setOnMenuItemClickListener { item ->
            if (item.itemId == Menu.FIRST) {
                foodVm.productUsage(product.id) { usage ->
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(product.name)
                        .setMessage(getString(R.string.food_delete_product_confirm, usage.ingredientCount, usage.plansWithExtra))
                        .setPositiveButton(R.string.delete) { _, _ -> foodVm.deleteProduct(product.id) }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                }
                true
            } else {
                false
            }
        }
        popup.show()
    }
}
