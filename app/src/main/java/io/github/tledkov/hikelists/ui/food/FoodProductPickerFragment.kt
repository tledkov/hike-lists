package io.github.tledkov.hikelists.ui.food

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentFoodProductPickerBinding
import io.github.tledkov.hikelists.databinding.ItemFoodProductRowBinding
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodProduct

/**
 * Пикер продуктов: мульти-выбор с подсветкой уже добавленных; применяется
 * кнопкой Save (back — отмена) — паттерн ItemPickerFragment.
 */
class FoodProductPickerFragment : Fragment() {

    private var _binding: FragmentFoodProductPickerBinding? = null
    private val binding get() = _binding!!

    private val args: FoodProductPickerFragmentArgs by navArgs()

    private val mealVm: MealEditorViewModel by activityViewModels {
        val app = requireActivity().application as App
        MealEditorViewModelFactory(app, app.mealRepository, app.foodCatalogRepository)
    }

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private val pickerVm: FoodProductPickerViewModel by activityViewModels()

    private val planVm: FoodPlanEditorViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodPlanEditorViewModelFactory(app, app.foodPlanRepository, app.foodCatalogRepository)
    }

    private lateinit var adapter: FoodPickProductsAdapter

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
        _binding = FragmentFoodProductPickerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = FoodPickProductsAdapter(
            onClick = { product -> pickerVm.toggle(product.id) },
        )
        binding.pickerRv.adapter = adapter
        binding.pickerRv.layoutManager = LinearLayoutManager(requireContext())

        // Уже добавленные в черновик подсвечены.
        val currentIds = mealVm.draftLd.value?.ingredients?.map { it.foodProductId }?.toSet().orEmpty()
        pickerVm.setSelected(currentIds)

        binding.pickerToolbar.setNavigationOnClickListener {
            pickerVm.clear()
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        binding.pickerToolbar.setOnMenuItemClickListener { menuItem ->
            if (menuItem.itemId == R.id.action_picker_create_product) {
                binding.root.findNavController().navigate(
                    FoodProductPickerFragmentDirections
                        .actionFoodProductPickerFragmentToEditFoodProductFragment()
                )
                true
            } else {
                false
            }
        }

        binding.pickerSaveBtn.setOnClickListener {
            val ids = pickerVm.selectedIdsLd.value.orEmpty()
            // Добавляем только НОВЫЕ (уже добавленные — no-op), порядок — по справочнику.
            val products = foodVm.products.filter { it.id in ids }
            if (args.target == "extras") {
                planVm.addExtras(products)
            } else {
                mealVm.applyProductSelection(products)
            }
            pickerVm.clear()
            binding.root.findNavController().popBackStack()
        }

        pickerVm.selectedIdsLd.observe(viewLifecycleOwner) { selected ->
            adapter.setSelectedIds(selected)
            binding.pickerSaveBtn.isEnabled = selected.isNotEmpty()
        }
        foodVm.productsLd.observe(viewLifecycleOwner) {
            foodVm.products = it
            rebuildChips()
            render()
        }
        foodVm.groupsLd.observe(viewLifecycleOwner) {
            foodVm.groups = it
            rebuildChips()
            render()
        }
    }

    private fun rebuildChips() {
        syncingChips = true
        binding.pickerChips.removeAllViews()

        fun addChip(tag: Int, title: String) {
            val chip = com.google.android.material.chip.Chip(requireContext()).apply {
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
            binding.pickerChips.addView(chip)
        }

        addChip(ALL, getString(R.string.food_filter_all))
        foodVm.groups.forEach { group -> addChip(group.id, group.name) }
        addChip(NO_GROUP, getString(R.string.food_product_group_none))
        syncingChips = false
    }

    private fun syncChips() {
        syncingChips = true
        val current = filterGroupId ?: ALL
        for (i in 0 until binding.pickerChips.childCount) {
            val chip = binding.pickerChips.getChildAt(i) as com.google.android.material.chip.Chip
            chip.isChecked = (chip.tag as Int) == current
        }
        syncingChips = false
    }

    private fun render() {
        val rows = foodVm.products
            .filter { filterGroupId == null || it.foodGroupId == filterGroupId }
            .map { product ->
                FoodPickProductsAdapter.PickRow(
                    product = product,
                    group = product.foodGroupId?.let { foodVm.groupsById[it] },
                    measureInfo = measureInfo(product),
                )
            }
        adapter.setItems(rows)
        adapter.setSelectedIds(pickerVm.selectedIdsLd.value.orEmpty())
        binding.pickerEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun measureInfo(product: FoodProduct): String =
        if (product.measureType == FoodProduct.MeasureType.PIECE) {
            getString(R.string.food_product_info_piece, product.pieceUnitLabel, product.unitWeightGr)
        } else {
            getString(R.string.food_product_info_weight)
        }
}

/** Строки пикера: как у продуктов, но с подсветкой выбранных. */
class FoodPickProductsAdapter(
    private val onClick: (FoodProduct) -> Unit,
) : RecyclerView.Adapter<FoodPickProductsAdapter.ViewHolder>() {

    data class PickRow(
        val product: FoodProduct,
        val group: FoodGroup?,
        val measureInfo: String,
    )

    private var rows: List<PickRow> = emptyList()
    private var selectedIds: Set<Int> = emptySet()

    fun setItems(newRows: List<PickRow>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = rows.size
            override fun getNewListSize() = newRows.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos].product.id == newRows[newPos].product.id

            override fun areContentsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos] == newRows[newPos] &&
                    selectedIds.contains(rows[oldPos].product.id) == selectedIds.contains(newRows[newPos].product.id)
        })
        rows = newRows
        diff.dispatchUpdatesTo(this)
    }

    fun setSelectedIds(ids: Set<Int>) {
        selectedIds = ids
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFoodProductRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(rows[position])
    }

    override fun getItemCount(): Int = rows.size

    inner class ViewHolder(
        private val binding: ItemFoodProductRowBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(row: PickRow) {
            val context = binding.root.context
            binding.foodProductRowStripe.setBackgroundColor(
                row.group?.color ?: ContextCompat.getColor(context, R.color.stripe_uncategorized)
            )
            binding.foodProductRowName.text = row.product.name
            binding.foodProductRowMeasure.text = row.measureInfo
            binding.foodProductRowGroup.text = row.group?.name ?: ""
            binding.root.setBackgroundResource(
                if (row.product.id in selectedIds) R.drawable.bg_row_selected else 0
            )
            binding.root.setOnClickListener { onClick(row.product) }
        }
    }
}
