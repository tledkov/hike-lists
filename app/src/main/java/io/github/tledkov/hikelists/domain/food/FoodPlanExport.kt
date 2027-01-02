package io.github.tledkov.hikelists.domain.food

/**
 * Генерация экспортных текстов раскладки: TSV для вставки в Google Таблицы
 * (буфер обмена), CSV с квотингом (файл через SAF/Share) и Markdown-сводка
 * для чата группы. Домен остаётся чистым: локализованные заголовки и подписи
 * передаёт UI, форматирование дат — лямбдой [dateText] (epochDay → текст).
 * Веса в экспорте — целые граммы на группу (без локальных форматов), как в
 * прототипе: Google Таблицы и Excel разбирают их одинаково в любой локали.
 */
object FoodPlanExport {

    /** Подписи колонок таблицы закупки. */
    data class ShoppingColumns(
        val group: String,
        val product: String,
        val weightGr: String,
        val quantity: String,
        val unitWeightGr: String,
        val bought: String,
    )

    /** Подписи колонок таблицы «Дни × Приёмы пищи»; [mealTypes] — 4 подписи по порядку [MealType]. */
    data class ScheduleColumns(
        val day: String,
        val date: String,
        val mealTypes: List<String>,
        val dayWeight: String,
    )

    /** Подписи секций Markdown; [mealTypes] — 4 подписи по порядку [MealType]. */
    data class MarkdownLabels(
        val shoppingHeader: String,
        val daysHeader: String,
        val dayPrefix: String,
        val extrasTitle: String,
        val mealTypes: List<String>,
    )

    // --- Закупка

    /** Строки таблицы закупки; последняя строка — «ИТОГО». */
    fun shoppingRows(
        columns: ShoppingColumns,
        ungroupedLabel: String,
        totalsLabel: String,
        totalsSubtitle: String,
        groups: List<ShoppingGroup>,
    ): List<List<String>> {
        val rows = mutableListOf(listOf(columns.group, columns.product, columns.weightGr, columns.quantity, columns.unitWeightGr, columns.bought))
        groups.forEach { group ->
            val groupName = group.group?.name ?: ungroupedLabel
            group.items.forEach { item ->
                val piece = item.product.measureType == FoodProduct.MeasureType.PIECE
                rows.add(
                    listOf(
                        groupName,
                        item.product.name,
                        item.totalGr.toString(),
                        if (piece) item.totalQuantity.toString() else "",
                        if (piece) item.product.unitWeightGr.toString() else "",
                        "",
                    )
                )
            }
        }
        rows.add(listOf(totalsLabel, totalsSubtitle, groups.sumOf { it.totalGr }.toString(), "", "", ""))
        return rows
    }

    fun shoppingTsv(
        columns: ShoppingColumns,
        ungroupedLabel: String,
        totalsLabel: String,
        totalsSubtitle: String,
        groups: List<ShoppingGroup>,
    ): String = toTsv(shoppingRows(columns, ungroupedLabel, totalsLabel, totalsSubtitle, groups))

    fun shoppingCsv(
        columns: ShoppingColumns,
        ungroupedLabel: String,
        totalsLabel: String,
        totalsSubtitle: String,
        groups: List<ShoppingGroup>,
    ): String = toCsv(shoppingRows(columns, ungroupedLabel, totalsLabel, totalsSubtitle, groups))

    // --- Раскладка по дням

    /** Строки матрицы + строка «Общее на поход» + строка «ИТОГО». */
    fun scheduleRows(
        columns: ScheduleColumns,
        days: List<MatrixDay>,
        extrasLabel: String,
        extrasGr: Int,
        totalsLabel: String,
        totalsSubtitle: String,
        dateText: (Long) -> String,
    ): List<List<String>> {
        val rows = mutableListOf(
            listOf(columns.day, columns.date) + columns.mealTypes + listOf(columns.dayWeight)
        )
        days.forEach { day ->
            val cells = columns.mealTypes.indices.map { index ->
                day.cells[MealType.entries[index]]
                    ?.joinToString("+") { it.optionName }
                    ?: "—"
            }
            val date = day.epochDay?.let(dateText) ?: "—"
            rows.add(listOf("${columns.day} ${day.dayNumber}", date) + cells + listOf(day.dayGr.toString()))
        }
        rows.add(
            listOf(extrasLabel, "—", "—", "—", "—", "—", extrasGr.toString())
        )
        rows.add(
            listOf(totalsLabel, totalsSubtitle, "", "", "", "", (days.sumOf { it.dayGr } + extrasGr).toString())
        )
        return rows
    }

    fun scheduleTsv(
        columns: ScheduleColumns,
        days: List<MatrixDay>,
        extrasLabel: String,
        extrasGr: Int,
        totalsLabel: String,
        totalsSubtitle: String,
        dateText: (Long) -> String,
    ): String = toTsv(
        scheduleRows(columns, days, extrasLabel, extrasGr, totalsLabel, totalsSubtitle, dateText)
    )

    fun scheduleCsv(
        columns: ScheduleColumns,
        days: List<MatrixDay>,
        extrasLabel: String,
        extrasGr: Int,
        totalsLabel: String,
        totalsSubtitle: String,
        dateText: (Long) -> String,
    ): String = toCsv(
        scheduleRows(columns, days, extrasLabel, extrasGr, totalsLabel, totalsSubtitle, dateText)
    )

    // --- Markdown

    /**
     * Markdown-сводка для чата группы: параметры, закупка по типам, раскладка
     * по дням и строка «Общего на поход».
     */
    fun markdown(
        planName: String,
        paramsLine: String,
        labels: MarkdownLabels,
        groups: List<ShoppingGroup>,
        days: List<MatrixDay>,
        extrasGr: Int,
        ungroupedLabel: String,
        dateText: (Long) -> String,
    ): String {
        val sb = StringBuilder()
        sb.append("# ").append(planName).append('\n')
        sb.append(paramsLine).append("\n\n")

        sb.append("## ").append(labels.shoppingHeader).append("\n\n")
        groups.forEach { group ->
            sb.append("**").append(group.group?.name ?: ungroupedLabel).append("** — ")
                .append(group.totalGr).append(" г\n")
            group.items.forEach { item ->
                sb.append("- ").append(item.product.name).append(" — ")
                    .append(shoppingItemText(item)).append('\n')
            }
        }

        sb.append('\n').append("## ").append(labels.daysHeader).append("\n\n")
        days.forEach { day ->
            val date = day.epochDay?.let { " (" + dateText(it) + ")" } ?: ""
            sb.append("**").append(labels.dayPrefix).append(' ').append(day.dayNumber).append("**")
                .append(date).append(" — ").append(day.dayGr).append(" г\n")
            day.cells.forEach { (mealType, cells) ->
                val typeLabel = labels.mealTypes.getOrElse(mealType.ordinal) { "" }
                cells.forEach { cell ->
                    sb.append("- ").append(typeLabel).append(": ").append(cell.optionName)
                        .append(" (").append(cell.weightGr).append(" г)\n")
                }
            }
        }
        sb.append("\n**").append(labels.extrasTitle).append("** — ").append(extrasGr).append(" г\n")
        return sb.toString()
    }

    /** Текст количества в закупке: «26 пак. · 52 г» для штучных, «360 г» для навеса. */
    fun shoppingItemText(item: ShoppingItem): String =
        if (item.product.measureType == FoodProduct.MeasureType.PIECE) {
            "${item.totalQuantity} ${item.product.pieceUnitLabel} · ${item.totalGr} г"
        } else {
            "${item.totalGr} г"
        }

    // --- Рендеры

    private fun toTsv(rows: List<List<String>>): String =
        rows.joinToString("\n") { row -> row.joinToString("\t") }

    /** Квотинг как у data/csv/CsvUtil (совместим с Google Таблицами и Excel). */
    private fun toCsv(rows: List<List<String>>): String =
        rows.joinToString("") { row ->
            row.joinToString(",") { field ->
                if (field.contains(',') || field.contains('"') || field.contains('\n')) {
                    "\"" + field.replace("\"", "\"\"") + "\""
                } else {
                    field
                }
            } + "\r\n"
        }
}
