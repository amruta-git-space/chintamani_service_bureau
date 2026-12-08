package in.chintamani.validator;

import in.chintamani.TestMessages;
import in.chintamani.dto.BillingColumn;
import in.chintamani.dto.CellValue;
import in.chintamani.dto.RawBillingSheet;
import in.chintamani.dto.RawRow;
import in.chintamani.dto.ValidationIssue;
import in.chintamani.dto.ValidationRule;
import in.chintamani.service.BillingSheetReader;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class BillingLineValidatorTest {

    private static final String REF = "20260730-0001";

    private final BillingLineValidator validator = new BillingLineValidator(TestMessages.source());

    private static CellValue text(String value) {
        return CellValue.text(value);
    }

    private static CellValue num(String value) {
        return CellValue.number(new BigDecimal(value));
    }

    /** A row that passes every rule. */
    private static Map<BillingColumn, CellValue> line(int srNo) {
        Map<BillingColumn, CellValue> cells = new EnumMap<>(BillingColumn.class);
        cells.put(BillingColumn.SR_NO, num(String.valueOf(srNo)));
        cells.put(BillingColumn.BILLING_REFERENCE, text(REF));
        cells.put(BillingColumn.CLIENT_NAME, text("Test Client"));
        cells.put(BillingColumn.CLIENT_PHONE, text("9800000000"));
        cells.put(BillingColumn.SEND_BILL, text("Yes"));
        cells.put(BillingColumn.HELPER_NAME, text("Test Helper"));
        cells.put(BillingColumn.SHIFT, text("Night"));
        cells.put(BillingColumn.DAY, num("15"));
        cells.put(BillingColumn.RATE, num("700"));
        cells.put(BillingColumn.TOTAL_AMOUNT, num("10500"));
        return cells;
    }

    private static Map<BillingColumn, CellValue> lineWith(BillingColumn column, CellValue value) {
        Map<BillingColumn, CellValue> cells = line(1);
        cells.put(column, value);
        return cells;
    }

    /** A sheet for 15-Jul-2026 to 30-Jul-2026 (16 days) with the rows starting on Excel row 7. */
    @SafeVarargs
    private List<ValidationIssue> validate(Map<BillingColumn, CellValue>... lines) {
        List<CellValue> headers = Arrays.stream(BillingColumn.values()).map(c -> text(c.header())).toList();
        List<RawRow> rows = new ArrayList<>();
        for (Map<BillingColumn, CellValue> cells : lines) {
            rows.add(new RawRow(7 + rows.size(),
                    Arrays.stream(BillingColumn.values()).map(cells::get).toList()));
        }
        return validator.validate(new RawBillingSheet("Jul 15-30", false,
                text("Billing Start Date"), CellValue.date(LocalDate.of(2026, 7, 15)),
                text("Billing End Date"), CellValue.date(LocalDate.of(2026, 7, 30)),
                headers, rows)).issues();
    }

    private void assertSingle(BillingColumn column, CellValue value, ValidationRule rule, String message) {
        List<ValidationIssue> issues = validate(lineWith(column, value));

        assertThat(issues).extracting(ValidationIssue::rule, ValidationIssue::message)
                .containsExactly(tuple(rule, message));
    }

    private void assertAccepted(BillingColumn column, CellValue value) {
        assertThat(validate(lineWith(column, value))).as(column + " " + value).isEmpty();
    }

    @Test
    void validLinesHaveNoIssues() {
        assertThat(validate(line(1), line(2))).isEmpty();
    }

    @Test
    void l01EveryRequiredColumnIsReportedOnceWhenBlank() {
        for (BillingColumn column : BillingColumn.values()) {
            List<ValidationIssue> issues = validate(lineWith(column, CellValue.blank()));

            assertThat(issues).as(column.header()).extracting(ValidationIssue::rule, ValidationIssue::message)
                    .containsExactly(tuple(ValidationRule.L_01, column.header() + " is missing."));
        }
    }

    @Test
    void l11EveryExcelErrorIsReportedOnce() {
        for (BillingColumn column : BillingColumn.values()) {
            List<ValidationIssue> issues = validate(lineWith(column, CellValue.error("#REF!")));

            assertThat(issues).as(column.header()).extracting(ValidationIssue::rule)
                    .containsExactly(ValidationRule.L_11);
        }
    }

    @Test
    void issueCarriesRowColumnAndBillingReference() {
        ValidationIssue issue = validate(line(1), lineWith(BillingColumn.SHIFT, text("Evening"))).stream()
                .filter(i -> i.rule() == ValidationRule.L_07).findFirst().orElseThrow();

        assertThat(issue.row()).isEqualTo(8);
        assertThat(issue.column()).isEqualTo("G");
        assertThat(issue.billingReference()).isEqualTo(REF);
        assertThat(issue.location()).isEqualTo("Cell G8");
    }

    @Test
    void l02SrNoMustBeAPositiveWholeNumber() {
        for (String bad : List.of("0", "-1", "1.5")) {
            assertSingle(BillingColumn.SR_NO, num(bad), ValidationRule.L_02,
                    "Sr. No must be a whole number greater than 0. Found: '" + bad + "'.");
        }
        assertSingle(BillingColumn.SR_NO, text("one"), ValidationRule.L_02,
                "Sr. No must be a whole number greater than 0. Found: 'one'.");
        assertAccepted(BillingColumn.SR_NO, text("1"));
    }

    @Test
    void l02OnlyTheLaterDuplicateIsFlagged() {
        List<ValidationIssue> issues = validate(line(1), line(2), line(2), line(3));

        assertThat(issues).extracting(ValidationIssue::rule, ValidationIssue::row, ValidationIssue::message)
                .containsExactly(tuple(ValidationRule.L_02, 9, "Sr. No 2 is already used on row 8."));
    }

    @Test
    void l03ComparesWithThePreviousNumberSoAGapWarnsOnce() {
        List<ValidationIssue> issues = validate(line(1), line(2), line(4), line(5));

        assertThat(issues).extracting(ValidationIssue::rule, ValidationIssue::row, ValidationIssue::message)
                .containsExactly(tuple(ValidationRule.L_03, 9, "Sr. No should be 3 here but it is 4."));
    }

    @Test
    void l03FirstRowShouldBeOne() {
        assertThat(validate(line(2))).extracting(ValidationIssue::message)
                .containsExactly("Sr. No should be 1 here but it is 2.");
    }

    @Test
    void l03ABlankSrNoDoesNotCauseAFurtherWarning() {
        Map<BillingColumn, CellValue> blank = line(2);
        blank.put(BillingColumn.SR_NO, CellValue.blank());

        assertThat(validate(line(1), blank, line(3))).extracting(ValidationIssue::rule)
                .containsExactly(ValidationRule.L_01);
    }

    @Test
    void l04BadReferenceIsReportedWithoutABillingReference() {
        for (String bad : List.of("2026730-0001", "20260730-001", "20260730 0001", "ABC")) {
            List<ValidationIssue> issues = validate(lineWith(BillingColumn.BILLING_REFERENCE, text(bad)));

            assertThat(issues).as(bad).extracting(ValidationIssue::rule, ValidationIssue::billingReference)
                    .containsExactly(tuple(ValidationRule.L_04, null));
        }
        assertAccepted(BillingColumn.BILLING_REFERENCE, text("  " + REF + " "));
    }

    @Test
    void l05WarnsWhenTheDatePartIsNotTheEndDate() {
        assertSingle(BillingColumn.BILLING_REFERENCE, text("20260715-0001"), ValidationRule.L_05,
                "The date part of the Billing Reference (20260715) does not match the Billing End Date (30-Jul-2026).");
    }

    @Test
    void l06SendBillIsYesOrNoIgnoringCase() {
        assertAccepted(BillingColumn.SEND_BILL, text("no"));
        assertAccepted(BillingColumn.SEND_BILL, text(" YES "));
        assertSingle(BillingColumn.SEND_BILL, text("Y"), ValidationRule.L_06, "Send Bill must be Yes or No. Found: 'Y'.");
    }

    @Test
    void l07ShiftIsOneOfThreeValuesIgnoringCase() {
        assertAccepted(BillingColumn.SHIFT, text("day"));
        assertAccepted(BillingColumn.SHIFT, text("24H"));
        assertSingle(BillingColumn.SHIFT, text("Evening"), ValidationRule.L_07,
                "Shift must be Day, Night or 24h. Found: 'Evening'.");
    }

    /** Day with a matching total, so that only the Day rules can fail. */
    private List<ValidationIssue> validateDay(String day) {
        Map<BillingColumn, CellValue> cells = lineWith(BillingColumn.DAY, num(day));
        cells.put(BillingColumn.TOTAL_AMOUNT,
                CellValue.number(new BigDecimal(day).multiply(new BigDecimal("700"))));
        return validate(cells);
    }

    @Test
    void l08AllowsHalfDaysAndEveryDayOfThePeriodCountingBothEnds() {
        assertThat(validateDay("0.5")).isEmpty();
        assertThat(validateDay("15.25")).isEmpty();
        assertThat(validateDay("16")).isEmpty();
    }

    @Test
    void l08RejectsDaysOutsideTheRules() {
        assertThat(validateDay("16.5")).extracting(ValidationIssue::message)
                .containsExactly("Day (16.5) cannot be more than 16, the number of days in the billing period.");
        assertThat(validateDay("0")).extracting(ValidationIssue::message)
                .containsExactly("Day must be greater than 0. Found: 0.");
        assertThat(validateDay("1.125")).extracting(ValidationIssue::message)
                .containsExactly("Day can have at most 2 decimal places. Found: 1.125.");
    }

    @Test
    void l08NonNumericDaySkipsTheTotalComparison() {
        assertSingle(BillingColumn.DAY, text("fifteen"), ValidationRule.L_08, "Day must be a number. Found: 'fifteen'.");
    }

    @Test
    void l09RateMustBeAPositiveNumberWithAtMostTwoDecimals() {
        assertSingle(BillingColumn.RATE, text("Rs 700"), ValidationRule.L_09, "Rate must be a number. Found: 'Rs 700'.");
        assertThat(validate(lineWith(BillingColumn.RATE, num("-700")))).extracting(ValidationIssue::rule)
                .containsExactly(ValidationRule.L_09, ValidationRule.L_10);
        assertThat(validate(lineWith(BillingColumn.RATE, num("700.001")))).extracting(ValidationIssue::rule)
                .contains(ValidationRule.L_09);
    }

    @Test
    void l10TotalMustEqualDayTimesRate() {
        assertSingle(BillingColumn.TOTAL_AMOUNT, num("10000"), ValidationRule.L_10,
                "Total Amount is 10000 but Day × Rate = 10500.");
        assertSingle(BillingColumn.TOTAL_AMOUNT, text("ten"), ValidationRule.L_10,
                "Total Amount must be a number. Found: 'ten'.");
        assertAccepted(BillingColumn.TOTAL_AMOUNT, num("10500.00"));
    }

    @Test
    void l10ComparesAtTwoDecimalsRoundingHalfUp() {
        Map<BillingColumn, CellValue> cells = lineWith(BillingColumn.DAY, num("0.5"));
        cells.put(BillingColumn.RATE, num("700.25"));
        cells.put(BillingColumn.TOTAL_AMOUNT, num("350.13"));  // 350.125 rounds up

        assertThat(validate(cells)).isEmpty();
    }

    @Test
    void l12PhoneIsExactlyTenDigits() {
        assertAccepted(BillingColumn.CLIENT_PHONE, num("9800000000"));
        for (String bad : List.of("98xx", "980000000", "98000000000", "+919800000000", "98000 00000", " 9800000000")) {
            assertSingle(BillingColumn.CLIENT_PHONE, text(bad), ValidationRule.L_12,
                    "Client Phone must be exactly 10 digits, with no spaces, hyphens or +91. Found: '" + bad + "'.");
        }
    }

    @Test
    void allProblemsOnARowAreReportedTogether() {
        Map<BillingColumn, CellValue> cells = lineWith(BillingColumn.RATE, CellValue.blank());
        cells.put(BillingColumn.SHIFT, text("Evening"));
        cells.put(BillingColumn.CLIENT_PHONE, text("98xx"));

        assertThat(validate(cells)).extracting(ValidationIssue::rule)
                .containsExactly(ValidationRule.L_01, ValidationRule.L_07, ValidationRule.L_12);
    }

    private List<ValidationIssue> validateFixture(String file, String sheetName) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new File("src/test/resources/" + file), null, true)) {
            return validator.validate(new BillingSheetReader().read(workbook, sheetName)).issues();
        }
    }

    @Test
    void q3WorkbookHasOnlyTheSequenceWarning() throws IOException {
        for (String sheet : List.of("Jul 15-30", "Aug 01-15")) {
            assertThat(validateFixture("Bill_Q3_2026-27.xlsx", sheet)).as(sheet)
                    .extracting(ValidationIssue::rule, ValidationIssue::row)
                    .containsExactly(tuple(ValidationRule.L_03, 9));
        }
    }

    @Test
    void q2WorkbookReportsEveryMaskedPhoneAndTheSequenceGap() throws IOException {
        assertThat(validateFixture("Bill_Q2_2026-27.xlsx", "Jul 15-30"))
                .extracting(ValidationIssue::rule, ValidationIssue::row)
                .containsExactly(
                        tuple(ValidationRule.L_12, 7),
                        tuple(ValidationRule.L_12, 8),
                        tuple(ValidationRule.L_03, 9),
                        tuple(ValidationRule.L_12, 9),
                        tuple(ValidationRule.L_12, 10));
    }
}
