package io.github.tledkov.hikelists.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tledkov.hikelists.MainActivity
import io.github.tledkov.hikelists.R
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI smoke (C2.7): приложение стартует, вкладки переключаются,
 * ключевые элементы экранов отображаются. Не зависит от содержимого БД.
 *
 * Вкладки кликаются по id пунктов меню нижней навигации: у пункта
 * BottomNavigationView два TextView подписи (selected/unselected) —
 * withText нашёл бы оба (AmbiguousViewMatcherException).
 */
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @Test
    fun listsTabShowsRecycler() {
        ActivityScenario.launch(MainActivity::class.java)
        onView(withId(R.id.listsList)).check(matches(isDisplayed()))
        onView(withId(R.id.lists_toolbar)).check(matches(isDisplayed()))
    }

    @Test
    fun bottomNavigationSwitchesBetweenTabs() {
        ActivityScenario.launch(MainActivity::class.java)

        // Инвентарь: контейнер табов каталога
        onView(withId(R.id.navigation_inventory)).perform(click())
        onView(withId(R.id.category_tabs)).check(matches(isDisplayed()))

        // Настройки: строка «Edit categories»
        onView(withId(R.id.navigation_settings)).perform(click())
        onView(withId(R.id.row_categories)).check(matches(isDisplayed()))

        // Списки: снова RecyclerView вкладки Lists
        onView(withId(R.id.navigation_lists)).perform(click())
        onView(withId(R.id.listsList)).check(matches(isDisplayed()))
    }
}
