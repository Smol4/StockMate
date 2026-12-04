package pl.stockmate

import org.junit.Assert.*
import org.junit.Test
import pl.stockmate.domain.ProductInput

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
}
