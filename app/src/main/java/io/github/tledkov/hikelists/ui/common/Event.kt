package io.github.tledkov.hikelists.ui.common

/**
 * Одноразовое событие для LiveData: значение доставляется наблюдателю
 * один раз (не переигрывается при повторной подписке / повороте экрана).
 */
class Event<out T>(private val content: T) {

    private var handled = false

    /** Значение без пометки «обработано» (для логов/отладки). */
    val peek: T
        get() = content

    /** Значение, если ещё не было обработано. */
    fun getIfNotHandled(): T? =
        if (handled) null else content.also { handled = true }
}
