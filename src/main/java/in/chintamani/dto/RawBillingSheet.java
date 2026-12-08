package in.chintamani.dto;

import java.util.List;

/**
 * What was found on a billing sheet, before any rule is applied.
 *
 * @param sheetName  the sheet that was asked for
 * @param empty      true if the sheet is missing or has no non-blank cell
 * @param startLabel cell A1
 * @param startDate  cell A2
 * @param endLabel   cell A3
 * @param endDate    cell A4
 * @param headers    row 6, columns A to J
 * @param rows       data rows from row 7 down to, not including, the first row where A to J are all blank
 */
public record RawBillingSheet(String sheetName, boolean empty,
                              CellValue startLabel, CellValue startDate,
                              CellValue endLabel, CellValue endDate,
                              List<CellValue> headers, List<RawRow> rows) {

    public RawBillingSheet {
        headers = List.copyOf(headers);
        rows = List.copyOf(rows);
    }

    public static RawBillingSheet empty(String sheetName) {
        CellValue blank = CellValue.blank();
        return new RawBillingSheet(sheetName, true, blank, blank, blank, blank, List.of(), List.of());
    }

    /** Excel column letter for a zero-based column index (0 = A). */
    public static String letter(int index) {
        return String.valueOf((char) ('A' + index));
    }

    /** Position of a column, found by its header text; -1 if the header is not on row 6. */
    public int columnIndex(BillingColumn column) {
        for (int i = 0; i < headers.size(); i++) {
            if (column.matches(headers.get(i).text())) {
                return i;
            }
        }
        return -1;
    }

    /** The row's cell under the given column, or a blank cell if the column is not on the sheet. */
    public CellValue cell(RawRow row, BillingColumn column) {
        int index = columnIndex(column);
        return index < 0 ? CellValue.blank() : row.cells().get(index);
    }

    public String columnLetter(BillingColumn column) {
        return letter(columnIndex(column));
    }

    /** The row's Billing Reference if it is usable for grouping (passes L-04), otherwise null. */
    public String billingReference(RawRow row) {
        String text = cell(row, BillingColumn.BILLING_REFERENCE).asText();
        return text.matches("\\d{8}-\\d{4}") ? text : null;
    }
}
