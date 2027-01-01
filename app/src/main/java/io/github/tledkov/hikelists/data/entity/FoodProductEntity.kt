package io.github.tledkov.hikelists.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.FoodProductEntity.Companion.TABLE_NAME

@Entity(
    tableName = TABLE_NAME
)
data class FoodProductEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    /** Тип для закупки; null — «без типа». */
    val foodGroupId: Int?,
    val name: String,
    /** «WEIGHT» (навес в граммах) или «PIECE» (штуки). */
    val measureType: String,
    /** Для PIECE: вес одной единицы (пакетика, банки), г. */
    val unitWeightGr: Int = 0,
    /** Для PIECE: подпись единицы («шт», «пак.», «бат.»). */
    val pieceUnitLabel: String = "",
    /**
     * Не нормируется на человека: количество в меню берётся на весь поход
     * целиком, множитель участников не применяется (банки тушёнки и т. п.).
     */
    val notNormalizedPerPerson: Boolean = false,
    val description: String = "",
) {
    companion object {
        const val TABLE_NAME = "food_product"
        const val ID = "id"
    }
}
