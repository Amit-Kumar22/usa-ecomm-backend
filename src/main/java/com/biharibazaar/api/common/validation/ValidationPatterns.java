package com.biharibazaar.api.common.validation;

/**
 * Regular expressions shared by request DTOs ({@code @Pattern}) and domain validation.
 */
public final class ValidationPatterns {

    /** Any E.164 number: {@code +} then 8 to 15 digits, no leading zero. */
    public static final String E164_PHONE = "^\\+[1-9]\\d{7,14}$";

    /** A NANP (US) number in E.164: {@code +1}, area code and exchange not starting with 0 or 1. */
    public static final String US_E164_PHONE = "^\\+1[2-9]\\d{2}[2-9]\\d{6}$";

    /** Two-letter USPS state code, any case (normalised to upper case by the service). */
    public static final String US_STATE_CODE = "^[A-Za-z]{2}$";

    /** ZIP or ZIP+4, with or without the dash. */
    public static final String US_ZIP = "^\\d{5}(-?\\d{4})?$";

    private ValidationPatterns() {
    }
}
