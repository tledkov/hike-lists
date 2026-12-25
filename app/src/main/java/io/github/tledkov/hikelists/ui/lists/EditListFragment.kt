package io.github.tledkov.hikelists.ui.lists

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ListMainEditBinding

class EditListFragment : Fragment(), ListItemsAdapter.OnItemClickListener {

    private val args: EditListFragmentArgs by navArgs()

    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
        )
    }

    private var _binding: ListMainEditBinding? = null
    private val binding get() = _binding!!

    private lateinit var itemsAdapter: ListItemsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ListMainEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupNameField()
        setupRecyclerView()

        binding.listMainEditToolbar.menu.findItem(R.id.action_delete).isVisible = args.listId != -1

        // Черновик живёт в ViewModel: пересоздание фрагмента (поворот, процесс)
        // не теряет введённые данные.
        listsVm.loadDraft(args.listId)

        listsVm.draftLd.observe(viewLifecycleOwner) { draft ->
            draft ?: return@observe
            if (binding.listMainEditNameInput.text.toString() != draft.name) {
                binding.listMainEditNameInput.setText(draft.name)
            }
            itemsAdapter.setItems(draft.items)
            binding.listMainEditToolbar.menu.findItem(R.id.action_save)
                .isEnabled = draft.name.isNotBlank()
        }

        // Новый список: сразу открываем клавиатуру на имени в тулбаре.
        if (args.listId == -1) {
            focusNameInput()
        }
    }

    private fun focusNameInput() {
        binding.listMainEditNameInput.requestFocus()
        binding.listMainEditNameInput.post {
            val imm =
                requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(binding.listMainEditNameInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun setupToolbar() {
        binding.listMainEditToolbar.setNavigationOnClickListener { view ->
            view.findNavController().popBackStack()
        }

        binding.listMainEditToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_save -> {
                    listsVm.saveDraft(binding.listMainEditNameInput.text.toString().trim())
                    requireView().findNavController().popBackStack()
                    true
                }
                R.id.action_delete -> {
                    listsVm.deleteDraft()
                    requireView().findNavController().popBackStack()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupNameField() {
        binding.listMainEditNameInput.doAfterTextChanged { text ->
            binding.listMainEditToolbar.menu.findItem(R.id.action_save).isEnabled = !text.isNullOrBlank()
            listsVm.setDraftName(text?.toString().orEmpty())
        }
    }

    private fun setupRecyclerView() {
        itemsAdapter = ListItemsAdapter(this)
        binding.listMainEditItemsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = itemsAdapter
        }
    }

    override fun onItemChecked(position: Int, isChecked: Boolean) {
        listsVm.setDraftItemChecked(position, isChecked)
    }

    override fun onItemRemoveClicked(position: Int) {
        listsVm.removeDraftItemAt(position)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
