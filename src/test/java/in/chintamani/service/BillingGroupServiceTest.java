package in.chintamani.service;

import in.chintamani.TestMessages;
import in.chintamani.dto.*;
import in.chintamani.validator.BillingBillValidator;
import in.chintamani.validator.BillingLineValidator;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class BillingGroupServiceTest {

    private static final String FIRST = "20260730-0001";
    private static final String SECOND = "20260730-0002";

    private final BillingGroupService service = new BillingGroupService(
            new BillingLineValidator(TestMessages.source()), new BillingBillValidator(TestMessages.source()));

    /** A row that passes every line rule, with 1 day at 700. */
    private static List<String> line(String reference, String name, String phone, String sendBill) {
        return new ArrayList<>(List.of("0", reference, name, phone, sendBill, "Helper", "Day", "1", "700", "700"));
    }

    private static List<String> line(String reference) {
        String suffix = reference.substring(reference.length() - 1);
        return line(reference, "Client " + suffix, "980000000" + suffix, "Yes");
    }

    /** Numbers the rows from 1 and places them from Excel row 7. */
    @SafeVarargs
    private BillingSummary summarise(List<String>... lines) {
        List<CellValue> headers = Arrays.stream(BillingColumn.values()).map(c -> CellValue.text(c.header())).toList();
        List<RawRow> rows = new ArrayList<>();
        for (List<String> line : lines) {
            line.set(0, String.valueOf(rows.size() + 1));
            rows.add(new RawRow(7 + rows.size(), line.stream().map(CellValue::text).toList()));
        }
        return service.summarise(new RawBillingSheet("Jul 15-30", false,
                CellValue.text("Billing Start Date"), CellValue.date(LocalDate.of(2026, 7, 15)),
                CellValue.text("Billing End Date"), CellValue.date(LocalDate.of(2026, 7, 30)),
                headers, rows));
    }

    private static List<String> with(List<String> line, BillingColumn column, String value) {
        line.set(column.ordinal(), value);
        return line;
    }

    @Test
    void groupsByReferenceInAscendingOrderKeepingSheetOrderWithinABill() {
        BillingSummary summary = summarise(line(SECOND), line(FIRST), line(" " + FIRST + " ", "Client 1",
                "9800000001", "Yes"));

        assertThat(summary.bills()).extracting(Bill::billingReference).containsExactly(FIRST, SECOND);
        assertThat(summary.bills().getFirst().lines()).extracting(BillLineItem::excelRow).containsExactly(8, 9);
        assertThat(summary.bills().getFirst().total()).isEqualByComparingTo("1400");
        assertThat(summary.grandTotal()).isEqualByComparingTo("2100");
        assertThat(summary.result().issues()).isEmpty();
    }

    @Test
    void rowsWithoutAUsableReferenceAreLeftOutOfBillsAndTotals() {
        BillingSummary summary = summarise(line(FIRST), line("ABC"),
                with(line(FIRST), BillingColumn.BILLING_REFERENCE, ""));

        assertThat(summary.bills()).hasSize(1);
        assertThat(summary.lineItemCount()).isEqualTo(3);
        assertThat(summary.grandTotal()).isEqualByComparingTo("700");
        assertThat(summary.invalidTotal()).isEqualByComparingTo("0");
    }

    @Test
    void aLineErrorInvalidatesOnlyItsOwnBillAndItsTotalIsKeptSeparate() {
        BillingSummary summary = summarise(line(FIRST), with(line(FIRST), BillingColumn.RATE, "abc"),
                line(SECOND));

        assertThat(summary.bills()).extracting(Bill::invalid).containsExactly(true, false);
        assertThat(summary.validBillCount()).isEqualTo(1);
        assertThat(summary.invalidBillCount()).isEqualTo(1);
        assertThat(summary.invalidTotal()).isEqualByComparingTo("700");
        assertThat(summary.grandTotal()).isEqualByComparingTo("700");
        assertThat(summary.bills().get(0).lines().get(1).lineTotal()).isNull();
    }

    @Test
    void b01DifferentNamesWarnAndTheFirstNameIsUsed() {
        BillingSummary summary = summarise(line(FIRST),
                with(line(FIRST), BillingColumn.CLIENT_NAME, "Someone Else"));

        assertThat(summary.bills().getFirst().clientName()).isEqualTo("Client 1");
        assertThat(summary.bills().getFirst().invalid()).isFalse();
        assertThat(summary.result().issues())
                .extracting(ValidationIssue::rule, ValidationIssue::location, ValidationIssue::message)
                .containsExactly(tuple(ValidationRule.B_01, "Cell C8", "Client Name differs between the lines of "
                        + "this bill (rows 7, 8). The name 'Client 1' from the first line is used."));
    }

    @Test
    void b02DifferentPhonesInvalidateTheBill() {
        BillingSummary summary = summarise(line(FIRST),
                with(line(FIRST), BillingColumn.CLIENT_PHONE, "9811111111"));

        assertThat(summary.result().issues()).extracting(ValidationIssue::rule).containsExactly(ValidationRule.B_02);
        assertThat(summary.bills().getFirst().invalid()).isTrue();
    }

    @Test
    void b03DifferentSendBillInvalidatesTheBillButCaseDoesNotMatter() {
        assertThat(summarise(line(FIRST), with(line(FIRST), BillingColumn.SEND_BILL, "YES")).result().issues())
                .isEmpty();

        BillingSummary summary = summarise(line(FIRST), with(line(FIRST), BillingColumn.SEND_BILL, "No"));

        assertThat(summary.result().issues()).extracting(ValidationIssue::rule).containsExactly(ValidationRule.B_03);
        assertThat(summary.bills().getFirst().invalid()).isTrue();
    }

    @Test
    void b04LinesThatAreNotConsecutiveWarn() {
        BillingSummary summary = summarise(line(FIRST), line(FIRST), line(SECOND), line(FIRST));

        assertThat(summary.result().issues()).extracting(ValidationIssue::rule, ValidationIssue::message)
                .containsExactly(tuple(ValidationRule.B_04,
                        "The lines of this bill are not on consecutive rows (rows 7, 8, 10)."));
        assertThat(summary.invalidBillCount()).isZero();
    }

    @Test
    void b05ATotalThatRoundsToZeroInvalidatesTheBill() {
        List<String> tiny = line(FIRST);
        with(tiny, BillingColumn.DAY, "0.01");
        with(tiny, BillingColumn.RATE, "0.01");
        with(tiny, BillingColumn.TOTAL_AMOUNT, "0");

        BillingSummary summary = summarise(tiny);

        assertThat(summary.result().issues()).extracting(ValidationIssue::rule).containsExactly(ValidationRule.B_05);
        assertThat(summary.bills().getFirst().invalid()).isTrue();
    }

    @Test
    void b05IsSkippedWhenADayOrRateIsAlreadyWrong() {
        BillingSummary summary = summarise(with(line(FIRST), BillingColumn.RATE, ""));

        assertThat(summary.result().issues()).extracting(ValidationIssue::rule).containsExactly(ValidationRule.L_01);
    }

    @Test
    void b06TheSameClientUnderTwoReferencesWarnsOnTheLaterBill() {
        BillingSummary summary = summarise(line(FIRST, "Client", "9800000001", "Yes"),
                line(SECOND, "CLIENT ", "9800000001", "Yes"));

        assertThat(summary.result().issues())
                .extracting(ValidationIssue::rule, ValidationIssue::billingReference, ValidationIssue::message)
                .containsExactly(tuple(ValidationRule.B_06, SECOND,
                        "Client 'CLIENT' with the same phone number also appears in bill " + FIRST + "."));
        assertThat(summary.invalidBillCount()).isZero();
    }

    private BillingSummary summariseFixture(String file, String sheetName) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new File("src/test/resources/" + file), null, true)) {
            return service.summarise(new BillingSheetReader().read(workbook, sheetName));
        }
    }

    @Test
    void q3WorkbookGivesThreeValidBills() throws IOException {
        BillingSummary summary = summariseFixture("Bill_Q3_2026-27.xlsx", "Jul 15-30");

        assertThat(summary.bills()).extracting(Bill::billingReference, b -> b.total().intValueExact(),
                        Bill::sendBill, Bill::invalid)
                .containsExactly(
                        tuple(FIRST, 19500, "Yes", false),
                        tuple(SECOND, 6000, "Yes", false),
                        tuple("20260730-0003", 8400, "No", false));
        assertThat(summary.grandTotal()).isEqualByComparingTo("33900");
        assertThat(summary.result().issues()).extracting(ValidationIssue::rule)
                .containsExactly(ValidationRule.L_03, ValidationRule.B_01);
    }

    @Test
    void q2WorkbookGivesOnlyInvalidBills() throws IOException {
        BillingSummary summary = summariseFixture("Bill_Q2_2026-27.xlsx", "Jul 15-30");

        assertThat(summary.invalidBillCount()).isEqualTo(3);
        assertThat(summary.grandTotal()).isEqualByComparingTo("0");
        assertThat(summary.invalidTotal()).isEqualByComparingTo("33900");
    }
}
