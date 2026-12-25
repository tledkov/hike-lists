package io.github.tledkov.hikelists.ui.lists

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentListsBinding
import io.github.tledkov.hikelists.domain.InventoryList

class ListsFragment : Fragment(), ListViewHolder.OnItemClickListener {

    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
        )
    }

    private var _binding: FragmentListsBinding? = null

    private val binding get() = _binding!!

    private lateinit var listsAdapter: InventoryListsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentListsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initRecyclerView()

        listsVm.listLd.observe(viewLifecycleOwner) { lists ->
            listsAdapter.setLists(lists)
            updateIdleMessage(lists)
        }

        listsVm.duplicateCreatedLd.observe(viewLifecycleOwner) { event ->
            event.getIfNotHandled()?.let { newId ->
                openEditor(newId)
            }
        }

        binding.listsToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_add_item -> {
                    val action = ListsFragmentDirections.actionNavigationListsToEditListFragment()
                    requireView().findNavController().navigate(action)
                    true
                }
                R.id.action_duplicate_list -> {
                    showDuplicateDialog()
                    true
                }
                else -> false
            }
        }
    }

    private fun showDuplicateDialog() {
        val lists = listsVm.listLd.value.orEmpty()
        if (lists.isEmpty()) return

        val names = lists.map { it.name }.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.duplicate_list)
            .setItems(names) { _, which ->
                listsVm.duplicateList(lists[which])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openEditor(listId: Int) {
        val action = ListsFragmentDirections.actionNavigationListsToEditListFragment(listId)
        requireView().findNavController().navigate(action)
    }

    private fun initRecyclerView() {
        listsAdapter = InventoryListsAdapter(this)

        with(binding.listsList) {
            layoutManager = LinearLayoutManager(context)
            adapter = listsAdapter
            // ВАЖНО: setHasFixedSize(true) здесь нельзя — высота списка зависит
            // от содержимого, и с флагом RecyclerView перестаёт переразмечаться
            // при приходе данных (пустой экран после рестарта).
        }
    }

    private fun updateIdleMessage(lists: List<InventoryList>) {
        binding.listsIdleMessageText.isVisible = lists.isEmpty()
        // Дублировать нечего — прячем пункт меню.
        binding.listsToolbar.menu.findItem(R.id.action_duplicate_list).isVisible = lists.isNotEmpty()
    }

    override fun onItemClicked(view: View, item: InventoryList) {
        openEditor(item.id)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
