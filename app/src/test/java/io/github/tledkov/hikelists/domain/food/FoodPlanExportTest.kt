package io.github.tledkov.hikelists.domain.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты генерации экспортных текстов (TSV / CSV / Markdown). */
class FoodPlanExportTest {

    private val group = FoodGroup(1, "Крупы и макароны", 0xFFFFB74D.toInt(), 0)

    private val shopping = listOf(
        ShoppingGroup(
            group = group,
            items = listOf(
                ShoppingItem(
                    FoodProduct(1, 1, "Греча", FoodProduct.MeasureType.WEIGHT),
                    totalQuantity = 360,
                    totalGr = 360,
                ),
                ShoppingItem(
                    FoodProduct(2, 1, "Чай", FoodProduct.MeasureType.PIECE, unitWeightGr = 2, pieceUnitLabel = "пак."),
                    totalQuantity = 26,
                    totalGr = 52,
                ),
            ),
            totalGr = 412,
        ),
        ShoppingGroup(
            group = null,
            items = listOf(
                ShoppingItem(
                    FoodProduct(3, null, "Конфеты, \"А\"", FoodProduct.MeasureType.PIECE, unitWeightGr = 15, pieceUnitLabel = "шт"),
                    totalQuantity = 4,
                    totalGr = 60,
                ),
            ),
            totalGr = 60,
        ),
    )

    private val columns = FoodPlanExport.ShoppingColumns(
        group = "Группа", product = "Продукт", weightGr = "Вес (г)",
        quantity = "Кол-во (шт/пак)", unitWeightGr = "Вес 1 шт (г)", bought = "Куплено",
    )

    private val scheduleColumns = FoodPlanExport.ScheduleColumns(
        day = "День", date = "Дата",
        mealTypes = listOf("Завтрак", "Перекус", "Обед", "Ужин"),
        dayWeight = "Вес дня (г)",
    )

    private val days = listOf(
        MatrixDay(
            dayNumber = 1,
            epochDay = 20_000L,
            cells = mapOf(
                MealType.SNACK to listOf(MatrixCell(4, "Перекус 1", 110)),
                MealType.DINNER to listOf(MatrixCell(1, "Ужин 1: Греча с мясом", 164)),
            ),
            dayGr = 274,
        ),
        MatrixDay(
            dayNumber = 2,
            epochDay = null,
            cells = mapOf(MealType.DINNER to listOf(MatrixCell(1, "Ужин 1", 164), MatrixCell(2, "Ужин 2", 177))),
            dayGr = 341,
        ),
    )

    private val dateText: (Long) -> String = { "д$it" }

    // --- Закупка

    @Test
    fun shoppingTsvLayout() {
        val tsv = FoodPlanExport.shoppingTsv(columns, "Без типа", "ИТОГО", "7 дн., 1 чел.", shopping)
        val rows = tsv.split("\n")
        assertEquals(5, rows.size) // заголовок + 3 продукта + ИТОГО

        assertEquals("Группа\tПродукт\tВес (г)\tКол-во (шт/пак)\tВес 1 шт (г)\tКуплено", rows[0])
        assertEquals("Крупы и макароны\tГреча\t360\t\t\t", rows[1])
        assertEquals("Крупы и макароны\tЧай\t52\t26\t2\t", rows[2])
        assertEquals("Без типа\tКонфеты, \"А\"\t60\t4\t15\t", rows[3])
        assertEquals("ИТОГО\t7 дн., 1 чел.\t472\t\t\t", rows[4])
    }

    @Test
    fun shoppingCsvQuotesCommasAndQuotes() {
        val csv = FoodPlanExport.shoppingCsv(columns, "Без типа", "ИТОГО", "7 дн., 1 чел.", shopping)
        assertTrue(csv.contains("\"Конфеты, \"\"А\"\"\",60,4,15,"))
        assertTrue(csv.endsWith("\r\n"))
        assertEquals(5, csv.split("\r\n").filter { it.isNotEmpty() }.size)
    }

    // --- Раскладка по дням

    @Test
    fun scheduleTsvLayout() {
        val tsv = FoodPlanExport.scheduleTsv(
            scheduleColumns, days, "Общее на поход", 105, "ИТОГО", "1 чел.", dateText,
        )
        val rows = tsv.split("\n")
        assertEquals(5, rows.size) // заголовок + 2 дня + Общее + ИТОГО

        assertEquals("День\tДата\tЗавтрак\tПерекус\tОбед\tУжин\tВес дня (г)", rows[0])
        assertEquals("День 1\tд20000\t—\tПерекус 1\t—\tУжин 1: Греча с мясом\t274", rows[1])
        assertEquals("День 2\t—\t—\t—\t—\tУжин 1+Ужин 2\t341", rows[2])
        assertEquals("Общее на поход\t—\t—\t—\t—\t—\t105", rows[3])
        assertEquals("ИТОГО\t1 чел.\t\t\t\t\t720", rows[4])
    }

    @Test
    fun scheduleCsvMatchesTsvFields() {
        val csv = FoodPlanExport.scheduleCsv(
            scheduleColumns, days, "Общее на поход", 105, "ИТОГО", "1 чел.", dateText,
        )
        val tsv = FoodPlanExport.scheduleTsv(
            scheduleColumns, days, "Общее на поход", 105, "ИТОГО", "1 чел.", dateText,
        )
        val csvFields = csv.split("\r\n").filter { it.isNotEmpty() }
            .map { row -> row.split(",").size }
        val tsvFields = tsv.split("\n").map { row -> row.split("\t").size }
        assertEquals(tsvFields, csvFields)
    }

    // --- Markdown

    @Test
    fun markdownStructure() {
        val labels = FoodPlanExport.MarkdownLabels(
            shoppingHeader = "Закупка",
            daysHeader = "Раскладка по дням",
            dayPrefix = "День",
            extrasTitle = "Общее на поход",
            mealTypes = listOf("Завтрак", "Перекус", "Обед", "Ужин"),
        )
        val md = FoodPlanExport.markdown(
            planName = "Поход на Енисей — питание",
            paramsLine = "7 дн. · 1 чел. · 3035 г на 1 чел.",
            labels = labels,
            groups = shopping,
            days = days,
            extrasGr = 105,
            ungroupedLabel = "Без типа",
            dateText = dateText,
        )

        assertTrue(md.startsWith("# Поход на Енисей — питание\n"))
        assertTrue(md.contains("## Закупка"))
        assertTrue(md.contains("**Крупы и макароны** — 412 г"))
        assertTrue(md.contains("- Чай — 26 пак. · 52 г"))
        assertTrue(md.contains("## Раскладка по дням"))
        assertTrue(md.contains("**День 1** (д20000) — 274 г"))
        assertTrue(md.contains("**День 2** — 341 г")) // без даты
        assertTrue(md.contains("- Ужин: Ужин 1 (164 г)"))
        assertTrue(md.contains("**Общее на поход** — 105 г"))
    }
}
