package in.chintamani.dto;

import in.chintamani.TestMessages;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;

import java.util.Collections;
import java.util.List;
import java.util.ResourceBundle;

import static org.assertj.core.api.Assertions.assertThat;

class ValidationRuleTest {

    private final MessageSource messages = TestMessages.source();

    private ValidationIssue issue(ValidationRule rule, String variant, Integer row, String column,
                                  String billingReference, Object... args) {
        return ValidationIssue.of(messages, rule, variant, row, column, billingReference, args);
    }

    @Test
    void structureErrorsBlockTheSheetAndDoNotInvalidateBills() {
        for (ValidationRule rule : ValidationRule.values()) {
            if (rule.scope() == ValidationRule.Scope.SHEET) {
                assertThat(rule.severity()).as(rule.id()).isEqualTo(ValidationRule.Severity.ERROR);
                assertThat(rule.blocksSheet()).as(rule.id()).isTrue();
                assertThat(rule.invalidatesBill()).as(rule.id()).isFalse();
            }
        }
    }

    @Test
    void ruleIdsFollowTheCatalogue() {
        assertThat(ValidationRule.values()).extracting(ValidationRule::id).containsExactly(
                "S-02", "S-03", "S-04", "S-05", "S-06", "S-07",
                "L-01", "L-02", "L-03", "L-04", "L-05", "L-06", "L-07", "L-08", "L-09", "L-10", "L-11", "L-12",
                "B-01", "B-02", "B-03", "B-04", "B-05", "B-06");
    }

    @Test
    void onlyTheCatalogueWarningsAreWarnings() {
        assertThat(ValidationRule.values())
                .filteredOn(rule -> rule.severity() == ValidationRule.Severity.WARNING)
                .containsExactly(ValidationRule.L_03, ValidationRule.L_05,
                        ValidationRule.B_01, ValidationRule.B_04, ValidationRule.B_06);
    }

    @Test
    void everyRuleHasWordingInMessagesProperties() {
        List<String> keys = Collections.list(ResourceBundle.getBundle("messages").getKeys());

        for (ValidationRule rule : ValidationRule.values()) {
            String key = rule.messageKey(null);
            assertThat(keys).as(rule.id()).anyMatch(k -> k.equals(key) || k.startsWith(key + "."));
        }
    }

    @Test
    void messageFillsInArgumentsWithoutRegroupingNumbers() {
        assertThat(issue(ValidationRule.S_03, null, 1, "A", null, "A1", "Billing Start Date", "Start Date").message())
                .isEqualTo("Cell A1 must say 'Billing Start Date' but it contains 'Start Date'.");
        assertThat(issue(ValidationRule.L_09, "notPositive", 7, "I", null, -1500).message())
                .isEqualTo("Rate must be greater than 0. Found: -1500.");
    }

    @Test
    void issueLocationPointsToCellOrRow() {
        assertThat(issue(ValidationRule.S_03, null, 1, "A", null, "A1", "x", "y").location()).isEqualTo("Cell A1");
        assertThat(issue(ValidationRule.S_06, "missing", 6, null, null, "Rate").location()).isEqualTo("Row 6");
        assertThat(issue(ValidationRule.S_02, null, null, null, null, "Jul").location()).isEqualTo("Sheet");
    }

    @Test
    void resultReportsBlockingErrors() {
        ValidationIssue issue = issue(ValidationRule.S_07, null, 7, null, null);
        ValidationResult result = ValidationResult.empty().plus(new ValidationResult(List.of(issue)));

        assertThat(ValidationResult.empty().hasBlockingErrors()).isFalse();
        assertThat(result.hasBlockingErrors()).isTrue();
        assertThat(result.blockingErrors()).containsExactly(issue);
    }

    @Test
    void onlyErrorsInvalidateTheirOwnBill() {
        ValidationResult result = new ValidationResult(List.of(
                issue(ValidationRule.L_07, null, 7, "G", "20260730-0001", "Evening"),
                issue(ValidationRule.B_04, null, null, null, "20260730-0002", "7, 9")));

        assertThat(result.invalidatesBill("20260730-0001")).isTrue();
        assertThat(result.invalidatesBill("20260730-0002")).isFalse();
        assertThat(result.invalidatesBill("20260730-0003")).isFalse();
    }

    @Test
    void headerMatchingIgnoresCaseAndExtraSpaces() {
        assertThat(BillingColumn.SR_NO.matches("  sr.   NO ")).isTrue();
        assertThat(BillingColumn.RATE.matches("Rates")).isFalse();
        assertThat(BillingColumn.RATE.matches(null)).isFalse();
    }
}
