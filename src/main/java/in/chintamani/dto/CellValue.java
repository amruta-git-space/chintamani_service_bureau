package in.chintamani.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * One spreadsheet cell copied into plain Java, with no Apache POI types. Formula cells carry their
 * cached result; formulas are never evaluated by the application.
 */
public record CellValue(Type type, String text, BigDecimal number, LocalDate date) {

    public enum Type { BLANK, TEXT, NUMBER, DATE, ERROR }

    private static final CellValue BLANK = new CellValue(Type.BLANK, null, null, null);
    private static final DateTimeFormatter TEXT_DATE =
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);
    private static final Pattern NUMBER_TEXT = Pattern.compile("[+-]?\\d+(\\.\\d+)?");

    public static CellValue blank() {
        return BLANK;
    }

    /** Text that is empty or only spaces counts as blank. */
    public static CellValue text(String text) {
        return text == null || text.isBlank() ? BLANK : new CellValue(Type.TEXT, text, null, null);
    }

    public static CellValue number(BigDecimal number) {
        return new CellValue(Type.NUMBER, null, number, null);
    }

    public static CellValue date(LocalDate date) {
        return new CellValue(Type.DATE, null, null, date);
    }

    /** An Excel error value such as "#REF!". */
    public static CellValue error(String errorText) {
        return new CellValue(Type.ERROR, errorText, null, null);
    }

    public boolean isBlank() {
        return type == Type.BLANK;
    }

    public boolean isError() {
        return type == Type.ERROR;
    }

    /** The cell as a date: an Excel date, or text written exactly as dd-MM-yyyy. Otherwise empty. */
    public Optional<LocalDate> asDate() {
        if (type == Type.DATE) {
            return Optional.of(date);
        }
        if (type == Type.TEXT) {
            try {
                return Optional.of(LocalDate.parse(text.trim(), TEXT_DATE));
            } catch (DateTimeParseException e) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    /** The cell as a number: a numeric cell, or text such as "15" or "700.50". Otherwise empty. */
    public Optional<BigDecimal> asNumber() {
        if (type == Type.NUMBER) {
            return Optional.of(number);
        }
        if (type == Type.TEXT && NUMBER_TEXT.matcher(text.trim()).matches()) {
            return Optional.of(new BigDecimal(text.trim()));
        }
        return Optional.empty();
    }

    /** The cell's content as trimmed text, e.g. a numeric phone cell 9812345678 gives "9812345678". Blank gives "". */
    public String asText() {
        return switch (type) {
            case BLANK -> "";
            case TEXT, ERROR -> text.trim();
            case NUMBER -> number.stripTrailingZeros().toPlainString();
            case DATE -> date.format(DISPLAY_DATE);
        };
    }
}
