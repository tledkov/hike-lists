package io.github.tledkov.hikelists.data

import androidx.test.core.app.ApplicationProvider
import io.github.tledkov.hikelists.domain.ListSort
import io.github.tledkov.hikelists.domain.WeightUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * Дефолт единиц из локали устройства и приоритет сохранённого значения (C2.4).
 * Robolectric: настоящий SharedPreferences без эмулятора.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRepositoryTest {

    private val originalLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        SettingsRepository.init(ApplicationProvider.getApplicationContext())
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun `us locale defaults to ounce`() {
        Locale.setDefault(Locale("en", "US"))
        assertEquals(WeightUnit.OUNCE, SettingsRepository.weightUnit)
    }

    @Test
    fun `ru locale defaults to gram`() {
        Locale.setDefault(Locale("ru", "RU"))
        assertEquals(WeightUnit.GRAM, SettingsRepository.weightUnit)
    }

    @Test
    fun `stored value wins over locale default`() {
        Locale.setDefault(Locale("en", "US"))
        SettingsRepository.weightUnit = WeightUnit.GRAM
        assertEquals(WeightUnit.GRAM, SettingsRepository.weightUnit)

        Locale.setDefault(Locale("ru", "RU"))
        SettingsRepository.weightUnit = WeightUnit.OUNCE
        assertEquals(WeightUnit.OUNCE, SettingsRepository.weightUnit)
    }

    @Test
    fun `round trip set get`() {
        SettingsRepository.weightUnit = WeightUnit.POUND
        assertEquals(WeightUnit.POUND, SettingsRepository.weightUnit)
    }

    @Test
    fun `lists sort defaults to newest first and keeps stored value`() {
        assertEquals(ListSort.SAVED_AT_DESC, SettingsRepository.listsSort)

        SettingsRepository.listsSort = ListSort.MANUAL
        assertEquals(ListSort.MANUAL, SettingsRepository.listsSort)

        SettingsRepository.listsSort = ListSort.WEIGHT_ASC
        assertEquals(ListSort.WEIGHT_ASC, SettingsRepository.listsSort)
    }
}
