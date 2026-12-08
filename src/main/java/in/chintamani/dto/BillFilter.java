package in.chintamani.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * The filters of the Billing Summary (FR-7). A blank or unrecognised value means "all".
 *
 * @param sendBill "yes" or "no"
 * @param status   "valid" or "invalid"
 * @param client   part of the Client Name, ignoring case
 */
public record BillFilter(String sendBill, String status, String client) {

    public BillFilter {
        sendBill = oneOf(sendBill, "yes", "no");
        status = oneOf(status, "valid", "invalid");
        client = client == null ? "" : client.trim();
    }

    public boolean active() {
        return !sendBill.isEmpty() || !status.isEmpty() || !client.isEmpty();
    }

    public FilteredBills apply(List<Bill> bills) {
        List<Bill> matching = bills.stream().filter(this::matches).toList();
        BigDecimal total = matching.stream()
                .map(Bill::total)
                .reduce(BillLineItem.money(BigDecimal.ZERO), BigDecimal::add);
        return new FilteredBills(matching, total);
    }

    private boolean matches(Bill bill) {
        return (sendBill.isEmpty() || bill.sendBill().equalsIgnoreCase(sendBill))
                && (status.isEmpty() || bill.invalid() == status.equals("invalid"))
                && bill.clientName().toLowerCase(Locale.ROOT).contains(client.toLowerCase(Locale.ROOT));
    }

    private static String oneOf(String value, String first, String second) {
        String normalised = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return normalised.equals(first) || normalised.equals(second) ? normalised : "";
    }
}
