package in.chintamani.web;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DisplayFormatsTest {

    private final DisplayFormats formats = new DisplayFormats();

    private String inr(String amount) {
        return formats.inr(new BigDecimal(amount));
    }

    @Test
    void rupeesUseIndianDigitGrouping() {
        assertThat(inr("0")).isEqualTo("₹0.00");
        assertThat(inr("700")).isEqualTo("₹700.00");
        assertThat(inr("8400")).isEqualTo("₹8,400.00");
        assertThat(inr("33900")).isEqualTo("₹33,900.00");
        assertThat(inr("100000")).isEqualTo("₹1,00,000.00");
        assertThat(inr("123456789.5")).isEqualTo("₹12,34,56,789.50");
        assertThat(inr("-100000")).isEqualTo("-₹1,00,000.00");
        assertThat(formats.inr(null)).isEqualTo("—");
    }

    @Test
    void datesTimesAndNumbers() {
        assertThat(formats.date(LocalDate.of(2026, 7, 5))).isEqualTo("05-Jul-2026");
        assertThat(formats.dateTime(Instant.parse("2026-07-30T20:00:00Z"))).isEqualTo("31-Jul-2026 01:30 IST");
        assertThat(formats.number(new BigDecimal("15.50"))).isEqualTo("15.5");
    }
}
