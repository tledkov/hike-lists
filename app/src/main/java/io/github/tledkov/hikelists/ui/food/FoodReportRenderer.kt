package io.github.tledkov.hikelists.ui.food

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.setMargins
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FoodReportContentBinding
import io.github.tledkov.hikelists.databinding.ItemFoodPlanDayHeaderBinding
import io.github.tledkov.hikelists.databinding.ItemFoodReportProductBinding
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.FoodPlan
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealOption
import io.github.tledkov.hikelists.domain.food.MealType
import io.github.tledkov.hikelists.ui.stats.CategoryDonutChart

/**
 * Заполнение отчёта раскладки (паттерн ListStatsReport): KPI, донат по типам,
 * закупка по группам и матрица «Дни × Приёмы пищи».
 */
object FoodReportRenderer {

    fun bindShopTab(
        binding: FoodReportContentBinding,
        plan: FoodPlan,
        optionsById: Map<Int, MealOption>,
        productsById: Map<Int, FoodProduct>,
        groupsById: Map<Int, FoodGroup>,
    ) {
        val context = binding.root.context
        val stats = FoodMath.stats(plan, optionsById, productsById)
        val shopping = FoodMath.shopping(plan, optionsById, productsById, groupsById)
        val matrix = FoodMath.matrix(plan, optionsById, productsById)

        // KPI
        binding.reportKpiTotalLabel.text =
            context.getString(R.string.food_report_total, plan.participantsCount)
        binding.reportKpiTotalValue.text = FoodText.weight(context, stats.groupGr)
        binding.reportKpiTotalSub.text = if (plan.participantsCount > 1) {
            context.getString(R.string.food_report_total_sub_per_person, FoodText.weight(context, stats.perPersonGr))
        } else {
            context.getString(R.string.food_report_total_sub_extras, FoodText.weight(context, stats.extrasGr))
        }
        binding.reportKpiAvgValue.text =
            context.getString(R.string.food_unit_g, stats.avgPerDayPerPerson)
        binding.reportKpiAvgSub.text =
            context.getString(R.string.food_report_avg_sub, stats.minDayGr, stats.maxDayGr)

        // Донат + легенда (в центре — только вес; подпись рисуется рядом в легенде)
        binding.reportDonut.setData(
            shopping.map { CategoryDonutChart.Slice(it.group?.color ?: grey(context), it.totalGr.toFloat()) },
            FoodText.weight(context, shopping.sumOf { it.totalGr }),
        )
        binding.reportDonutLegend.removeAllViews()
        shopping.forEach { group ->
            val row = linear(context, horizontal = true, marginPx = 0)
            row.gravity = Gravity.CENTER_VERTICAL
            row.addView(dot(context, group.group?.color ?: grey(context)))
            val name = TextView(context).apply {
                text = group.group?.name ?: context.getString(R.string.food_product_group_none)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = 7.dp(context) }
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxLines = 1
            }
            row.addView(name)
            val percent = if (stats.groupGr > 0) (group.totalGr * 100 / stats.groupGr) else 0
            val value = TextView(context).apply {
                text = "${FoodText.weight(context, group.totalGr)} ($percent%)"
                setTextColor(ContextCompat.getColor(context, R.color.checklist_done_text))
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
            }
            row.addView(value)
            binding.reportDonutLegend.addView(row)
        }

        // Закупка: группы по убыванию веса, внутри — продукты
        binding.reportShopping.removeAllViews()
        val inflater = android.view.LayoutInflater.from(context)
        shopping.forEach { group ->
            val header = ItemFoodPlanDayHeaderBinding.inflate(inflater, binding.reportShopping, false)
            header.foodDayDot.background = dotDrawable(
                group.group?.color ?: ContextCompat.getColor(context, R.color.stripe_uncategorized)
            )
            header.foodDayTitle.text =
                group.group?.name ?: context.getString(R.string.food_product_group_none)
            // Пустая распорка: имя группы и «вес · %» не слипаются.
            header.foodDayDate.text = ""
            header.foodDayDate.visibility = android.view.View.VISIBLE
            val percent = if (stats.groupGr > 0) (group.totalGr * 100 / stats.groupGr) else 0
            header.foodDayWeight.text = "${FoodText.weight(context, group.totalGr)} · $percent%"
            binding.reportShopping.addView(header.root)

            group.items.forEach { item ->
                val rowBinding = ItemFoodReportProductBinding.inflate(inflater, binding.reportShopping, false)
                rowBinding.reportRowStripe.setBackgroundColor(
                    group.group?.color ?: ContextCompat.getColor(context, R.color.stripe_uncategorized)
                )
                rowBinding.reportRowName.text = item.product.name
                rowBinding.reportRowSub.text =
                    if (item.product.measureType == FoodProduct.MeasureType.PIECE) {
                        context.getString(R.string.food_product_info_piece, item.product.pieceUnitLabel, item.product.unitWeightGr)
                    } else {
                        context.getString(R.string.food_product_info_weight)
                    }
                rowBinding.reportRowWeight.text = FoodText.weight(context, item.totalGr)
                rowBinding.reportRowQty.text =
                    if (item.product.measureType == FoodProduct.MeasureType.PIECE) {
                        "${item.totalQuantity} ${item.product.pieceUnitLabel}"
                    } else {
                        ""
                    }
                binding.reportShopping.addView(rowBinding.root)
            }
        }
    }

    fun bindMatrixTab(
        table: android.widget.TableLayout,
        plan: FoodPlan,
        optionsById: Map<Int, MealOption>,
        productsById: Map<Int, FoodProduct>,
    ) {
        val context = table.context
        table.removeAllViews()

        val mealLabels = FoodText.mealTypeLabels(context)
        // «День N» → префикс «День» как заголовок первой колонки
        val dayColumnTitle = context.getString(R.string.food_day_label, 1).split(" ").first()
        val headerCells = mutableListOf(dayColumnTitle) +
            mealLabels + listOf(context.getString(R.string.food_report_matrix_total))
        table.addView(headerRow(context, headerCells, emphasized = true))

        FoodMath.matrix(plan, optionsById, productsById).forEach { day ->
            val cells = mutableListOf(
                context.getString(R.string.food_day_label, day.dayNumber),
            )
            MealType.entries.forEach { type ->
                val cellTexts = day.cells[type]?.map { it.optionName } ?: listOf("—")
                cells.add(cellTexts.joinToString(" + "))
            }
            cells.add(FoodText.weight(context, day.dayGr))
            table.addView(headerRow(context, cells, emphasized = false))
        }

        // «Общее на поход» и ИТОГО
        val extrasWeight = FoodMath.extrasGroupGr(plan, productsById)
        table.addView(
            headerRow(
                context,
                listOf(context.getString(R.string.food_report_matrix_extras), "", "", "", "", FoodText.weight(context, extrasWeight)),
                emphasized = false,
            )
        )
        table.addView(
            headerRow(
                context,
                listOf(
                    context.getString(R.string.food_report_matrix_total),
                    context.getString(R.string.food_plan_params_days, plan.daysCount) + " · " +
                        context.getString(R.string.food_plan_participants, plan.participantsCount),
                    "", "", "",
                    FoodText.weight(context, FoodMath.stats(plan, optionsById, productsById).groupGr),
                ),
                emphasized = true,
            )
        )
    }

    // --- Помощники

    private fun headerRow(context: android.content.Context, cells: List<String>, emphasized: Boolean): TableRow {
        val row = TableRow(context)
        cells.forEach { text ->
            val tv = TextView(context).apply {
                setText(text)
                setTextSize(12f)
                setPadding(8.dp(context), 7.dp(context), 8.dp(context), 7.dp(context))
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                if (emphasized) setTypeface(typeface, Typeface.BOLD)
                background = GradientDrawable().apply {
                    setColor(
                        if (emphasized) {
                            ContextCompat.getColor(context, R.color.subtle_row_bg)
                        } else {
                            ContextCompat.getColor(context, android.R.color.transparent)
                        }
                    )
                }
            }
            row.addView(tv)
        }
        return row
    }

    private fun linear(
        context: android.content.Context,
        horizontal: Boolean,
        marginPx: Int,
    ): LinearLayout = LinearLayout(context).apply {
        orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { setMargins(marginPx) }
    }

    private fun dot(context: android.content.Context, color: Int): android.view.View =
        android.view.View(context).apply {
            layoutParams = LinearLayout.LayoutParams(10.dp(context), 10.dp(context))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 3.dp(context).toFloat()
                setColor(color)
            }
        }

    private fun grey(context: android.content.Context): Int =
        ContextCompat.getColor(context, R.color.stripe_uncategorized)

    /** Кружок в заголовке группы (общий bg_swatch не мутируем — shared drawable). */
    private fun dotDrawable(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun Int.dp(context: android.content.Context): Int =
        (this * context.resources.displayMetrics.density).toInt()
}
