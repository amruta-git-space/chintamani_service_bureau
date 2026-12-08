package in.chintamani.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * The bills of one billing sheet.
 *
 * @param bills         ordered by Billing Reference
 * @param result        all line item and bill findings
 * @param lineItemCount every data row on the sheet, including rows left out of all bills
 * @param grandTotal    total of the valid bills
 * @param invalidTotal  total of the INVALID bills
 */
public record BillingSummary(List<Bill> bills, ValidationResult result, int lineItemCount,
                             BigDecimal grandTotal, BigDecimal invalidTotal) {

    public BillingSummary {
        bills = List.copyOf(bills);
    }

    public long validBillCount() {
        return bills.stream().filter(bill -> !bill.invalid()).count();
    }

    public long invalidBillCount() {
        return bills.stream().filter(Bill::invalid).count();
    }
}
