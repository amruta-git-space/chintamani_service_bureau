package in.chintamani.validator;

import in.chintamani.dto.BillingColumn;
import in.chintamani.dto.CellValue;
import in.chintamani.dto.RawBillingSheet;
import in.chintamani.dto.RawRow;
import in.chintamani.dto.ValidationIssue;
import in.chintamani.dto.ValidationResult;
import in.chintamani.dto.ValidationRule;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Applies the line item rules L-01 to L-12 (requirements 7.2) to every data row, collecting all
 * findings. A blank cell (L-01) or an Excel error (L-11) is reported once, and checks that need that
 * cell's value are skipped.
 *
 * <p>The sheet must already have passed the structure rules: the headers and billing dates are
 * relied upon.
 */
@Component
public class BillingLineValidator {

    private static final Pattern REFERENCE = Pattern.compile("\\d{8}-\\d{4}");
    private static final Pattern PHONE = Pattern.compile("\\d{10}");
    private static final Set<String> SEND_BILL_VALUES = Set.of("yes", "no");
    private static final Set<String> SHIFT_VALUES = Set.of("day", "night", "24h");
    private static final DateTimeFormatter REFERENCE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);
    private static final int MAX_DECIMALS = 2;

    private final MessageSource messages;

    public BillingLineValidator(MessageSource messages) {
        this.messages = messages;
    }

    public ValidationResult validate(RawBillingSheet sheet) {
        LocalDate start = sheet.startDate().asDate().orElseThrow();
        LocalDate end = sheet.endDate().asDate().orElseThrow();
        long daysInPeriod = ChronoUnit.DAYS.between(start, end) + 1;  // both dates count

        List<ValidationIssue> issues = new ArrayList<>();
        SerialNumbers serialNumbers = new SerialNumbers();
        for (RawRow row : sheet.rows()) {
            Line line = new Line(sheet, row, issues);
            checkPresentAndReadable(line);
            checkSerialNumber(line, serialNumbers);
            checkReference(line, end);
            checkChoice(line, BillingColumn.SEND_BILL, SEND_BILL_VALUES, ValidationRule.L_06);
            checkChoice(line, BillingColumn.SHIFT, SHIFT_VALUES, ValidationRule.L_07);
            Optional<BigDecimal> day = checkPositiveNumber(line, BillingColumn.DAY, ValidationRule.L_08);
            day.ifPresent(value -> checkWithinPeriod(line, value, daysInPeriod));
            Optional<BigDecimal> rate = checkPositiveNumber(line, BillingColumn.RATE, ValidationRule.L_09);
            checkTotal(line, day, rate);
            checkPhone(line);
        }
        return new ValidationResult(issues);
    }

    /** L-01 and L-11, for every required column. */
    private void checkPresentAndReadable(Line line) {
        for (BillingColumn column : BillingColumn.values()) {
            CellValue cell = line.cell(column);
            if (cell.isBlank()) {
                report(line, ValidationRule.L_01, null, column, column.header());
            } else if (cell.isError()) {
                report(line, ValidationRule.L_11, null, column, cell.asText());
            }
        }
    }

    /** L-02: a positive whole number, not used on an earlier row. L-03: the previous number plus 1. */
    private void checkSerialNumber(Line line, SerialNumbers serialNumbers) {
        Optional<CellValue> cell = line.value(BillingColumn.SR_NO);
        Optional<BigDecimal> number = cell.flatMap(CellValue::asNumber)
                .filter(n -> n.signum() > 0 && decimalsOf(n) == 0);
        if (number.isEmpty()) {
            cell.ifPresent(c -> report(line, ValidationRule.L_02, "notWhole", BillingColumn.SR_NO, c.asText()));
            serialNumbers.skip();
            return;
        }
        BigDecimal srNo = number.get();
        Integer firstRow = serialNumbers.firstRowOf(srNo, line.excelRow());
        if (firstRow != null) {
            report(line, ValidationRule.L_02, "duplicate", BillingColumn.SR_NO, plain(srNo), firstRow);
        } else if (srNo.compareTo(serialNumbers.expected()) != 0) {
            report(line, ValidationRule.L_03, null, BillingColumn.SR_NO, plain(serialNumbers.expected()), plain(srNo));
        }
        serialNumbers.follow(srNo);
    }

    /** L-04 and L-05. */
    private void checkReference(Line line, LocalDate end) {
        Optional<CellValue> cell = line.value(BillingColumn.BILLING_REFERENCE);
        if (cell.isEmpty()) {
            return;
        }
        if (line.billingReference() == null) {
            report(line, ValidationRule.L_04, null, BillingColumn.BILLING_REFERENCE, cell.get().asText());
            return;
        }
        String datePart = line.billingReference().substring(0, 8);
        if (!datePart.equals(end.format(REFERENCE_DATE))) {
            report(line, ValidationRule.L_05, null, BillingColumn.BILLING_REFERENCE, datePart, end.format(DISPLAY_DATE));
        }
    }

    /** L-06 and L-07: one of a fixed set of words, ignoring case. */
    private void checkChoice(Line line, BillingColumn column, Set<String> allowed, ValidationRule rule) {
        line.value(column)
                .filter(cell -> !allowed.contains(cell.asText().toLowerCase(Locale.ROOT)))
                .ifPresent(cell -> report(line, rule, null, column, cell.asText()));
    }

    /**
     * L-08 and L-09: a number above 0 with at most 2 decimals.
     *
     * @return the number, whenever the cell holds one, even if it breaks the rule
     */
    private Optional<BigDecimal> checkPositiveNumber(Line line, BillingColumn column, ValidationRule rule) {
        Optional<CellValue> cell = line.value(column);
        Optional<BigDecimal> number = cell.flatMap(CellValue::asNumber);
        if (number.isEmpty()) {
            cell.ifPresent(c -> report(line, rule, "notNumber", column, c.asText()));
        } else if (number.get().signum() <= 0) {
            report(line, rule, "notPositive", column, plain(number.get()));
        } else if (decimalsOf(number.get()) > MAX_DECIMALS) {
            report(line, rule, "decimals", column, plain(number.get()));
        }
        return number;
    }

    /** L-08: no line can cover more days than the billing period has. */
    private void checkWithinPeriod(Line line, BigDecimal day, long daysInPeriod) {
        if (day.compareTo(BigDecimal.valueOf(daysInPeriod)) > 0) {
            report(line, ValidationRule.L_08, "tooMany", BillingColumn.DAY, plain(day), daysInPeriod);
        }
    }

    /** L-10: Total Amount equals Day × Rate, compared at 2 decimals. */
    private void checkTotal(Line line, Optional<BigDecimal> day, Optional<BigDecimal> rate) {
        Optional<CellValue> cell = line.value(BillingColumn.TOTAL_AMOUNT);
        if (cell.isEmpty()) {
            return;
        }
        Optional<BigDecimal> total = cell.get().asNumber();
        if (total.isEmpty()) {
            report(line, ValidationRule.L_10, "notNumber", BillingColumn.TOTAL_AMOUNT, cell.get().asText());
        } else if (day.isPresent() && rate.isPresent()) {
            BigDecimal calculated = money(day.get().multiply(rate.get()));
            if (money(total.get()).compareTo(calculated) != 0) {
                report(line, ValidationRule.L_10, "mismatch", BillingColumn.TOTAL_AMOUNT,
                        plain(total.get()), plain(calculated));
            }
        }
    }

    /** L-12: checked on the untrimmed text, because spaces are not allowed anywhere. */
    private void checkPhone(Line line) {
        line.value(BillingColumn.CLIENT_PHONE).ifPresent(cell -> {
            String phone = cell.type() == CellValue.Type.TEXT ? cell.text() : cell.asText();
            if (!PHONE.matcher(phone).matches()) {
                report(line, ValidationRule.L_12, null, BillingColumn.CLIENT_PHONE, phone);
            }
        });
    }

    private void report(Line line, ValidationRule rule, String variant, BillingColumn column, Object... args) {
        line.issues().add(ValidationIssue.of(messages, rule, variant, line.excelRow(),
                line.sheet().columnLetter(column), line.billingReference(), args));
    }

    private static int decimalsOf(BigDecimal number) {
        return Math.max(0, number.stripTrailingZeros().scale());
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(MAX_DECIMALS, RoundingMode.HALF_UP);
    }

    private static String plain(BigDecimal number) {
        return number.stripTrailingZeros().toPlainString();
    }

    /** The row being checked, and where its findings go. */
    private record Line(RawBillingSheet sheet, RawRow row, List<ValidationIssue> issues) {

        int excelRow() {
            return row.excelRow();
        }

        CellValue cell(BillingColumn column) {
            return sheet.cell(row, column);
        }

        /** The cell, only if it has a value that can be checked (not blank, not an Excel error). */
        Optional<CellValue> value(BillingColumn column) {
            return Optional.of(cell(column)).filter(c -> !c.isBlank() && !c.isError());
        }

        /** The row's Billing Reference if it is usable for grouping (passes L-04), otherwise null. */
        String billingReference() {
            String text = cell(BillingColumn.BILLING_REFERENCE).asText();
            return REFERENCE.matcher(text).matches() ? text : null;
        }
    }

    /** What the Sr. No rules need to remember from earlier rows. */
    private static final class SerialNumbers {

        private final Map<BigDecimal, Integer> firstRows = new HashMap<>();
        private BigDecimal expected = BigDecimal.ONE;

        BigDecimal expected() {
            return expected;
        }

        /** The earlier row that used this number, or null (and remembers this row) if it is new. */
        Integer firstRowOf(BigDecimal srNo, int excelRow) {
            return firstRows.putIfAbsent(srNo.stripTrailingZeros(), excelRow);
        }

        void follow(BigDecimal srNo) {
            expected = srNo.add(BigDecimal.ONE);
        }

        /** A row without a usable number still takes up one place in the sequence. */
        void skip() {
            expected = expected.add(BigDecimal.ONE);
        }
    }
}
