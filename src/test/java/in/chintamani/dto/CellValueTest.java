package in.chintamani.dto;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CellValueTest {

    @Test
    void asNumberAcceptsNumericCellsAndPlainNumberText() {
        assertThat(CellValue.number(new BigDecimal("15")).asNumber()).contains(new BigDecimal("15"));
        assertThat(CellValue.text(" 700.50 ").asNumber()).contains(new BigDecimal("700.50"));
        assertThat(CellValue.text("-2").asNumber()).contains(new BigDecimal("-2"));
    }

    @Test
    void asNumberRejectsEverythingElse() {
        assertThat(CellValue.text("1,000").asNumber()).isEmpty();
        assertThat(CellValue.text("15 days").asNumber()).isEmpty();
        assertThat(CellValue.text("1e3").asNumber()).isEmpty();
        assertThat(CellValue.text("15.").asNumber()).isEmpty();
        assertThat(CellValue.blank().asNumber()).isEmpty();
        assertThat(CellValue.error("#REF!").asNumber()).isEmpty();
    }

    @Test
    void asTextGivesTrimmedPlainContent() {
        assertThat(CellValue.number(new BigDecimal("9.812345678E+9")).asText()).isEqualTo("9812345678");
        assertThat(CellValue.text("  Day ").asText()).isEqualTo("Day");
        assertThat(CellValue.date(LocalDate.of(2026, 7, 15)).asText()).isEqualTo("15-Jul-2026");
        assertThat(CellValue.error("#REF!").asText()).isEqualTo("#REF!");
        assertThat(CellValue.blank().asText()).isEmpty();
    }
}
