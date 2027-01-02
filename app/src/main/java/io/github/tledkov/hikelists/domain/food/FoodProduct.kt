package io.github.tledkov.hikelists.domain.food

/**
 * Продукт справочника «Раскладки». Отдельная сущность от [io.github.tledkov.hikelists.domain.InventoryItem]:
 * у еды другие единицы (навес в граммах или штуки с весом одной единицы).
 */
data class FoodProduct(
    val id: Int,
    /** Тип для закупки/полоски; null — «без типа» (серая полоска). */
    val foodGroupId: Int?,
    val name: String,
    val measureType: MeasureType = MeasureType.WEIGHT,
    /** Для [MeasureType.PIECE]: вес одной единицы (пакетика, банки), г. */
    val unitWeightGr: Int = 0,
    /** Для [MeasureType.PIECE]: подпись единицы («шт», «пак.», «бат.»). */
    val pieceUnitLabel: String = "",
    /**
     * Не нормируется на человека: количество в меню берётся на весь поход
     * целиком, множитель участников не применяется (банки тушёнки и т. п.).
     */
    val notNormalizedPerPerson: Boolean = false,
    val description: String = "",
) {
    enum class MeasureType {
        /** Навес: в меню вводятся граммы. */
        WEIGHT,

        /** Штуки: в меню вводится количество единиц, вес = количество × [unitWeightGr]. */
        PIECE,
    }
}
