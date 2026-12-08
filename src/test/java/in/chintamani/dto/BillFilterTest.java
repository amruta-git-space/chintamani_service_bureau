package in.chintamani.dto;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BillFilterTest {

    private static Bill bill(String reference, String client, String sendBill, boolean invalid) {
        return new Bill(reference, client, "9800000000", sendBill, invalid, List.of(), new BigDecimal("100.00"));
    }

    private final List<Bill> bills = List.of(
            bill("1", "Asha Rao", "Yes", false),
            bill("2", "Vikram Rao", "NO", false),
            bill("3", "Meera", "", true));

    private List<String> references(String sendBill, String status, String client) {
        return new BillFilter(sendBill, status, client).apply(bills).bills().stream()
                .map(Bill::billingReference).toList();
    }

    @Test
    void noFilterOrAnUnknownValueListsEverything() {
        assertThat(references(null, null, null)).containsExactly("1", "2", "3");
        assertThat(references("maybe", "other", "   ")).containsExactly("1", "2", "3");
        assertThat(new BillFilter("maybe", "", " ").active()).isFalse();
    }

    @Test
    void eachFilterAndTheirCombination() {
        assertThat(references("yes", null, null)).containsExactly("1");
        assertThat(references("no", null, null)).containsExactly("2");
        assertThat(references(null, "invalid", null)).containsExactly("3");
        assertThat(references(null, "valid", null)).containsExactly("1", "2");
        assertThat(references(null, null, "rao")).containsExactly("1", "2");
        assertThat(references("no", "valid", "RAO")).containsExactly("2");
    }

    @Test
    void totalCoversOnlyTheMatchingBills() {
        assertThat(new BillFilter(null, "valid", null).apply(bills).total()).isEqualByComparingTo("200");
    }
}
