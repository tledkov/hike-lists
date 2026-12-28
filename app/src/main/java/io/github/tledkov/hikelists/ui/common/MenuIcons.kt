package io.github.tledkov.hikelists.ui.common

import android.view.Menu

/**
 * Иконки у пунктов меню — правило интерфейса: в выпадающих меню (overflow
 * тулбара, контекстные PopupMenu) иконка стоит слева от названия.
 * `MenuBuilder` прячет их по умолчанию — включаем через reflection.
 * Класс androidx (не framework): ограничений скрытых API это не касается;
 * если вызов не пройдёт — пункты просто останутся без иконок.
 */
object MenuIcons {

    fun show(menu: Menu) {
        try {
            val method = menu.javaClass.getDeclaredMethod(
                "setOptionalIconsVisible", Boolean::class.javaPrimitiveType
            )
            method.isAccessible = true
            method.invoke(menu, true)
        } catch (_: Exception) {
            // мягкая деградация: меню без иконок
        }
    }
}
