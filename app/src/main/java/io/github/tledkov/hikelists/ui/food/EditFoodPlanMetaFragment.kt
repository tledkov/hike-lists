package io.github.tledkov.hikelists.ui.food

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.navArgs
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentEditFoodPlanMetaBinding
import io.github.tledkov.hikelists.ui.common.ColorPickerDialogFragment
import io.github.tledkov.hikelists.ui.common.ListColorPalette
import io.github.tledkov.hikelists.ui.common.SwatchRow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * «Редактирование» раскладки: имя, описание, цвет, дни, участники, дата начала.
 * Поля применяются к черновику кнопкой Save; цвет — сразу (как в
 * EditListMetaFragment). При уменьшении дней с назначениями — подтверждение.
 */
class EditFoodPlanMetaFragment : Fragment() {

    private var _binding: FragmentEditFoodPlanMetaBinding? = null
    private val binding get() = _binding!!

    private val args: EditFoodPlanMetaFragmentArgs by navArgs()

    private val planVm: FoodPlanEditorViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodPlanEditorViewModelFactory(app, app.foodPlanRepository, app.foodCatalogRepository)
    }

    /** Локальные значения степперов до Save. */
    private var daysValue = 1
    private var peopleValue = 1

    private var startDateEpochDay: Long? = null

    /** Результат «ромашки» произвольного цвета (Fragment Result API). */
    private var onCustomColorPicked: ((Int) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEditFoodPlanMetaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        planVm.loadDraft(args.foodPlanId)

        val draft = planVm.draftLd.value
        daysValue = draft?.daysCount ?: 1
        peopleValue = draft?.participantsCount ?: 1
        startDateEpochDay = draft?.startDateEpochDay

        binding.editPlanMetaNameInput.setText(draft?.name ?: "")
        binding.editPlanMetaDescInput.setText(draft?.description ?: "")

        // Цвет применяется к черновику сразу (палитра + ромашка).
        var swatchRow: SwatchRow? = null
        swatchRow = SwatchRow.populate(
            binding.editPlanMetaSwatches,
            binding.editPlanMetaColorCustom,
            draft?.color,
            onSwatch = { color ->
                swatchRow?.highlight(color)
                planVm.setDraftColor(color)
            },
            onCustom = {
                ColorPickerDialogFragment.show(parentFragmentManager, draft?.color ?: ListColorPalette.random())
            },
        )
        childFragmentManager.setFragmentResultListener(ColorPickerDialogFragment.RESULT_KEY, viewLifecycleOwner) { _, bundle ->
            val color = bundle.getInt(ColorPickerDialogFragment.RESULT_COLOR)
            onCustomColorPicked?.invoke(color)
        }
        onCustomColorPicked = { color ->
            swatchRow?.highlight(color)
            planVm.setDraftColor(color)
        }

        binding.editPlanMetaNameInput.doAfterTextChanged { text -> planVm.setDraftName(text?.toString() ?: "") }
        binding.editPlanMetaDescInput.doAfterTextChanged { text -> planVm.setDraftDescription(text?.toString() ?: "") }

        binding.editPlanMetaDaysMinus.setOnClickListener { setDays(daysValue - 1) }
        binding.editPlanMetaDaysPlus.setOnClickListener { setDays(daysValue + 1) }
        binding.editPlanMetaPeopleMinus.setOnClickListener { setPeople(peopleValue - 1) }
        binding.editPlanMetaPeoplePlus.setOnClickListener { setPeople(peopleValue + 1) }
        refreshSteppers()
        refreshDateField()

        binding.editPlanMetaDateInput.setOnClickListener { showDatePicker() }
        binding.editPlanMetaDateClear.setOnClickListener {
            startDateEpochDay = null
            refreshDateField()
        }

        binding.editPlanMetaToolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        binding.editPlanMetaToolbar.setOnMenuItemClickListener { menuItem ->
            if (menuItem.itemId == R.id.action_plan_meta_save) {
                save()
                true
            } else {
                false
            }
        }
    }

    private fun setDays(value: Int) {
        val newValue = value.coerceIn(1, 60)
        if (newValue == daysValue) return
        daysValue = newValue
        refreshSteppers()
    }

    private fun setPeople(value: Int) {
        peopleValue = value.coerceIn(1, 99)
        refreshSteppers()
    }

    private fun refreshSteppers() {
        binding.editPlanMetaDaysValue.text = daysValue.toString()
        binding.editPlanMetaPeopleValue.text = peopleValue.toString()
    }

    private fun refreshDateField() {
        binding.editPlanMetaDateClear.visibility =
            if (startDateEpochDay != null) View.VISIBLE else View.GONE
        binding.editPlanMetaDateInput.setText(
            startDateEpochDay?.let {
                LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
            } ?: ""
        )
    }

    private fun showDatePicker() {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.food_plan_start_date)
            .setSelection((startDateEpochDay ?: LocalDate.now().toEpochDay()) * 86_400_000L)
            .build()
        picker.addOnPositiveButtonClickListener { epochMillis ->
            startDateEpochDay = epochMillis / 86_400_000L
            refreshDateField()
        }
        picker.show(childFragmentManager, "planStartDate")
    }

    /** Save: дни/участники/дата → черновик; уменьшение дней с назначениями — подтверждение. */
    private fun save() {
        planVm.setDraftStartDate(startDateEpochDay)
        if (daysValue < (planVm.draftLd.value?.daysCount ?: daysValue)) {
            val dropped = planVm.droppedAssignedDays(daysValue)
            if (dropped > 0) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.food_plan_days_hint)
                    .setMessage(
                        getString(
                            R.string.food_plan_reduce_days_confirm,
                            daysValue + 1, planVm.draftLd.value?.daysCount ?: 0,
                        )
                    )
                    .setPositiveButton(R.string.food_apply) { _, _ -> applyAndExit() }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
                return
            }
        }
        applyAndExit()
    }

    private fun applyAndExit() {
        planVm.setDraftDaysCount(daysValue)
        planVm.setDraftParticipantsCount(peopleValue)
        Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }
}
