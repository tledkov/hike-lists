package io.github.tledkov.hikelists.ui.stats

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemStatsCategoryBinding
import io.github.tledkov.hikelists.databinding.ItemStatsSublistBinding
import io.github.tledkov.hikelists.databinding.ItemStatsTotalBinding
import io.github.tledkov.hikelists.databinding.ListStatsReportBinding
import io.github.tledkov.hikelists.domain.Category
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.domain.ListStats
import io.github.tledkov.hikelists.ui.common.WeightFormatter
import java.text.NumberFormat

/**
 * Отчёт по весу багажа (дерево списков, Q4/Q5 → a): общая картина по всем
 * предметам дерева + мини-таблица «по подспискам» с их целевыми весами.
 * Разметка list_stats_report.xml одна и та же для экрана статистики ([bind])
 * и для картинки «поделиться» ([renderBitmap]) — что видит пользователь,
 * то и уходит в PNG.
 */
object ListStatsReport {

    /** [tree] — DFS-порядок из редактора ([ListNode.depth] даёт прямых детей). */
    fun bind(binding: ListStatsReportBinding, tree: List<ListNode>) {
        val root = tree.firstOrNull() ?: return
        val stats = ListStats.ofLists(tree.map { it.list })
        val context = binding.root.context
        val percent = percentFormat()

        binding.statsReportTitle.text =
            root.list.name.ifBlank { context.getString(R.string.edit_list_title) }
        val total = WeightFormatter.formatWeight(context, stats.totalGr)
        binding.statsReportTotal.text = context.getString(R.string.list_stats_total_weight, total)
        bindTarget(binding, context, stats, root.list.targetGr)

        binding.statsReportDonut.setData(
            stats.categories.map {
                CategoryDonutChart.Slice(colorOf(context, it.category), stats.share(it.weightGr))
            },
            total,
        )
        bindTotal(binding.statsReportBigThree, R.string.category_big_three, context, stats, stats.bigThreeGr)
        bindTotal(binding.statsReportBase, R.string.stats_base, context, stats, stats.baseGr)
        bindTotal(binding.statsReportVariable, R.string.stats_variable, context, stats, stats.variableGr)

        binding.statsReportCategories.removeAllViews()
        val inflater = LayoutInflater.from(context)
        stats.categories.forEach { entry ->
            val row = ItemStatsCategoryBinding.inflate(inflater, binding.statsReportCategories, false)
            row.statsCategoryColor.backgroundTintList = ColorStateList.valueOf(colorOf(context, entry.category))
            row.statsCategoryName.text =
                entry.category?.name ?: context.getString(R.string.stats_no_category)
            row.statsCategoryWeight.text = WeightFormatter.formatWeight(context, entry.weightGr)
            row.statsCategoryShare.text = percent.format(stats.share(entry.weightGr))
            binding.statsReportCategories.addView(row.root)
        }

        bindSublists(binding, context, inflater, tree.filter { it.depth == 1 })
    }

    /** Отчёт во всю высоту, всегда в светлой теме — читается в любом мессенджере. */
    fun renderBitmap(context: Context, tree: List<ListNode>): Bitmap {
        val width = context.resources.displayMetrics.widthPixels
        val binding = ListStatsReportBinding.inflate(LayoutInflater.from(lightContext(context)), null, false)
        bind(binding, tree)

        val root: View = binding.root
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        root.layout(0, 0, width, root.measuredHeight)

        val bitmap = Bitmap.createBitmap(width, root.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        root.draw(canvas)
        return bitmap
    }

    /**
     * Мини-таблица «по подспискам» (Q5 → a): вес поддерева каждого прямого
     * ребёнка; если у него задан целевой вес — «вес / лимит», при превышении —
     * красным. Скрывается, когда подсписков нет.
     */
    private fun bindSublists(
        binding: ListStatsReportBinding,
        context: Context,
        inflater: LayoutInflater,
        sublists: List<ListNode>,
    ) {
        binding.statsReportSublistsBlock.isVisible = sublists.isNotEmpty()
        binding.statsReportSublists.removeAllViews()
        sublists.forEach { node ->
            val row = ItemStatsSublistBinding.inflate(inflater, binding.statsReportSublists, false)
            row.statsSublistColor.backgroundTintList = ColorStateList.valueOf(node.list.color)
            row.statsSublistName.text = node.list.name
            val weight = node.subtreeWeightGr
            val target = node.list.targetGr
            row.statsSublistWeight.text = if (target != null) {
                "${WeightFormatter.formatWeight(context, weight)} / " +
                    WeightFormatter.formatWeight(context, target)
            } else {
                WeightFormatter.formatWeight(context, weight)
            }
            val over = target != null && weight > target
            row.statsSublistWeight.setTextColor(
                if (over) ContextCompat.getColor(context, R.color.stats_over_target)
                else MaterialColors.getColor(row.statsSublistWeight, android.R.attr.textColorPrimary)
            )
            binding.statsReportSublists.addView(row.root)
        }
    }

    /** Строка целевого веса под заголовком; при превышении — красным. */
    private fun bindTarget(
        binding: ListStatsReportBinding,
        context: Context,
        stats: ListStats,
        targetGr: Int?,
    ) {
        binding.statsReportTarget.isVisible = targetGr != null
        val target = targetGr ?: return
        val over = stats.totalGr > target
        binding.statsReportTarget.text = if (over) {
            context.getString(
                R.string.stats_target_exceeded,
                WeightFormatter.formatWeight(context, target),
                WeightFormatter.formatWeight(context, stats.totalGr - target),
            )
        } else {
            context.getString(R.string.stats_target, WeightFormatter.formatWeight(context, target))
        }
        binding.statsReportTarget.setTextColor(
            if (over) ContextCompat.getColor(context, R.color.stats_over_target)
            else MaterialColors.getColor(binding.statsReportTarget, android.R.attr.textColorSecondary)
        )
        binding.statsReportTarget.setTypeface(
            null,
            if (over) Typeface.BOLD else Typeface.NORMAL
        )
    }

    private fun bindTotal(
        binding: ItemStatsTotalBinding,
        labelRes: Int,
        context: Context,
        stats: ListStats,
        weightGr: Int,
    ) {
        binding.statsTotalLabel.setText(labelRes)
        binding.statsTotalValue.text = context.getString(
            R.string.stats_weight_share,
            WeightFormatter.formatWeight(context, weightGr),
            percentFormat().format(stats.share(weightGr)),
        )
    }

    /** Цвет категории в диаграмме и таблице; без категории — серый, как полоска в строках. */
    private fun colorOf(context: Context, category: Category?): Int =
        category?.color ?: ContextCompat.getColor(context, R.color.stripe_uncategorized)

    private fun percentFormat(): NumberFormat =
        NumberFormat.getPercentInstance().apply { maximumFractionDigits = 0 }

    /** Тема приложения с принудительно выключенным ночным режимом. */
    private fun lightContext(context: Context): Context {
        val config = Configuration(context.resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            Configuration.UI_MODE_NIGHT_NO
        return ContextThemeWrapper(context.createConfigurationContext(config), R.style.Theme_HikeLists)
    }
}
