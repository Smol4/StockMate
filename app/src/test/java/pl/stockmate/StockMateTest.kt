package pl.stockmate

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
        openProducts()
        ui.onNodeWithText("Dodaj produkt").performClick()
        field("Nazwa", "Karton")
        field("Liczba sztuk", "12")
        ui.onNodeWithText("Zapisz").performClick()
        waitFor("12 szt.")
        ui.onNodeWithText("Pulpit").performClick()
        ui.onNodeWithText("Liczba produktów: 1").assertIsDisplayed()
        ui.onNodeWithText("12 szt.").assertIsDisplayed()
        ui.onNodeWithText("Historia").performClick()
        waitFor("Karton")
        ui.onNodeWithText("Karton").assertIsDisplayed()
        ui.onNodeWithText("Ustawienia").performClick()
        ui.onNodeWithText(BuildConfig.VERSION_NAME).assertIsDisplayed()
    }

    @Test fun findsEditsAndDeletesProduct() {
        openProducts()
        ui.onNodeWithText("Dodaj produkt").performClick()
        field("Nazwa", "Maka")
        field("Liczba sztuk", "2")
        ui.onNodeWithText("Jednostka: szt.").performScrollTo().performClick()
        ui.onNodeWithText("kg").performClick()
        field("Kod kreskowy / QR", "00202")
        field("Kategoria", "Surowce")
        field("Cena jednostkowa (PLN)", "3,49")
        field("Stan minimalny", "5")
        ui.onNodeWithText("Zapisz").performClick()
        waitFor("Maka")
        ui.onNodeWithText("Poniżej minimum").assertIsDisplayed()

        ui.onNodeWithText("Kategoria: Wszystkie kategorie").performClick()
        ui.onNode(hasText("Surowce") and hasAnyAncestor(isPopup())).performClick()
        ui.onNodeWithText("Kategoria: Surowce").assertIsDisplayed()
        ui.onNodeWithText("Sortowanie: Nazwa A–Z").performClick()
        ui.onNodeWithText("Stan rosnąco").performClick()
        ui.onNodeWithText("Sortowanie: Stan rosnąco").assertIsDisplayed()
        field("Szukaj po nazwie lub kodzie", "niewynik")
        ui.onNodeWithText("Brak produktów pasujących do wyszukiwania lub filtra.").assertIsDisplayed()
        field("Szukaj po nazwie lub kodzie", "00202")
        ui.onNodeWithText("Szukaj po nazwie lub kodzie").performImeAction()
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        ui.onNodeWithText("Maka").performClick()
        waitFor("Edytuj produkt")
        ui.onNodeWithText("Maka").assertIsDisplayed()
        ui.onNodeWithText("Edytuj produkt").performClick()
        waitFor("Edycja produktu")
        field("Nazwa", "Maka pszenna")
        ui.onNodeWithText("Zapisz").performClick()
        waitFor("Maka pszenna")
        waitFor("Usuń produkt")
        ui.onNodeWithText("Usuń produkt").performClick()
        ui.onNodeWithText("Anuluj").performClick()
        ui.onNodeWithText("Usuń produkt").performClick()
        ui.onNodeWithText("Usuń", ignoreCase = false).performClick()
        waitFor("Brak produktów w magazynie.")
    }

    @Test fun movementIsNotRepeatedAfterActivityRecreation() {
        openProducts()
        ui.onNodeWithText("Dodaj produkt").performClick()
        field("Nazwa", "Tasma")
        ui.onNodeWithText("Zapisz").performClick()
        waitFor("Tasma")
        ui.onNodeWithText("Tasma").performClick()
        waitFor("Edytuj produkt")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Przyjmij towar"))
        ui.onNodeWithText("Przyjmij towar").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitFor("Ilość (szt.)")
        ui.onNodeWithText("Ilość (szt.)").performTextReplacement("3")
        ui.activityRule.scenario.recreate()
        waitFor("Ilość (szt.)")
        ui.onNodeWithText("Ilość (szt.)").assertIsDisplayed()
        ui.onNodeWithText("Potwierdź").performClick()
        waitFor("Zapisano przyjęcie PZ.")
        ui.activityRule.scenario.recreate()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Historia produktu"))
        ui.onNodeWithText("Historia produktu").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitFor("+3 szt.")
        ui.onAllNodesWithText("+3 szt.").assertCountEquals(1)
        ui.onNodeWithText("Stan po operacji: 3 szt.").assertIsDisplayed()
    }

    private fun openProducts() {
        ui.onNodeWithText("Produkty").performClick()
        waitFor("Dodaj produkt")
    }

    private fun waitFor(text: String) {
        ui.waitUntil(10_000) {
            ui.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun field(label: String, value: String) {
        ui.onNodeWithText(label).performScrollTo().performTextReplacement(value)
    }
}
