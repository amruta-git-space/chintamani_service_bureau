package in.chintamani.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * One line of a bill. Days, rate and line total are null when the sheet does not hold a usable number,
 * which only happens on an INVALID bill.
 */
public record BillLineItem(int excelRow, String helperName, String shift,
                           BigDecimal days, BigDecimal rate, BigDecimal lineTotal) {

    /** An amount rounded to 2 decimals, half-up (FR-6). */
    public static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    /** Day × Rate as money. */
    public static BigDecimal total(BigDecimal days, BigDecimal rate) {
        return money(days.multiply(rate));
    }
}
