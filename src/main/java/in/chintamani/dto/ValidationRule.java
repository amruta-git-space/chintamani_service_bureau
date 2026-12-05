package in.chintamani.dto;

/**
 * Catalogue of billing validation rules (requirements section 7). Each rule's id, scope and severity
 * are defined here only; its wording lives in messages.properties under "validation.<id>". Whether a
 * failed rule blocks the sheet or invalidates a bill follows from scope and severity, so it is derived
 * rather than stored.
 */
public enum ValidationRule {

    // 7.1 Structure rules (S-01, the file check, is enforced at upload by BillingUploadService)
    S_02("S-02", Scope.SHEET, Severity.ERROR),
    S_03("S-03", Scope.SHEET, Severity.ERROR),
    S_04("S-04", Scope.SHEET, Severity.ERROR),
    S_05("S-05", Scope.SHEET, Severity.ERROR),
    S_06("S-06", Scope.SHEET, Severity.ERROR),
    S_07("S-07", Scope.SHEET, Severity.ERROR),

    // 7.2 Line item rules
    L_01("L-01", Scope.ROW, Severity.ERROR),
    L_02("L-02", Scope.ROW, Severity.ERROR),
    L_03("L-03", Scope.ROW, Severity.WARNING),
    L_04("L-04", Scope.ROW, Severity.ERROR),
    L_05("L-05", Scope.ROW, Severity.WARNING),
    L_06("L-06", Scope.ROW, Severity.ERROR),
    L_07("L-07", Scope.ROW, Severity.ERROR),
    L_08("L-08", Scope.ROW, Severity.ERROR),
    L_09("L-09", Scope.ROW, Severity.ERROR),
    L_10("L-10", Scope.ROW, Severity.ERROR),
    L_11("L-11", Scope.ROW, Severity.ERROR),
    L_12("L-12", Scope.ROW, Severity.ERROR),

    // 7.3 Bill rules
    B_01("B-01", Scope.BILL, Severity.WARNING),
    B_02("B-02", Scope.BILL, Severity.ERROR),
    B_03("B-03", Scope.BILL, Severity.ERROR),
    B_04("B-04", Scope.BILL, Severity.WARNING),
    B_05("B-05", Scope.BILL, Severity.ERROR),
    B_06("B-06", Scope.BILL, Severity.WARNING);

    /** What the rule looks at. */
    public enum Scope { SHEET, ROW, BILL }

    public enum Severity { ERROR, WARNING }

    private final String id;
    private final Scope scope;
    private final Severity severity;

    ValidationRule(String id, Scope scope, Severity severity) {
        this.id = id;
        this.scope = scope;
        this.severity = severity;
    }

    public String id() {
        return id;
    }

    public Scope scope() {
        return scope;
    }

    public Severity severity() {
        return severity;
    }

    /** A failed sheet-level error stops processing: no bills are shown. */
    public boolean blocksSheet() {
        return scope == Scope.SHEET && severity == Severity.ERROR;
    }

    /** A failed row- or bill-level error marks the affected bill INVALID; other bills carry on. */
    public boolean invalidatesBill() {
        return severity == Severity.ERROR && (scope == Scope.ROW || scope == Scope.BILL);
    }

    /** Key in messages.properties. A rule with several wordings adds a variant, e.g. "validation.S-06.missing". */
    public String messageKey(String variant) {
        return "validation." + id + (variant == null ? "" : "." + variant);
    }
}
