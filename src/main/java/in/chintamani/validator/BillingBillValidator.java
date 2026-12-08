package in.chintamani.validator;

import in.chintamani.dto.Bill;
import in.chintamani.dto.BillLineItem;
import in.chintamani.dto.BillingColumn;
import in.chintamani.dto.CellValue;
import in.chintamani.dto.RawBillingSheet;
import in.chintamani.dto.RawRow;
import in.chintamani.dto.ValidationIssue;
import in.chintamani.dto.ValidationResult;
import in.chintamani.dto.ValidationRule;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Applies the bill level rules B-01 to B-06 (requirements 7.3). Blank and Excel error cells are left to
 * the line item rules and are not compared here.
 */
@Component
public class BillingBillValidator {

    private final MessageSource messages;

    public BillingBillValidator(MessageSource messages) {
        this.messages = messages;
    }

    /**
     * @param bills grouped bills, ordered by Billing Reference
     * @param rows  the sheet rows of each bill, by Billing Reference, in sheet order
     */
    public ValidationResult validate(RawBillingSheet sheet, List<Bill> bills, Map<String, List<RawRow>> rows) {
        List<ValidationIssue> issues = new ArrayList<>();
        Map<String, String> firstBillOfClient = new HashMap<>();
        for (Bill bill : bills) {
            List<RawRow> billRows = rows.get(bill.billingReference());
            checkSame(issues, sheet, bill, billRows, BillingColumn.CLIENT_NAME, ValidationRule.B_01);
            checkSame(issues, sheet, bill, billRows, BillingColumn.CLIENT_PHONE, ValidationRule.B_02);
            checkSame(issues, sheet, bill, billRows, BillingColumn.SEND_BILL, ValidationRule.B_03);
            checkConsecutive(issues, sheet, bill, billRows);
            checkTotal(issues, sheet, bill);
            checkRepeatedClient(issues, sheet, bill, firstBillOfClient);
        }
        return new ValidationResult(issues);
    }

    /** B-01 to B-03: one value across the bill. Points at the first row that differs. */
    private void checkSame(List<ValidationIssue> issues, RawBillingSheet sheet, Bill bill, List<RawRow> rows,
                           BillingColumn column, ValidationRule rule) {
        String first = null;
        for (RawRow row : rows) {
            CellValue cell = sheet.cell(row, column);
            if (cell.isBlank() || cell.isError()) {
                continue;
            }
            String value = cell.asText();
            if (first == null) {
                first = value;
                continue;
            }
            // Send Bill is Yes/No in any case (L-06); names and phones must be identical.
            boolean same = column == BillingColumn.SEND_BILL ? value.equalsIgnoreCase(first) : value.equals(first);
            if (!same) {
                report(issues, sheet, bill, rule, row.excelRow(), column, rowList(rows), first);
                return;
            }
        }
    }

    /** B-04. Points at the first row that does not follow the one before. */
    private void checkConsecutive(List<ValidationIssue> issues, RawBillingSheet sheet, Bill bill,
                                  List<RawRow> rows) {
        for (int i = 1; i < rows.size(); i++) {
            if (rows.get(i).excelRow() != rows.get(i - 1).excelRow() + 1) {
                report(issues, sheet, bill, ValidationRule.B_04, rows.get(i).excelRow(),
                        BillingColumn.BILLING_REFERENCE, rowList(rows));
                return;
            }
        }
    }

    /** B-05. Skipped when a Day or Rate is missing or not above 0: that line already invalidates the bill. */
    private void checkTotal(List<ValidationIssue> issues, RawBillingSheet sheet, Bill bill) {
        boolean usable = bill.lines().stream().allMatch(this::hasPositiveDaysAndRate);
        if (usable && bill.total().signum() <= 0) {
            report(issues, sheet, bill, ValidationRule.B_05, bill.lines().getFirst().excelRow(),
                    BillingColumn.TOTAL_AMOUNT);
        }
    }

    private boolean hasPositiveDaysAndRate(BillLineItem line) {
        return line.days() != null && line.days().signum() > 0
                && line.rate() != null && line.rate().signum() > 0;
    }

    /** B-06: same name and phone, ignoring case. Reported on the later bill. */
    private void checkRepeatedClient(List<ValidationIssue> issues, RawBillingSheet sheet, Bill bill,
                                     Map<String, String> firstBillOfClient) {
        if (bill.clientName().isEmpty() || bill.clientPhone().isEmpty()) {
            return;
        }
        String client = (bill.clientName() + "\n" + bill.clientPhone()).toLowerCase(Locale.ROOT);
        String earlier = firstBillOfClient.putIfAbsent(client, bill.billingReference());
        if (earlier != null) {
            report(issues, sheet, bill, ValidationRule.B_06, bill.lines().getFirst().excelRow(),
                    BillingColumn.CLIENT_NAME, bill.clientName(), earlier);
        }
    }

    private String rowList(List<RawRow> rows) {
        return rows.stream().map(row -> String.valueOf(row.excelRow())).collect(Collectors.joining(", "));
    }

    private void report(List<ValidationIssue> issues, RawBillingSheet sheet, Bill bill, ValidationRule rule,
                        int row, BillingColumn column, Object... args) {
        issues.add(ValidationIssue.of(messages, rule, null, row, sheet.columnLetter(column),
                bill.billingReference(), args));
    }
}
