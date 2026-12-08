package in.chintamani.dto;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public record ValidationResult(List<ValidationIssue> issues) {

    public ValidationResult {
        issues = List.copyOf(issues);
    }

    public static ValidationResult empty() {
        return new ValidationResult(List.of());
    }

    /** Errors that stop the whole sheet from being processed. */
    public List<ValidationIssue> blockingErrors() {
        return issues.stream().filter(issue -> issue.rule().blocksSheet()).toList();
    }

    public boolean hasBlockingErrors() {
        return issues.stream().anyMatch(issue -> issue.rule().blocksSheet());
    }

    /** True if any error on this bill's rows or on the bill itself makes it INVALID. */
    public boolean invalidatesBill(String billingReference) {
        return issues.stream().anyMatch(issue ->
                issue.rule().invalidatesBill() && billingReference.equals(issue.billingReference()));
    }

    /** Findings ordered by Excel row, for showing to the operator. */
    public List<ValidationIssue> issuesInSheetOrder() {
        return issues.stream()
                .sorted(Comparator.comparing(ValidationIssue::row, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
    }

    public ValidationResult plus(ValidationResult other) {
        List<ValidationIssue> all = new ArrayList<>(issues);
        all.addAll(other.issues);
        return new ValidationResult(all);
    }
}
