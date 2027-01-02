package io.github.tledkov.hikelists.ui.food

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.databinding.ItemFoodPlanAddDayBinding
import io.github.tledkov.hikelists.databinding.ItemFoodPlanAddMealBinding
import io.github.tledkov.hikelists.databinding.ItemFoodPlanDayHeaderBinding
import io.github.tledkov.hikelists.databinding.ItemFoodPlanExtraBinding
import io.github.tledkov.hikelists.databinding.ItemFoodPlanSlotBinding
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealType
import io.github.tledkov.hikelists.domain.food.PlanExtra
import java.util.Locale

/**
 * Строки планировщика: заголовок «Общего на поход», его продукты, заголовки
 * дней, слоты, «добавить приём», «добавить день». Кластер ± у extras —
 * локальное состояние editingExtraIndex (как у ингредиентов редактора меню).
 */
class FoodPlanRowsAdapter(
    private val onSlotClick: (flatSlotIndex: Int) -> Unit,
    private val onSlotLongClick: (flatSlotIndex: Int, anchor: View) -> Unit,
    private val onAddMeal: (dayNumber: Int) -> Unit,
    private val onAddDay: () -> Unit,
    private val onExtraClick: (extraIndex: Int) -> Unit,
    private val onExtraLongClick: (extraIndex: Int, anchor: View) -> Unit,
    private val onExtraQuantityChange: (extraIndex: Int, delta: Int) -> Unit,
) : RecyclerView.Adapter<FoodPlanRowsAdapter.ViewHolder>() {

    sealed interface Row

    data class ExtrasHeaderRow(val weightText: String) : Row

    data class ExtraRow(
        val index: Int,
        val extra: PlanExtra,
        val product: FoodProduct?,
        val group: FoodGroup?,
        val qtyText: String,
    ) : Row

    data class DayHeaderRow(val dayNumber: Int, val dateText: String, val weightText: String) : Row

    data class SlotRow(
        val flatIndex: Int,
        val mealType: MealType,
        val optionName: String?,
        val weightText: String,
    ) : Row

    data class AddMealRow(val dayNumber: Int) : Row

    object AddDayRow : Row

    private var rows: List<Row> = emptyList()
    private var editingExtraIndex: Int? = null

    fun setRows(newRows: List<Row>) {
        rows = newRows
        notifyDataSetChanged()
    }

    fun rowAt(position: Int): Row = rows[position]

    fun isExtraEditing(): Boolean = editingExtraIndex != null

    fun isExtraEditingIndex(index: Int): Boolean = editingExtraIndex == index

    fun collapseExtraEditing() {
        val old = editingExtraIndex ?: return
        editingExtraIndex = null
        notifyExtra(old)
    }

    fun toggleExtraEditing(index: Int) {
        val old = editingExtraIndex
        editingExtraIndex = if (editingExtraIndex == index) null else index
        old?.let { notifyExtra(it) }
        if (editingExtraIndex != null) notifyExtra(index)
    }

    private fun notifyExtra(index: Int) {
        val position = rows.indexOfFirst { it is ExtraRow && it.index == index }
        if (position >= 0) notifyItemChanged(position)
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is ExtrasHeaderRow -> TYPE_EXTRAS_HEADER
        is ExtraRow -> TYPE_EXTRA
        is DayHeaderRow -> TYPE_DAY_HEADER
        is SlotRow -> TYPE_SLOT
        is AddMealRow -> TYPE_ADD_MEAL
        AddDayRow -> TYPE_ADD_DAY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_EXTRAS_HEADER -> ViewHolder.ExtrasHeader(
                ItemFoodPlanDayHeaderBinding.inflate(inflater, parent, false)
            )
            TYPE_EXTRA -> ViewHolder.Extra(
                ItemFoodPlanExtraBinding.inflate(inflater, parent, false),
                onExtraClick, onExtraLongClick, onExtraQuantityChange,
                ::toggleExtraEditing, ::collapseExtraEditing, ::isExtraEditingIndex,
            )
            TYPE_DAY_HEADER -> ViewHolder.DayHeader(
                ItemFoodPlanDayHeaderBinding.inflate(inflater, parent, false)
            )
            TYPE_SLOT -> ViewHolder.Slot(
                ItemFoodPlanSlotBinding.inflate(inflater, parent, false),
                onSlotClick, onSlotLongClick,
            )
            TYPE_ADD_MEAL -> ViewHolder.AddMeal(
                ItemFoodPlanAddMealBinding.inflate(inflater, parent, false), onAddMeal,
            )
            else -> ViewHolder.AddDay(
                ItemFoodPlanAddDayBinding.inflate(inflater, parent, false), onAddDay,
            )
        }
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is ExtrasHeaderRow -> (holder as ViewHolder.ExtrasHeader).bind(row)
            is ExtraRow -> (holder as ViewHolder.Extra).bind(row)
            is DayHeaderRow -> (holder as ViewHolder.DayHeader).bind(row)
            is SlotRow -> (holder as ViewHolder.Slot).bind(row)
            is AddMealRow -> (holder as ViewHolder.AddMeal).bind(row)
            AddDayRow -> (holder as ViewHolder.AddDay).bind()
        }
    }

    private companion object {
        const val TYPE_EXTRAS_HEADER = 0
        const val TYPE_EXTRA = 1
        const val TYPE_DAY_HEADER = 2
        const val TYPE_SLOT = 3
        const val TYPE_ADD_MEAL = 4
        const val TYPE_ADD_DAY = 5

        /** Кружок в заголовке секции; общий bg_swatch не мутируем (shared drawable). */
        fun dotDrawable(color: Int) = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    sealed class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        class ExtrasHeader(
            private val binding: ItemFoodPlanDayHeaderBinding,
        ) : ViewHolder(binding.root) {

            fun bind(row: ExtrasHeaderRow) {
                val context = binding.root.context
                binding.foodDayDot.background = dotDrawable(
                    ContextCompat.getColor(context, R.color.meal_extras_dot)
                )
                binding.foodDayTitle.setText(R.string.food_plan_extras)
                binding.foodDayDate.setText(R.string.food_plan_extras_hint)
                binding.foodDayWeight.text = row.weightText
            }
        }

        class Extra(
            private val binding: ItemFoodPlanExtraBinding,
            private val onExtraClick: (Int) -> Unit,
            private val onExtraLongClick: (Int, View) -> Unit,
            private val onExtraQuantityChange: (Int, Int) -> Unit,
            private val toggleEditing: (Int) -> Unit,
            private val collapseEditing: () -> Unit,
            private val isEditingIndex: (Int) -> Boolean,
        ) : ViewHolder(binding.root) {

            fun bind(row: ExtraRow) {
                val context = binding.root.context
                binding.foodExtraStripe.setBackgroundColor(
                    row.group?.color ?: ContextCompat.getColor(context, R.color.stripe_uncategorized)
                )
                binding.foodExtraName.text = row.product?.name ?: "—"
                val editing = isEditingIndex(row.index)
                binding.foodExtraQtyStatic.visibility = if (editing) View.GONE else View.VISIBLE
                binding.foodExtraCluster.visibility = if (editing) View.VISIBLE else View.GONE
                binding.foodExtraQtyStatic.text = row.qtyText
                binding.foodExtraQtyValue.text = FoodQuantity.text(
                    row.extra.quantity, row.product, SettingsRepository.weightUnit, Locale.getDefault(),
                )

                binding.root.setOnClickListener {
                    if (isEditingIndex(row.index)) {
                        collapseEditing()
                    } else {
                        toggleEditing(row.index)
                    }
                }
                binding.root.setOnLongClickListener {
                    onExtraLongClick(row.index, binding.root)
                    true
                }
                binding.foodExtraMinus.setOnClickListener {
                    onExtraQuantityChange(row.index, -FoodQuantity.step(row.product, SettingsRepository.weightUnit))
                }
                binding.foodExtraPlus.setOnClickListener {
                    onExtraQuantityChange(row.index, FoodQuantity.step(row.product, SettingsRepository.weightUnit))
                }
            }
        }

        class DayHeader(
            private val binding: ItemFoodPlanDayHeaderBinding,
        ) : ViewHolder(binding.root) {

            fun bind(row: DayHeaderRow) {
                binding.foodDayDot.background = dotDrawable(0xFF26A69A.toInt())
                binding.foodDayTitle.text =
                    binding.root.context.getString(R.string.food_day_label, row.dayNumber)
                // Пустой текст оставляет weight-распорку: имя и вес не слипаются.
                binding.foodDayDate.text = row.dateText
                binding.foodDayDate.visibility = View.VISIBLE
                binding.foodDayWeight.text = row.weightText
            }
        }

        class Slot(
            private val binding: ItemFoodPlanSlotBinding,
            private val onSlotClick: (Int) -> Unit,
            private val onSlotLongClick: (Int, View) -> Unit,
        ) : ViewHolder(binding.root) {

            fun bind(row: SlotRow) {
                val context = binding.root.context
                binding.foodSlotType.text = FoodText.mealTypeLabel(context, row.mealType)
                if (row.optionName != null) {
                    binding.foodSlotName.text = row.optionName
                    binding.foodSlotName.setTextColor(
                        ContextCompat.getColor(context, R.color.text_primary)
                    )
                    binding.foodSlotWeight.text = row.weightText
                } else {
                    binding.foodSlotName.setText(R.string.food_slot_empty)
                    binding.foodSlotName.setTextColor(
                        ContextCompat.getColor(context, R.color.checklist_done_text)
                    )
                    binding.foodSlotWeight.text = ""
                }
                binding.root.setOnClickListener { onSlotClick(row.flatIndex) }
                binding.root.setOnLongClickListener {
                    onSlotLongClick(row.flatIndex, binding.root)
                    true
                }
            }
        }

        class AddMeal(
            private val binding: ItemFoodPlanAddMealBinding,
            private val onAddMeal: (Int) -> Unit,
        ) : ViewHolder(binding.root) {

            fun bind(row: AddMealRow) {
                binding.foodAddMealBtn.setOnClickListener { onAddMeal(row.dayNumber) }
            }
        }

        class AddDay(
            private val binding: ItemFoodPlanAddDayBinding,
            private val onAddDay: () -> Unit,
        ) : ViewHolder(binding.root) {

            fun bind() {
                binding.foodAddDayBtn.setOnClickListener { onAddDay() }
            }
        }
    }
}
