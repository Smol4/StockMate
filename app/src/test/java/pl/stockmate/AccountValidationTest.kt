package pl.stockmate

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import pl.stockmate.ui.AuthAction
import pl.stockmate.ui.validateCredentials

class AccountValidationTest {
    @Test fun validRegistrationAndReset() {
        assertNull(validateCredentials(" stock@example.test ", "stock-123", AuthAction.Register))
        assertNull(validateCredentials("stock@example.test", "", AuthAction.Reset))
    }

    @Test fun rejectsInvalidEmailAndMissingOrShortPasswords() {
        assertNotNull(validateCredentials("stock@example", "stock-123", AuthAction.Register))
        assertNotNull(validateCredentials("stock@example.test", "12345", AuthAction.Register))
        assertNotNull(validateCredentials("stock@example.test", "", AuthAction.Login))
    }
}
