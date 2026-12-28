package io.github.tledkov.hikelists.domain

data class Category(
    val id: Int,
    val name: String,
    val description: String,
    /** ARGB int, e.g. 0xFFE57373.toInt() */
    val color: Int,
    /** «Большая тройка» (рюкзак, укрытие, спальник) — для статистики веса списка. */
    val isBigThree: Boolean = false,
    /** Базовая категория; false — расходуемое снаряжение (еда, топливо и т. п.). */
    val isBase: Boolean = true,
) {
    override fun toString(): String {
        return name
    }
}
