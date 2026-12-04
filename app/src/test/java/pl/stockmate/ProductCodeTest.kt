package pl.stockmate

import org.junit.Assert.*
import org.junit.Test
import pl.stockmate.domain.ProductDraft
import pl.stockmate.domain.normalizeProductCode

class ProductCodeTest {
    @Test fun preservesCaseAndLeadingZeros() {
        assertEquals("000123", normalizeProductCode(" 000123 "))
        assertEquals("QR-xY-Ż", normalizeProductCode("QR-xY-Ż"))
        assertEquals("https://example.invalid/produkt", normalizeProductCode("https://example.invalid/produkt"))
    }

    @Test fun rejectsBlankOversizedOrControlValues() {
        for (invalid in listOf("", "   ", "x".repeat(513), "ab\ncd", "a\u0000b")) {
            assertNull(normalizeProductCode(invalid))
        }
        assertEquals(512, normalizeProductCode("x".repeat(512))?.length)
        assertNull(ProductDraft(name = "Produkt", code = "ab\ncd").parse())
        assertNull(requireNotNull(ProductDraft(name = "Produkt", code = " ").parse()).code)
    }
}
