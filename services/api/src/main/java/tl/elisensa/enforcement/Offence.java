package tl.elisensa.enforcement;

import java.math.BigDecimal;

/**
 * What the inspector found, which is also the offence a fine is for. Fine ranges in US$ are set by DL 9/2022 art. 46
 * itself (not by a pending regulation), so they live here; a company is fined within its own range.
 */
public enum Offence {
    NO_LICENCE(100, 15_000),
    NOT_AS_APPROVED(250, 10_000),
    USE_WITHOUT_USE_LICENCE(250, 10_000),
    NO_SITE_NOTICE_OR_LOGBOOK(250, 2_000),
    FALSE_DECLARATION(250, 15_000);

    /** Art. 46: range for companies, whatever the offence. */
    static final BigDecimal COMPANY_MIN = new BigDecimal("1000");
    static final BigDecimal COMPANY_MAX = new BigDecimal("100000");
    static final String ARTICLE = "DL 9/2022, art. 46.º";

    final BigDecimal min;
    final BigDecimal max;

    Offence(int min, int max) {
        this.min = BigDecimal.valueOf(min);
        this.max = BigDecimal.valueOf(max);
    }

    BigDecimal min(boolean company) { return company ? COMPANY_MIN : min; }
    BigDecimal max(boolean company) { return company ? COMPANY_MAX : max; }
}
