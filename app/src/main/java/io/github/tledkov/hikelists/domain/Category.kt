package io.github.tledkov.hikelists.domain

data class Category(
    val id: Int,
    val name: String,
    val description: String,
    /** ARGB int, e.g. 0xFFE57373.toInt() */
    val color: Int,
    /** «Большая тройка» (палатка, спальник, рюкзак) — для статистики веса списка. */
    val isBigThree: Boolean = false,
    /** Переменный (расходуемый) вес — еда, топливо и т. п.; для статистики. */
    val isVariable: Boolean = false,
) {
    override fun toString(): String {
        return name
    }
}
