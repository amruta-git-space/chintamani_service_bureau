package in.chintamani.dto;

import java.time.LocalDate;

/**
 * The outcome of checking one billing sheet.
 *
 * @param result  the sheet structure findings
 * @param summary the bills of the sheet; null when the structure findings block the sheet
 */
public record BillingSheetCheck(RawBillingSheet sheet, ValidationResult result, BillingSummary summary) {

    public boolean blocked() {
        return result.hasBlockingErrors();
    }

    /** Only meaningful when the sheet is not blocked. */
    public LocalDate startDate() {
        return sheet.startDate().asDate().orElseThrow();
    }

    /** Only meaningful when the sheet is not blocked. */
    public LocalDate endDate() {
        return sheet.endDate().asDate().orElseThrow();
    }
}
