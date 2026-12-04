package pl.stockmate

import org.junit.Assert.*
import org.junit.Test
import pl.stockmate.domain.ProductInput
import pl.stockmate.domain.ProductDraft
import pl.stockmate.domain.parsePrice

class ProductInputTest {
    @Test fun acceptsZeroAndTrimsName() {
        val input = requireNotNull(ProductInput.parse("  Karton  ", "0"))
        assertEquals("Karton", input.name)
        assertEquals(0, input.quantity)
    }

    @Test fun rejectsInvalidQuantities() {
        listOf("", "-1", "1.5", "2147483648").forEach {
            assertNull(ProductInput.parse("Karton", it))
        }
    }

    @Test fun rejectsBlankName() {
        assertNull(ProductInput.parse("  ", "2"))
    }

    @Test fun parsesPricesExactlyAndRejectsInvalidValues() {
        assertEquals(1299L, parsePrice("12,99"))
        assertEquals(50L, parsePrice("0.5"))
        assertEquals(Long.MAX_VALUE, parsePrice("92233720368547758,07"))
        listOf("", "-0,01", "1,234", "1e2", "1 000", "92233720368547758,08").forEach {
            assertNull(parsePrice(it))
        }
    }

    @Test fun normalizesOptionalFieldsAndValidatesMinimum() {
        val draft = ProductDraft(name = " Narzędzie ", code = " ", description = " ", minimum = "2")
        val input = requireNotNull(draft.parse())
        assertNull(input.code)
        assertNull(input.description)
        assertEquals(2, input.minimum)
        assertNull(draft.copy(minimum = "-1").parse())
    }
}
