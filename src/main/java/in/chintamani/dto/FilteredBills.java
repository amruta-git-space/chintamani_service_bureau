package in.chintamani.dto;

import java.math.BigDecimal;
import java.util.List;

/** The bills that match a filter, and their combined total. */
public record FilteredBills(List<Bill> bills, BigDecimal total) {

    public boolean includes(String billingReference) {
        return bills.stream().anyMatch(bill -> bill.billingReference().equals(billingReference));
    }
}
