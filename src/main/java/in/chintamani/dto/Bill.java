package in.chintamani.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * All line items sharing one Billing Reference.
 *
 * @param clientName  taken from the first line that has one
 * @param clientPhone taken from the first line that has one
 * @param sendBill    taken from the first line that has one, as written on the sheet
 * @param invalid     true if any ERROR applies to the bill or one of its lines
 * @param lines       in sheet order
 * @param total       sum of the line totals that could be calculated
 */
public record Bill(String billingReference, String clientName, String clientPhone, String sendBill,
                   boolean invalid, List<BillLineItem> lines, BigDecimal total) {

    public Bill {
        lines = List.copyOf(lines);
    }
}
