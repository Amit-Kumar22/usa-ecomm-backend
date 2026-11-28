package com.biharibazaar.api.common.money;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Immutable monetary amount held as an integer number of minor units (cents, paise) plus an ISO-4217
 * currency code. All arithmetic is overflow-checked and refuses to mix currencies.
 *
 * <p>Embed it with {@code @Embedded} and rename the columns per use with {@code @AttributeOverride},
 * e.g. {@code unit_price_amount_minor} / {@code unit_price_currency}. Currency conversion
 * (INR purchase cost to USD selling price) is an explicit {@link #convert} call with a caller-supplied
 * rate — never an implicit operation.
 */
@Embeddable
public final class Money implements Comparable<Money> {

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    protected Money() {
        // Required by JPA.
    }

    private Money(long amountMinor, Currency currency) {
        this.amountMinor = amountMinor;
        this.currency = currency.getCurrencyCode();
    }

    public static Money ofMinor(long amountMinor, String currencyCode) {
        return new Money(amountMinor, resolve(currencyCode));
    }

    /**
     * Creates money from a major-unit decimal such as {@code 12.99}. Rejects values with more decimal
     * places than the currency supports instead of silently rounding.
     */
    public static Money ofMajor(BigDecimal amount, String currencyCode) {
        Objects.requireNonNull(amount, "amount must not be null");
        Currency resolved = resolve(currencyCode);
        int fractionDigits = fractionDigits(resolved);
        if (amount.stripTrailingZeros().scale() > fractionDigits) {
            throw new IllegalArgumentException(
                    "Amount " + amount.toPlainString() + " has more than " + fractionDigits
                            + " decimal places for " + resolved.getCurrencyCode());
        }
        return new Money(amount.movePointRight(fractionDigits).longValueExact(), resolved);
    }

    public static Money zero(String currencyCode) {
        return new Money(0L, resolve(currencyCode));
    }

    public long amountMinor() {
        return amountMinor;
    }

    public String currency() {
        return currency;
    }

    public BigDecimal toMajor() {
        return BigDecimal.valueOf(amountMinor, fractionDigits(Currency.getInstance(currency)));
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(amountMinor, other.amountMinor), Currency.getInstance(currency));
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(amountMinor, other.amountMinor), Currency.getInstance(currency));
    }

    public Money times(long quantity) {
        return new Money(Math.multiplyExact(amountMinor, quantity), Currency.getInstance(currency));
    }

    /**
     * Multiplies by an arbitrary factor (discount ratio, tax rate) and rounds back to whole minor units.
     */
    public Money multiply(BigDecimal factor, RoundingMode roundingMode) {
        Objects.requireNonNull(factor, "factor must not be null");
        Objects.requireNonNull(roundingMode, "roundingMode must not be null");
        BigDecimal result = BigDecimal.valueOf(amountMinor).multiply(factor).setScale(0, roundingMode);
        return new Money(result.longValueExact(), Currency.getInstance(currency));
    }

    /**
     * Converts to another currency using {@code rate} = units of target currency per one unit of this
     * currency (major units), e.g. 0.012 USD per 1 INR.
     */
    public Money convert(String targetCurrencyCode, BigDecimal rate, RoundingMode roundingMode) {
        Objects.requireNonNull(rate, "rate must not be null");
        Objects.requireNonNull(roundingMode, "roundingMode must not be null");
        if (rate.signum() <= 0) {
            throw new IllegalArgumentException("Exchange rate must be positive");
        }
        Currency target = resolve(targetCurrencyCode);
        BigDecimal targetMajor = toMajor().multiply(rate);
        BigDecimal targetMinor = targetMajor.movePointRight(fractionDigits(target)).setScale(0, roundingMode);
        return new Money(targetMinor.longValueExact(), target);
    }

    public Money negate() {
        return new Money(Math.negateExact(amountMinor), Currency.getInstance(currency));
    }

    public boolean isZero() {
        return amountMinor == 0L;
    }

    public boolean isPositive() {
        return amountMinor > 0L;
    }

    public boolean isNegative() {
        return amountMinor < 0L;
    }

    public boolean isGreaterThan(Money other) {
        return compareTo(other) > 0;
    }

    public boolean isLessThan(Money other) {
        return compareTo(other) < 0;
    }

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return Long.compare(amountMinor, other.amountMinor);
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other must not be null");
        if (!currency.equals(other.currency)) {
            throw new CurrencyMismatchException(currency, other.currency);
        }
    }

    private static Currency resolve(String currencyCode) {
        Objects.requireNonNull(currencyCode, "currencyCode must not be null");
        try {
            return Currency.getInstance(currencyCode);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown ISO-4217 currency code: " + currencyCode, ex);
        }
    }

    private static int fractionDigits(Currency currency) {
        return Math.max(currency.getDefaultFractionDigits(), 0);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Money that)) {
            return false;
        }
        return amountMinor == that.amountMinor && currency.equals(that.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amountMinor, currency);
    }

    @Override
    public String toString() {
        return toMajor().toPlainString() + " " + currency;
    }
}
