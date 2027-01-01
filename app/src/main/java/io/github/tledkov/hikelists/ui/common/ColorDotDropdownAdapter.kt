package io.github.tledkov.hikelists.ui.common

import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ItemColorDotDropdownBinding

/**
 * Строки дропдауна «кружок цвета + текст» (категория в редакторе предмета,
 * тип продукта в редакторе продукта) — те же кружки, что в строках справочников.
 * Закрытое поле показывает чистый текст: кружок живёт только в раскрытом списке.
 */
class ColorDotDropdownAdapter(
    context: Context,
    private val rows: List<Row>,
) : ArrayAdapter<ColorDotDropdownAdapter.Row>(context, R.layout.item_color_dot_dropdown, rows) {

    /** Строка списка: текст и цвет кружка (серый — «без категории/типа»). */
    data class Row(val text: String, val color: Int) {
        // Материаловский AutoCompleteTextView при выборе из списка пишет в поле
        // toString() элемента — возвращаем чистый текст, а не data-class-строку.
        override fun toString(): String = text
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val binding = (convertView?.tag as? ItemColorDotDropdownBinding)
            ?: ItemColorDotDropdownBinding.inflate(LayoutInflater.from(context), parent, false)
        val row = rows[position]
        binding.colorDot.backgroundTintList = ColorStateList.valueOf(row.color)
        binding.colorDotText.text = row.text
        binding.root.tag = binding
        return binding.root
    }
}
