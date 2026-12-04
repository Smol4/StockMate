package pl.stockmate

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pl")
class ReportsScreenTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun displaysEmptyDashboardAndOpensCsvPickerFromFilteredReport() {
        waitFor("Brak produktów w magazynie.")
        ui.onNodeWithText("Raporty").performClick()
        waitFor("Okres: Ostatnie 7 dni")
        ui.onNodeWithText("Okres: Ostatnie 7 dni").performClick()
        ui.onNodeWithText("Ostatnie 30 dni").performClick()
        waitFor("Okres: Ostatnie 30 dni")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Brak operacji w wybranym okresie."))
        ui.onNodeWithText("Brak operacji w wybranym okresie.").assertIsDisplayed()
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        ui.onNodeWithText("Eksport historii").performClick()
        val request = shadowOf(ui.activity).nextStartedActivityForResult.intent
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, request.action)
        assertEquals("text/csv", request.type)
        assertEquals("stockmate-historia.csv", request.getStringExtra(Intent.EXTRA_TITLE))
    }

    private fun waitFor(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
