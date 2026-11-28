package com.biharibazaar.api.procurement.domain;

/**
 * Supplier payout account. Persisted only as AES-GCM ciphertext (see {@link BankDetailsConverter}).
 */
public record BankDetails(String accountHolderName, String bankName, String accountNumber, String ifsc, String branch) {

    /**
     * Account number with all but the last four digits hidden, for display.
     */
    public String maskedAccountNumber() {
        if (accountNumber == null || accountNumber.length() <= 4) {
            return accountNumber == null ? null : "****";
        }
        return "*".repeat(accountNumber.length() - 4) + accountNumber.substring(accountNumber.length() - 4);
    }

    @Override
    public String toString() {
        return "BankDetails[holder=" + accountHolderName + ", ifsc=" + ifsc + ", account=" + maskedAccountNumber() + "]";
    }
}
