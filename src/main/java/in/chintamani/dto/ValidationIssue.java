package in.chintamani.dto;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.Arrays;

/**
 * One finding from validating a billing sheet.
 *
 * @param rule             the rule that failed (gives scope and severity)
 * @param row              Excel row number, or null if not tied to a row
 * @param column           Excel column letter (e.g. "A"), or null if not tied to a column
 * @param billingReference the bill this belongs to, if known; null otherwise
 * @param message          plain-language text for the operator
 */
public record ValidationIssue(ValidationRule rule, Integer row, String column, String billingReference, String message) {

    /**
     * Builds an issue and renders its message from messages.properties.
     *
     * @param variant picks one of several wordings for the same rule; null for the default wording
     * @param args    values for the message placeholders (rendered as text, so numbers are never regrouped)
     */
    public static ValidationIssue of(MessageSource messages, ValidationRule rule, String variant,
                                     Integer row, String column, String billingReference, Object... args) {
        String[] text = Arrays.stream(args).map(String::valueOf).toArray(String[]::new);
        String message = messages.getMessage(rule.messageKey(variant), text, LocaleContextHolder.getLocale());
        return new ValidationIssue(rule, row, column, billingReference, message);
    }

    /** Where to look in Excel, e.g. "Cell A2" or "Row 6". */
    public String location() {
        if (row != null && column != null) {
            return "Cell " + column + row;
        }
        if (row != null) {
            return "Row " + row;
        }
        return "Sheet";
    }
}
