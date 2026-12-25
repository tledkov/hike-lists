package io.github.tledkov.hikelists.ui.common

import kotlin.random.Random

/**
 * Спокойные пастельные цвета интерфейса для полоски списка.
 * Используются и для случайного цвета нового списка, и для выбора цвета в редакторе.
 */
object ListColorPalette {

    val colors: IntArray = intArrayOf(
        0xFFE57373.toInt(), // soft red
        0xFFF48FB1.toInt(), // pink
        0xFFFFB74D.toInt(), // orange
        0xFFFFD54F.toInt(), // yellow
        0xFFAED581.toInt(), // light green
        0xFF4DB6AC.toInt(), // teal
        0xFF64B5F6.toInt(), // light blue
        0xFF7986CB.toInt(), // indigo
        0xFFBA68C8.toInt(), // purple
        0xFF90A4AE.toInt(), // blue gray
    )

    fun random(): Int = colors[Random.nextInt(colors.size)]
}
