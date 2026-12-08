package in.chintamani.service;

import in.chintamani.dto.Bill;
import in.chintamani.dto.BillLineItem;
import in.chintamani.dto.BillingColumn;
import in.chintamani.dto.BillingSummary;
import in.chintamani.dto.CellValue;
import in.chintamani.dto.RawBillingSheet;
import in.chintamani.dto.RawRow;
import in.chintamani.dto.ValidationResult;
import in.chintamani.validator.BillingBillValidator;
import in.chintamani.validator.BillingLineValidator;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

/**
 * Groups the line items of a sheet into bills (FR-5), validates them (FR-4) and totals them (FR-6).
 * The sheet must already have passed the structure rules.
 */
@Service
public class BillingGroupService {

    private final BillingLineValidator lineValidator;
    private final BillingBillValidator billValidator;

    public BillingGroupService(BillingLineValidator lineValidator, BillingBillValidator billValidator) {
        this.lineValidator = lineValidator;
        this.billValidator = billValidator;
    }

    public BillingSummary summarise(RawBillingSheet sheet) {
        ValidationResult lineResult = lineValidator.validate(sheet);

        Map<String, List<RawRow>> rowsByReference = groupByReference(sheet);
        List<Bill> drafts = rowsByReference.entrySet().stream()
                .map(entry -> toBill(sheet, entry.getKey(), entry.getValue()))
                .toList();
        ValidationResult result = lineResult.plus(billValidator.validate(sheet, drafts, rowsByReference));

        List<Bill> bills = drafts.stream()
                .map(bill -> withStatus(bill, result.invalidatesBill(bill.billingReference())))
                .toList();
        return new BillingSummary(bills, result, sheet.rows().size(),
                sumOfBills(bills, false), sumOfBills(bills, true));
    }

    /** Ordered by Billing Reference; rows without a usable reference belong to no bill. */
    private Map<String, List<RawRow>> groupByReference(RawBillingSheet sheet) {
        Map<String, List<RawRow>> groups = new TreeMap<>();
        for (RawRow row : sheet.rows()) {
            String reference = sheet.billingReference(row);
            if (reference != null) {
                groups.computeIfAbsent(reference, key -> new ArrayList<>()).add(row);
            }
        }
        return groups;
    }

    private Bill toBill(RawBillingSheet sheet, String reference, List<RawRow> rows) {
        List<BillLineItem> lines = rows.stream().map(row -> toLine(sheet, row)).toList();
        BigDecimal total = lines.stream()
                .map(BillLineItem::lineTotal)
                .filter(Objects::nonNull)
                .reduce(zero(), BigDecimal::add);
        return new Bill(reference,
                firstValue(sheet, rows, BillingColumn.CLIENT_NAME),
                firstValue(sheet, rows, BillingColumn.CLIENT_PHONE),
                firstValue(sheet, rows, BillingColumn.SEND_BILL),
                false, lines, total);
    }

    private BillLineItem toLine(RawBillingSheet sheet, RawRow row) {
        BigDecimal days = sheet.cell(row, BillingColumn.DAY).asNumber().orElse(null);
        BigDecimal rate = sheet.cell(row, BillingColumn.RATE).asNumber().orElse(null);
        BigDecimal lineTotal = days == null || rate == null ? null : BillLineItem.total(days, rate);
        return new BillLineItem(row.excelRow(),
                sheet.cell(row, BillingColumn.HELPER_NAME).asText(),
                sheet.cell(row, BillingColumn.SHIFT).asText(),
                days, rate, lineTotal);
    }

    /** The first value in the column that is neither blank nor an Excel error; "" if there is none. */
    private String firstValue(RawBillingSheet sheet, List<RawRow> rows, BillingColumn column) {
        return rows.stream()
                .map(row -> sheet.cell(row, column))
                .filter(cell -> !cell.isBlank() && !cell.isError())
                .map(CellValue::asText)
                .findFirst()
                .orElse("");
    }

    private Bill withStatus(Bill bill, boolean invalid) {
        return new Bill(bill.billingReference(), bill.clientName(), bill.clientPhone(), bill.sendBill(),
                invalid, bill.lines(), bill.total());
    }

    private BigDecimal sumOfBills(List<Bill> bills, boolean invalid) {
        return bills.stream()
                .filter(bill -> bill.invalid() == invalid)
                .map(Bill::total)
                .reduce(zero(), BigDecimal::add);
    }

    private static BigDecimal zero() {
        return BillLineItem.money(BigDecimal.ZERO);
    }
}
