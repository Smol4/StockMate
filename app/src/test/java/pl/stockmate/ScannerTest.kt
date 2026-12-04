package pl.stockmate

import android.os.Looper
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pl.stockmate.ui.ScanError
import pl.stockmate.ui.ScanState
import pl.stockmate.ui.ScannerViewModel

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pl")
class ScannerTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun repeatedRecognitionPerformsOnlyOneLookup() {
        val response = CompletableDeferred<Long?>()
        val requests = mutableListOf<String>()
        val model = ScannerViewModel({ code -> requests += code; response.await() }, false, null)
        model.submit(" 000123 ")
        model.submit("000123")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("000123"), requests)
        assertSame(ScanState.LookingUp, model.state.value)
        response.complete(7)
        shadowOf(Looper.getMainLooper()).idle()
        val found = ScanState.Existing(7)
        assertEquals(found, model.state.value)
        assertTrue(model.deliver(found))
        assertFalse(model.deliver(found))
        model.submit("000123")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, requests.size)
    }

    @Test fun validatesManualCodeAndPrefillsNewProductWithoutCameraPermission() {
        ui.onNodeWithText("Skanuj kod").performClick()
        waitFor("Wpisz kod ręcznie")
        ui.onNodeWithText("Użyj kodu").performScrollTo().performClick()
        waitFor("Wpisz poprawny kod (maksymalnie 512 znaków).")
        enter("SKU-Nowy")
        waitFor("Brak produktu z tym kodem.")
        ui.onNodeWithText("Dodaj produkt z kodem").performScrollTo().performClick()
        waitFor("Nowy produkt")
        ui.onNodeWithText("Kod kreskowy / QR").performScrollTo().assertTextContains("SKU-Nowy")
        ui.onNodeWithText("Zapisz").assertIsNotEnabled()
    }

    @Test fun preservesDraftThenFindsProductAndRejectsDuplicateAssignment() {
        ui.onNodeWithText("Produkty").performClick()
        waitFor("Dodaj produkt")
        ui.onNodeWithText("Dodaj produkt").performClick()
        waitFor("Nazwa")
        ui.onNodeWithText("Nazwa").performTextReplacement("Kartonik")
        ui.onNodeWithText("Liczba sztuk").performTextReplacement("4")
        openFormScanner()
        enter("00042-Ab")
        waitFor("Nowy produkt")
        ui.onNodeWithText("Nazwa").assertTextContains("Kartonik")
        ui.onNodeWithText("Liczba sztuk").assertTextContains("4")
        ui.onNodeWithText("Zapisz").performClick()
        waitFor("Skanuj kod")
        ui.onNodeWithText("Skanuj kod").performClick()
        enter("00042-Ab")
        waitFor("Edytuj produkt")
        ui.onNodeWithText("Przyjmij towar").assertExists()
        ui.onNodeWithText("Wydaj towar").assertExists()
        ui.onNodeWithText("Wróć do listy").performClick()
        waitFor("Dodaj produkt")
        ui.onNodeWithText("Dodaj produkt").performClick()
        openFormScanner()
        enter("00042-Ab")
        waitFor("Ten kod ma już inny produkt.")
    }

    @Test fun allowsReassigningTheCurrentProductsCode() {
        val model = ScannerViewModel({ 9L }, true, 9L)
        model.submit("")
        assertEquals(ScanState.Error(ScanError.Invalid), model.state.value)
        model.submit("abc")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ScanState.Assignment("abc"), model.state.value)
    }

    private fun openFormScanner() {
        waitFor("Skanuj kod do formularza")
        ui.onNodeWithText("Skanuj kod do formularza").performScrollTo().performClick()
        waitFor("Wpisz kod ręcznie")
    }

    private fun enter(code: String) {
        waitFor("Wpisz kod ręcznie")
        ui.onNodeWithText("Wpisz kod ręcznie").performScrollTo().performTextReplacement(code)
        ui.onNodeWithText("Użyj kodu").performScrollTo().performClick()
    }

    private fun waitFor(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
