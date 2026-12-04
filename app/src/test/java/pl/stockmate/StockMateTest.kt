package pl.stockmate

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pl")
class StockMateTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun savesProductAndUpdatesDashboardAndHistory() {
        ui.onNodeWithText("Produkty").performClick()
        ui.onNodeWithText("Dodaj produkt").performClick()
        ui.onNodeWithText("Nazwa").performTextReplacement("Karton")
        ui.onNodeWithText("Liczba sztuk").performTextReplacement("12")
        ui.onNodeWithText("Zapisz").performClick()
        ui.waitUntil(10_000) {
            ui.onAllNodes(androidx.compose.ui.test.hasText("12 szt.")).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Pulpit").performClick()
        ui.onNodeWithText("Liczba produktów: 1").assertIsDisplayed()
        ui.onNodeWithText("12 szt.").assertIsDisplayed()
        ui.onNodeWithText("Historia").performClick()
        ui.onNodeWithText("Karton").assertIsDisplayed()
        ui.onNodeWithText("Ustawienia").performClick()
        ui.onNodeWithText(BuildConfig.VERSION_NAME).assertIsDisplayed()
    }
}
