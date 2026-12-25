package io.github.tledkov.hikelists

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Проверка контекста инструментария. applicationId в debug-сборке имеет
 * суффикс .debug (см. build.gradle.kts).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("io.github.tledkov.hikelists.debug", appContext.packageName)
    }
}
