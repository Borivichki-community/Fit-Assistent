package dev.andre.nutritionist.android.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LoadOnceTest {

    @get:Rule
    val compose = createComposeRule()

    private class ScreenViewModel : ViewModel()

    @Test
    fun `a recreated screen with the same view model is not loaded again`() {
        val viewModel = ScreenViewModel()
        var loads = 0
        val restoration = StateRestorationTester(compose)
        restoration.setContent { LoadOnce(viewModel, "diary") { loads++ } }
        compose.waitForIdle()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertEquals(1, loads)
    }

    @Test
    fun `a screen restored after the process was unloaded loads its new view model`() {
        var viewModel by mutableStateOf(ScreenViewModel())
        var loads = 0
        val restoration = StateRestorationTester(compose)
        restoration.setContent { LoadOnce(viewModel, "diary") { loads++ } }
        compose.waitForIdle()

        // Процесс выгружен: сохранённое состояние экрана восстановлено, а ViewModel уже другой.
        viewModel = ScreenViewModel()
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertEquals(2, loads)
    }

    @Test
    fun `other keys load again`() {
        val viewModel = ScreenViewModel()
        var key by mutableStateOf("first")
        val loadedKeys = mutableListOf<String>()
        compose.setContent { LoadOnce(viewModel, key) { loadedKeys += key } }
        compose.waitForIdle()

        key = "second"
        compose.waitForIdle()

        assertEquals(listOf("first", "second"), loadedKeys)
    }
}
