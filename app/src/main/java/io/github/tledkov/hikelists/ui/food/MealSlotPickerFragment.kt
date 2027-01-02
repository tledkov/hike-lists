package io.github.tledkov.hikelists.ui.food

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentMealSlotPickerBinding
import io.github.tledkov.hikelists.databinding.ItemMealSlotClearBinding
import io.github.tledkov.hikelists.databinding.ItemMealSlotPickBinding
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.MealOption
import io.github.tledkov.hikelists.domain.food.MealType

/**
 * BottomSheet выбора варианта меню для слота: подсветка выбранного, подсказка
 * «было в предыдущем дне», «Убрать назначение», кнопка создания варианта.
 */
class MealSlotPickerFragment : BottomSheetDialogFragment() {

    private var _binding: FragmentMealSlotPickerBinding? = null
    private val binding get() = _binding!!

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private val planVm: FoodPlanEditorViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodPlanEditorViewModelFactory(app, app.foodPlanRepository, app.foodCatalogRepository)
    }

    /** Вызывается фрагментом-владельцем до show(). */
    var onCreateMealRequested: (() -> Unit)? = null

    private var flatSlotIndex = -1
    private var dayNumber = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        flatSlotIndex = requireArguments().getInt(ARG_SLOT_INDEX)
        dayNumber = requireArguments().getInt(ARG_DAY_NUMBER)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMealSlotPickerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val slot = planVm.draftLd.value?.slots?.getOrNull(flatSlotIndex)
        binding.slotPickTitle.text = getString(R.string.food_day_label, dayNumber) +
            " · " + (slot?.let { FoodText.mealTypeLabel(requireContext(), it.mealType) } ?: "")

        val adapter = MealPickAdapter(dayNumber) { optionId ->
            planVm.assignOption(flatSlotIndex, optionId)
            dismiss()
        }
        binding.slotPickRv.adapter = adapter
        binding.slotPickRv.layoutManager = LinearLayoutManager(requireContext())

        binding.slotPickCreate.setOnClickListener {
            onCreateMealRequested?.invoke()
            dismiss()
        }

        foodVm.optionsLd.observe(viewLifecycleOwner) {
            foodVm.options = it
            render(adapter)
        }
        foodVm.productsLd.observe(viewLifecycleOwner) {
            foodVm.products = it
            render(adapter)
        }
        planVm.draftLd.observe(viewLifecycleOwner) { render(adapter) }
    }

    private fun render(adapter: MealPickAdapter) {
        val draft = planVm.draftLd.value ?: return
        val slot = draft.slots.getOrNull(flatSlotIndex) ?: return
        val prevDayOptions = draft.slots
            .filter { it.dayNumber == dayNumber - 1 && it.mealOptionId != null }
            .map { it.mealOptionId }
            .toSet()

        // Только варианты типа приёма слота, дальше по имени.
        val sorted = foodVm.options
            .filter { it.mealType == slot.mealType }
            .sortedBy { it.name.lowercase() }
        val rows: List<MealPickAdapter.Row> = buildList {
            if (slot.mealOptionId != null) add(MealPickAdapter.ClearRow)
            sorted.forEach { option ->
                add(
                    MealPickAdapter.PickRow(
                        option = option,
                        weightGr = FoodMath.effectiveMealWeightGr(option, foodVm.productsById, draft.participantsCount),
                        preview = FoodMealsAdapter.previewOf(option, foodVm.productsById),
                        isSelected = option.id == slot.mealOptionId,
                        wasPrevDay = option.id in prevDayOptions && option.id != slot.mealOptionId,
                    )
                )
            }
        }
        adapter.setItems(rows)
    }

    companion object {
        private const val ARG_SLOT_INDEX = "slotIndex"
        private const val ARG_DAY_NUMBER = "dayNumber"

        fun newInstance(flatSlotIndex: Int, dayNumber: Int): MealSlotPickerFragment =
            MealSlotPickerFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_SLOT_INDEX, flatSlotIndex)
                    putInt(ARG_DAY_NUMBER, dayNumber)
                }
            }
    }
}

/** Список BottomSheet: строка «Убрать назначение» + варианты меню. */
class MealPickAdapter(
    private val dayNumber: Int,
    private val onPick: (optionId: Int?) -> Unit,
) : RecyclerView.Adapter<MealPickAdapter.ViewHolder>() {

    sealed interface Row

    object ClearRow : Row

    data class PickRow(
        val option: MealOption,
        val weightGr: Int,
        val preview: String,
        val isSelected: Boolean,
        val wasPrevDay: Boolean,
    ) : Row

    private var rows: List<Row> = emptyList()

    fun setItems(newRows: List<Row>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = rows.size
            override fun getNewListSize() = newRows.size
            // newRows для newPos: new может быть длиннее old (появился ClearRow) —
            // индексация старым списком даёт IndexOutOfBoundsException.
            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean {
                val old = rows[oldPos]
                val new = newRows[newPos]
                return if (old is PickRow && new is PickRow) old.option.id == new.option.id
                else old is ClearRow && new is ClearRow
            }

            override fun areContentsTheSame(oldPos: Int, newPos: Int) = rows[oldPos] == newRows[newPos]
        })
        rows = newRows
        diff.dispatchUpdatesTo(this)
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int =
        if (rows[position] is ClearRow) TYPE_CLEAR else TYPE_PICK

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        if (viewType == TYPE_CLEAR) {
            ViewHolder.Clear(ItemMealSlotClearBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        } else {
            ViewHolder.Pick(
                ItemMealSlotPickBinding.inflate(LayoutInflater.from(parent.context), parent, false),
                dayNumber, onPick,
            )
        }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is ClearRow -> (holder as ViewHolder.Clear).bind { onPick(null) }
            is PickRow -> (holder as ViewHolder.Pick).bind(row)
        }
    }

    private companion object {
        const val TYPE_CLEAR = 0
        const val TYPE_PICK = 1
    }

    sealed class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        class Clear(
            private val binding: ItemMealSlotClearBinding,
        ) : ViewHolder(binding.root) {

            fun bind(onClick: () -> Unit) {
                binding.root.setOnClickListener { onClick() }
            }
        }

        class Pick(
            private val binding: ItemMealSlotPickBinding,
            private val dayNumber: Int,
            private val onPick: (optionId: Int?) -> Unit,
        ) : ViewHolder(binding.root) {

            fun bind(row: PickRow) {
                val context = binding.root.context
                binding.slotPickBadge.setBackgroundColor(FoodText.mealTypeBadgeBg(context, row.option.mealType))
                binding.slotPickBadge.setTextColor(FoodText.mealTypeBadgeText(context, row.option.mealType))
                binding.slotPickBadge.text = FoodText.mealTypeLabel(context, row.option.mealType).uppercase()
                binding.slotPickName.text = row.option.name

                val parts = mutableListOf<String>()
                if (row.preview.isNotBlank()) parts.add(row.preview)
                if (row.wasPrevDay) {
                    parts.add(context.getString(R.string.food_slot_was_before, dayNumber - 1))
                }
                parts.add(FoodText.weight(context, row.weightGr))
                binding.slotPickSub.text = parts.joinToString(" · ")

                binding.slotPickSelected.visibility = if (row.isSelected) View.VISIBLE else View.GONE
                binding.root.setBackgroundResource(
                    if (row.isSelected) R.drawable.bg_row_selected else 0
                )
                binding.root.setOnClickListener { onPick(row.option.id) }
            }
        }
    }
}
