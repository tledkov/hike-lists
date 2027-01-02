package io.github.tledkov.hikelists.ui.food

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemFoodPlanCardBinding
import io.github.tledkov.hikelists.domain.food.FoodPlan
import java.text.DateFormat
import java.util.Date

/** Строка карточки раскладки: план + посчитанные на текущих справочниках веса. */
data class FoodPlanRow(
    val plan: FoodPlan,
    val perPersonGr: Int,
    val avgPerDayPerPerson: Int,
)

/**
 * Список раскладок: снимок + DiffUtil (конвенция адаптеров); тап — редактор,
 * долгий тап — меню (Отчёт / Копировать / Удалить) обрабатывает фрагмент.
 */
class FoodPlansAdapter(
    private val onClick: (FoodPlan) -> Unit,
    private val onLongClick: (View, FoodPlan) -> Unit,
) : RecyclerView.Adapter<FoodPlansAdapter.ViewHolder>() {

    private var rows: List<FoodPlanRow> = emptyList()

    fun setItems(newRows: List<FoodPlanRow>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = rows.size
            override fun getNewListSize() = newRows.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos].plan.id == newRows[newPos].plan.id

            override fun areContentsTheSame(oldPos: Int, newPos: Int) =
                rows[oldPos] == newRows[newPos]
        })
        rows = newRows
        diff.dispatchUpdatesTo(this)
    }

    fun rowAt(position: Int): FoodPlanRow = rows[position]

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFoodPlanCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(rows[position])
    }

    override fun getItemCount(): Int = rows.size

    inner class ViewHolder(
        private val binding: ItemFoodPlanCardBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(row: FoodPlanRow) {
            val plan = row.plan
            binding.foodPlanCardColor.setBackgroundColor(plan.color)
            binding.foodPlanCardName.text = plan.name
            binding.foodPlanCardMeta.text = binding.root.context.getString(
                R.string.food_plan_meta, plan.daysCount, plan.participantsCount,
                FoodText.weight(binding.root.context, row.avgPerDayPerPerson),
            )
            binding.foodPlanCardWeight.text = FoodText.weight(binding.root.context, row.perPersonGr)
            if (plan.savedAt != 0L) {
                binding.foodPlanCardSavedAt.visibility = View.VISIBLE
                binding.foodPlanCardSavedAt.text =
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(plan.savedAt))
            } else {
                binding.foodPlanCardSavedAt.visibility = View.GONE
            }

            binding.root.setOnClickListener { onClick(plan) }
            binding.root.setOnLongClickListener {
                onLongClick(binding.root, plan)
                true
            }
        }
    }
}
