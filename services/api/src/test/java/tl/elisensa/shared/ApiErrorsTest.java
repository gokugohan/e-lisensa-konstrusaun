package tl.elisensa.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** ADR 0034: only our translation keys reach the client; anything else becomes a generic key. */
class ApiErrorsTest {

    @Test
    void ourKeysPass_otherMessagesDoNot() {
        assertThat(ApiErrors.safe("err.applicationNotFound", "err.generic")).isEqualTo("err.applicationNotFound");
        assertThat(ApiErrors.safe("val.required", "err.generic")).isEqualTo("val.required");
        assertThat(ApiErrors.safe("No enum constant tl.elisensa.applications.Status.X", "err.badRequest")).isEqualTo("err.badRequest");
        assertThat(ApiErrors.safe("ERROR: syntax error at or near \"select\"", "err.generic")).isEqualTo("err.generic");
        assertThat(ApiErrors.safe("err.x <script>", "err.generic")).isEqualTo("err.generic");
        assertThat(ApiErrors.safe(null, "err.notFound")).isEqualTo("err.notFound");
    }
}
