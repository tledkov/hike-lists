package io.github.tledkov.hikelists.ui.common

import android.app.AlertDialog
import android.app.Dialog
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Bundle
import android.widget.SeekBar
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.DialogColorPickerBinding

/**
 * «Палитра» произвольного цвета: тон, насыщенность и яркость — тремя градиентными
 * ползунками (HSV, без прозрачности). Стартует от текущего цвета. Результат
 * отдаёт через Fragment Result API ключом [RESULT_KEY]; вызывающий фрагмент
 * применяет его так же, как свотч палитры.
 */
class ColorPickerDialogFragment : DialogFragment() {

    private var hue = 0f
    private var saturation = 1f
    private var value = 1f

    private var binding: DialogColorPickerBinding? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            hue = savedInstanceState.getFloat(STATE_HUE)
            saturation = savedInstanceState.getFloat(STATE_SATURATION)
            value = savedInstanceState.getFloat(STATE_VALUE)
        } else {
            val hsv = FloatArray(3)
            Color.colorToHSV(requireArguments().getInt(ARG_INITIAL_COLOR), hsv)
            hue = hsv[0]
            saturation = hsv[1]
            value = hsv[2]
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialogBinding = DialogColorPickerBinding.inflate(layoutInflater)
        binding = dialogBinding

        val hueBar = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED)
        )
        // Градиенты насыщенности и яркости зависят от тона — обновляются в renderGradients().
        setupBar(dialogBinding.colorPickerHue, hueBar) { progress -> hue = progress.toFloat() }
        setupBar(dialogBinding.colorPickerSaturation, null) { progress -> saturation = progress / 255f }
        setupBar(dialogBinding.colorPickerValue, null) { progress -> value = progress / 255f }

        renderGradients()
        renderPreview()
        return AlertDialog.Builder(requireContext())
            .setTitle(R.string.color_custom)
            .setView(dialogBinding.root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                setFragmentResult(RESULT_KEY, bundleOf(RESULT_COLOR to currentColor()))
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
    }

    private fun setupBar(seekBar: SeekBar, background: GradientDrawable?, onProgress: (Int) -> Unit) {
        // Саму дорожку рисует background (градиент); штатная — прозрачная.
        seekBar.progressDrawable = ColorDrawable(Color.TRANSPARENT)
        if (background != null) seekBar.background = bar(seekBar, background)
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                // setProgress из render() приходит с fromUser = false — не реагируем.
                if (!fromUser) return
                onProgress(progress)
                renderGradients()
                renderPreview()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })
    }

    /** Полоска 16dp по центру ползунка (28dp), со скруглёнными углами. */
    private fun bar(seekBar: SeekBar, gradient: GradientDrawable): InsetDrawable {
        gradient.cornerRadius = 5 * seekBar.resources.displayMetrics.density
        val inset = (6 * seekBar.resources.displayMetrics.density).toInt()
        return InsetDrawable(gradient, 0, inset, 0, inset)
    }

    private fun renderGradients() {
        val b = binding ?: return
        val pureHue = Color.HSVToColor(floatArrayOf(hue, 1f, 1f))

        b.colorPickerHue.progress = hue.toInt()
        b.colorPickerSaturation.progress = (saturation * 255).toInt()
        b.colorPickerValue.progress = (value * 255).toInt()

        b.colorPickerSaturation.background = bar(
            b.colorPickerSaturation,
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.WHITE, pureHue))
        )
        b.colorPickerValue.background = bar(
            b.colorPickerValue,
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.BLACK, pureHue))
        )
    }

    private fun renderPreview() {
        binding?.colorPickerPreview?.backgroundTintList = ColorStateList.valueOf(currentColor())
    }

    private fun currentColor(): Int = Color.HSVToColor(floatArrayOf(hue, saturation, value))

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putFloat(STATE_HUE, hue)
        outState.putFloat(STATE_SATURATION, saturation)
        outState.putFloat(STATE_VALUE, value)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        binding = null
    }

    companion object {
        const val RESULT_KEY = "color_picked"
        const val RESULT_COLOR = "color"
        private const val TAG = "color_picker"
        private const val ARG_INITIAL_COLOR = "initial_color"
        private const val STATE_HUE = "hue"
        private const val STATE_SATURATION = "saturation"
        private const val STATE_VALUE = "value"

        fun show(fragmentManager: FragmentManager, initialColor: Int) {
            ColorPickerDialogFragment()
                .apply { arguments = bundleOf(ARG_INITIAL_COLOR to initialColor) }
                .show(fragmentManager, TAG)
        }
    }
}
