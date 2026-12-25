package io.github.tledkov.hikelists.ui.inventory

import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter

/**
 * Страницы каталога по категориям (табы). Используется и инвентарём,
 * и экраном выбора предметов — режим пробрасывается во вкладки.
 */
class CategoryTabsPagerAdapter(
    f: Fragment,
    private val inventoryVm: InventoryViewModel,
    private val mode: Int,
) : FragmentStateAdapter(f) {

    override fun getItemCount(): Int {
        return inventoryVm.tabs.size
    }

    override fun createFragment(position: Int): Fragment {
        return CategoryItemsFragment.newInstance(position, mode)
    }
}
