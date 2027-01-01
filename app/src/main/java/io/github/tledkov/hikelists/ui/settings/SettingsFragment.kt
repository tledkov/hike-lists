package io.github.tledkov.hikelists.ui.settings

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.databinding.FragmentSettingsBinding
import io.github.tledkov.hikelists.domain.WeightUnit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsFragment : Fragment() {

    companion object {
        private const val GITHUB_URL = "https://github.com/tledkov/hike-lists"
    }

    private val vm: SettingsViewModel by activityViewModels {
        SettingsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).backupRepository,
        )
    }

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val backupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            uri?.let { vm.backup(it) }
        }

    private val restoreLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { confirmRestore(it) }
        }

    private val equipmentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { vm.importEquipment(it) }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupWeightUnits()
        setupRows()

        vm.toast.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupWeightUnits() {
        val checkedId = when (SettingsRepository.weightUnit) {
            WeightUnit.GRAM -> R.id.rb_metric
            else -> R.id.rb_imperial
        }
        binding.rgWeightUnits.check(checkedId)

        binding.rgWeightUnits.setOnCheckedChangeListener { _, checkedId ->
            SettingsRepository.weightUnit = when (checkedId) {
                R.id.rb_imperial -> WeightUnit.OUNCE
                else -> WeightUnit.GRAM
            }
        }
    }

    private fun setupRows() {
        binding.rowCategories.setOnClickListener {
            it.findNavController()
                .navigate(R.id.action_navigation_settings_to_editCategoriesFragment)
        }

        binding.rowFoodGroups.setOnClickListener {
            it.findNavController()
                .navigate(R.id.action_navigation_settings_to_foodGroupsFragment)
        }

        binding.rowBackup.setOnClickListener {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            backupLauncher.launch("hikelists-backup-$date.zip")
        }

        binding.rowRestore.setOnClickListener {
            restoreLauncher.launch(arrayOf("application/zip"))
        }

        binding.rowImportEquipment.setOnClickListener {
            equipmentLauncher.launch(arrayOf("*/*"))
        }

        // About (C4): версия приложения + ссылка на репозиторий
        binding.rowAboutVersion.text = getString(R.string.about_version, appVersion())
        binding.rowAboutGithub.setOnClickListener {
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL))
            )
        }
    }

    private fun appVersion(): String = try {
        requireContext().packageManager
            .getPackageInfo(requireContext().packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    private fun confirmRestore(uri: Uri) {
        // Q3: восстановление — полная замена текущих данных.
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.restore_confirm_title)
            .setMessage(R.string.restore_confirm_message)
            .setPositiveButton(R.string.restore_data) { _, _ -> vm.restore(uri) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
