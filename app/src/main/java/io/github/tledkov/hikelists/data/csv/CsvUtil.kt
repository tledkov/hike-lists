package io.github.tledkov.hikelists.data.csv

/**
 * Минимальные CSV-утилиты: строка с квотингом полей (совместима с [CSVReader])
 * и чтение всех строк файла. Вынесено из BackupRepository для тестируемости (C2.3).
 */
object CsvUtil {

    /** Формирует строку CSV: поля с запятой/кавычкой/переносом берутся в кавычки. */
    fun line(fields: List<String>): String =
        fields.joinToString(",") { quote(it) } + "\n"

    /** Читает все строки CSV-контента. */
    fun rows(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val reader = CSVReader(java.io.StringReader(content))
        try {
            while (true) {
                val row = reader.readNext() ?: break
                rows.add(row.toList())
            }
        } finally {
            reader.close()
        }
        return rows
    }

    private fun quote(value: String): String =
        if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
}
