package io.github.tledkov.hikelists.ui.food

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentFoodExportSheetBinding

/**
 * BottomSheet экспорта: TSV → буфер, CSV ×2 (SAF, UTF-8 BOM), Markdown → Share.
 * Действия выполняет фрагмент-владелец через [onAction].
 */
class FoodExportSheet : BottomSheetDialogFragment() {

    /** Вызывается фрагментом-владельцем до show(). */
    var onAction: ((tag: String) -> Unit)? = null

    private var _binding: FragmentFoodExportSheetBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentFoodExportSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val options = listOf(
            Triple("tsv", R.string.food_export_tsv, R.string.food_export_tsv_sub),
            Triple("csv_shop", R.string.food_export_csv_shop, R.string.food_export_hint),
            Triple("csv_days", R.string.food_export_csv_days, R.string.food_export_hint),
            Triple("md", R.string.food_export_md, R.string.food_export_hint),
        )
        options.forEach { (tag, titleRes, subRes) ->
            val item = layoutInflater.inflate(R.layout.item_food_export_option, binding.exportSheetOptions, false)
            item.findViewById<TextView>(R.id.export_option_title).setText(titleRes)
            item.findViewById<TextView>(R.id.export_option_sub).setText(subRes)
            item.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            item.setOnClickListener {
                onAction?.invoke(tag)
                dismiss()
            }
            binding.exportSheetOptions.addView(item)
        }
    }
}
