package com.biharibazaar.api.common.money;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Nested
    class Creation {

        @Test
        void ofMajorConvertsToMinorUnitsUsingCurrencyFractionDigits() {
            assertThat(Money.ofMajor(new BigDecimal("12.99"), "USD").amountMinor()).isEqualTo(1299);
            assertThat(Money.ofMajor(new BigDecimal("250"), "INR").amountMinor()).isEqualTo(25000);
            assertThat(Money.ofMajor(new BigDecimal("500"), "JPY").amountMinor()).isEqualTo(500);
        }

        @Test
        void ofMajorAcceptsTrailingZerosBeyondPrecision() {
            assertThat(Money.ofMajor(new BigDecimal("1.5000"), "USD").amountMinor()).isEqualTo(150);
        }

        @Test
        void ofMajorRejectsTooManyDecimalPlaces() {
            assertThatThrownBy(() -> Money.ofMajor(new BigDecimal("1.999"), "USD"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("more than 2 decimal places");
        }

        @Test
        void rejectsUnknownCurrency() {
            assertThatThrownBy(() -> Money.ofMinor(100, "XYZ"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("XYZ");
        }

        @Test
        void rejectsNullCurrency() {
            assertThatThrownBy(() -> Money.ofMinor(100, null)).isInstanceOf(NullPointerException.class);
        }

        @Test
        void zeroIsZero() {
            Money zero = Money.zero("USD");
            assertThat(zero.isZero()).isTrue();
            assertThat(zero.isPositive()).isFalse();
            assertThat(zero.isNegative()).isFalse();
        }

        @Test
        void toMajorUsesCurrencyScale() {
            assertThat(Money.ofMinor(1299, "USD").toMajor()).isEqualByComparingTo("12.99");
            assertThat(Money.ofMinor(1299, "USD").toMajor().scale()).isEqualTo(2);
            assertThat(Money.ofMinor(7, "USD")).hasToString("0.07 USD");
        }
    }

    @Nested
    class Arithmetic {

        private final Money tenDollars = Money.ofMinor(1000, "USD");
        private final Money threeFifty = Money.ofMinor(350, "USD");

        @Test
        void plusAndMinus() {
            assertThat(tenDollars.plus(threeFifty)).isEqualTo(Money.ofMinor(1350, "USD"));
            assertThat(threeFifty.minus(tenDollars)).isEqualTo(Money.ofMinor(-650, "USD"));
            assertThat(threeFifty.minus(tenDollars).isNegative()).isTrue();
        }

        @Test
        void timesQuantity() {
            assertThat(threeFifty.times(3)).isEqualTo(Money.ofMinor(1050, "USD"));
        }

        @Test
        void negate() {
            assertThat(threeFifty.negate()).isEqualTo(Money.ofMinor(-350, "USD"));
        }

        @Test
        void multiplyRoundsWithGivenMode() {
            Money price = Money.ofMinor(999, "USD");
            BigDecimal fifteenPercent = new BigDecimal("0.15");
            assertThat(price.multiply(fifteenPercent, RoundingMode.HALF_EVEN)).isEqualTo(Money.ofMinor(150, "USD"));
            assertThat(price.multiply(fifteenPercent, RoundingMode.DOWN)).isEqualTo(Money.ofMinor(149, "USD"));
        }

        @Test
        void additionOverflowIsDetected() {
            Money max = Money.ofMinor(Long.MAX_VALUE, "USD");
            assertThatThrownBy(() -> max.plus(Money.ofMinor(1, "USD"))).isInstanceOf(ArithmeticException.class);
        }

        @Test
        void multiplicationOverflowIsDetected() {
            Money large = Money.ofMinor(Long.MAX_VALUE / 2 + 1, "USD");
            assertThatThrownBy(() -> large.times(2)).isInstanceOf(ArithmeticException.class);
        }

        @Test
        void mixingCurrenciesIsRejected() {
            Money rupees = Money.ofMinor(1000, "INR");
            assertThatThrownBy(() -> tenDollars.plus(rupees)).isInstanceOf(CurrencyMismatchException.class);
            assertThatThrownBy(() -> tenDollars.minus(rupees)).isInstanceOf(CurrencyMismatchException.class);
            assertThatThrownBy(() -> tenDollars.compareTo(rupees)).isInstanceOf(CurrencyMismatchException.class);
        }
    }

    @Nested
    class Conversion {

        @Test
        void convertsInrToUsdWithRounding() {
            Money cost = Money.ofMajor(new BigDecimal("250.00"), "INR");
            Money usd = cost.convert("USD", new BigDecimal("0.01198"), RoundingMode.HALF_UP);
            assertThat(usd).isEqualTo(Money.ofMinor(300, "USD"));
        }

        @Test
        void rejectsNonPositiveRate() {
            Money cost = Money.ofMinor(100, "INR");
            assertThatThrownBy(() -> cost.convert("USD", BigDecimal.ZERO, RoundingMode.HALF_UP))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class Comparison {

        @Test
        void comparesWithinCurrency() {
            Money small = Money.ofMinor(100, "USD");
            Money big = Money.ofMinor(200, "USD");
            assertThat(big.isGreaterThan(small)).isTrue();
            assertThat(small.isLessThan(big)).isTrue();
            assertThat(small.compareTo(Money.ofMinor(100, "USD"))).isZero();
        }

        @Test
        void equalityDependsOnAmountAndCurrency() {
            assertThat(Money.ofMinor(100, "USD"))
                    .isEqualTo(Money.ofMinor(100, "USD"))
                    .hasSameHashCodeAs(Money.ofMinor(100, "USD"))
                    .isNotEqualTo(Money.ofMinor(100, "INR"))
                    .isNotEqualTo(Money.ofMinor(101, "USD"));
        }
    }
}
