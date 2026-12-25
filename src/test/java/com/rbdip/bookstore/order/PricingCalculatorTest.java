package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.order.PricingCalculator.LineItem;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PricingCalculatorTest {

    private final PricingCalculator calculator = new PricingCalculator();

    @ParameterizedTest
    @CsvSource({
        "10.00, 10, regular, , 100.00",
        "10.00, 11, regular, , 104.50",
        "1000.00, 1, regular, , 1000.00",
        "1000.01, 1, regular, , 980.01",
        "100.00, 1, vip, SAVE10, 80.00",
        "100.00, 1, wholesale, SAVE20PERCENT, 68.00",
        "7.00, 1, regular, SAVE10, 0.00",
        "-10.00, 1, regular, , 0.00",
        "10.00, -1, regular, , 0.00",
        "10.00, 0, regular, , 0.00",
        "10.00, 1, regular, SAVE10, 0.00",
        "10.00, 1, unknown, UNKNOWN, 10.00",
        "10.00, 1, , , 10.00",
        "11.05, 1, vip, , 9.95",
        "1010.00, 1, regular, SAVE10, 1000.00",
        "1010.01, 1, regular, SAVE10, 980.01",
        "1250.00, 1, regular, SAVE20PERCENT, 1000.00"
    })
    void appliesDiscountsInOrder(
            BigDecimal price, int quantity, String customerType, String couponCode, BigDecimal expected) {
        BigDecimal total = calculator.calculateOrderTotal(
                List.of(new LineItem(price, quantity)), customerType, couponCode);

        assertThat(total).isEqualTo(expected);
    }

    @Test
    void roundsOnlyAfterAddingAllDiscountedLines() {
        LineItem item = new LineItem(new BigDecimal("0.01"), 11);

        BigDecimal total = calculator.calculateOrderTotal(List.of(item, item), "regular", null);

        assertThat(total).isEqualTo(new BigDecimal("0.21"));
    }

    @Test
    void returnsZeroForAnEmptyOrderEvenWithAFixedDiscount() {
        BigDecimal total = calculator.calculateOrderTotal(List.of(), "regular", "SAVE10");

        assertThat(total).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void appliesVolumeDiscountOnlyToQualifyingLinesBeforeOtherDiscounts() {
        List<LineItem> items = List.of(
                new LineItem(new BigDecimal("100.00"), 11),
                new LineItem(new BigDecimal("100.00"), 1));

        BigDecimal total = calculator.calculateOrderTotal(items, "vip", "SAVE10");

        assertThat(total).isEqualTo(new BigDecimal("1000.09"));
    }
}
