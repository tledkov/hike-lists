package io.github.tledkov.hikelists.domain

data class Category(
    val id: Int,
    val name: String,
    val description: String,
    /** ARGB int, e.g. 0xFFE57373.toInt() */
    val color: Int
) {
    override fun toString(): String {
        return name
    }
}
