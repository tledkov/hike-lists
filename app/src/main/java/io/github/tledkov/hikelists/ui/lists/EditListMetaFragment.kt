package io.github.tledkov.hikelists.ui.lists

import android.os.Bundle
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.setFragmentResultListener
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.databinding.FragmentEditListMetaBinding
import io.github.tledkov.hikelists.domain.Weight
import io.github.tledkov.hikelists.domain.WeightUnit
import io.github.tledkov.hikelists.ui.common.ColorPickerDialogFragment
import io.github.tledkov.hikelists.ui.common.ListColorPalette
import io.github.tledkov.hikelists.ui.common.SwatchRow
import io.github.tledkov.hikelists.ui.common.WeightInput

/**
 * «Редактирование» списка: цвет, целевой вес (лимит багажа) и описание — то,
 * что не умещается в редакторе. Поля применяются к черновику кнопкой Save и
 * записываются на экране редактора вместе с остальными правками. Цвет —
 * исключение: применяется к черновику сразу (как и полоска карточки).
 */
class EditListMetaFragment : Fragment() {

    private val args: EditListMetaFragmentArgs by navArgs()

    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: FragmentEditListMetaBinding? = null
    private val binding get() = _binding!!

    /** Ряд свотчей + «ромашка»; отмечает выбранный цвет черновика. */
    private var swatchRow: SwatchRow? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentEditListMetaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.editListMetaToolbar.setNavigationOnClickListener {
            // Без Save: правки полей отброшены, черновик редактора не тронут.
            it.findNavController().popBackStack()
        }
        binding.editListMetaToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_save -> {
                    applyToDraft()
                    true
                }
                else -> false
            }
        }

        // Черновик уже загружен редактором (открываются только из него);
        // после смерти процесса — перечитаем сохранённое состояние.
        listsVm.loadDraft(args.listId)

        setupColorRow()

        listsVm.draftLd.observe(viewLifecycleOwner) { draft ->
            draft ?: return@observe
            swatchRow?.highlight(draft.color)
            if (binding.editListMetaTargetInput.hasFocus()) return@observe
            val weightUnit = SettingsRepository.weightUnit
            binding.editListMetaTargetLayout.suffixText = getString(
                when (weightUnit) {
                    WeightUnit.GRAM -> R.string.weight_unit_kilogram
                    WeightUnit.OUNCE, WeightUnit.POUND -> R.string.weight_unit_pound
                }
            )
            draft.targetGr?.let { target ->
                val text = WeightInput.formatList(
                    Weight(target), weightUnit, binding.root.resources.configuration.locales[0]
                )
                if (binding.editListMetaTargetInput.text?.toString() != text) {
                    binding.editListMetaTargetInput.setText(text)
                }
            }
            if (binding.editListMetaDescriptionInput.hasFocus()) return@observe
            if (binding.editListMetaDescriptionInput.text?.toString() != draft.description) {
                binding.editListMetaDescriptionInput.setText(draft.description)
            }
        }

        setupTargetWeightField()
    }

    /** Ряд цвета: свотчи и «ромашка»; выбранный цвет применяется сразу. */
    private fun setupColorRow() {
        swatchRow = SwatchRow.populate(
            binding.editListMetaSwatches,
            binding.editListMetaColorCustom,
            listsVm.draftLd.value?.color,
            onSwatch = { color -> listsVm.setDraftColor(color) },
            onCustom = {
                ColorPickerDialogFragment.show(
                    parentFragmentManager,
                    listsVm.draftLd.value?.color ?: ListColorPalette.random(),
                )
            },
        )
        // «Палитра» произвольного цвета отдаёт результат через Fragment Result API.
        setFragmentResultListener(ColorPickerDialogFragment.RESULT_KEY) { _, bundle ->
            listsVm.setDraftColor(bundle.getInt(ColorPickerDialogFragment.RESULT_COLOR))
        }
    }

    /**
     * Поле целевого веса — в «итоговых» единицах (кг/lb с одним знаком).
     * Те же два свойства, что у веса предмета (грабля 17): сначала фильтр
     * цифр с локальным разделителем, затем тип поля для клавиатуры.
     */
    private fun setupTargetWeightField() {
        val appLocale = binding.root.resources.configuration.locales[0]
        binding.editListMetaTargetInput.keyListener =
            DigitsKeyListener.getInstance(appLocale, false, true)
        binding.editListMetaTargetInput.setRawInputType(
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        // Правка поля снимает ошибку прошлого ввода.
        binding.editListMetaTargetInput.doAfterTextChanged {
            binding.editListMetaTargetLayout.error = null
        }
    }

    /** Save: валидирует вес и записывает поля в черновик редактора. */
    private fun applyToDraft() {
        val text = binding.editListMetaTargetInput.text?.toString()?.trim().orEmpty()
        val targetGr: Int?
        if (text.isEmpty()) {
            targetGr = null // пустое поле — снять лимит
        } else {
            val weight = WeightInput.parseList(text, SettingsRepository.weightUnit)
            if (weight == null) {
                binding.editListMetaTargetLayout.error =
                    getString(R.string.error_weight_invalid)
                return
            }
            targetGr = weight.weightGr
        }

        listsVm.setDraftTargetWeight(targetGr)
        listsVm.setDraftDescription(
            binding.editListMetaDescriptionInput.text?.toString()?.trim().orEmpty()
        )
        requireView().findNavController().popBackStack()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
