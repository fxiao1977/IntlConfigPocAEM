package com.internationalmotors.configurator.core.rules;

import java.util.Collections;
import java.util.List;

/**
 * Structured validation and compilation outcome for an uploaded Excel rules workbook.
 */
public class RuleValidationResult {

    private final boolean valid;
    private final String seriesCode;
    private final int ruleCount;
    private final List<String> errors;
    private final List<String> warnings;
    private final String compiledJson;

    public RuleValidationResult(
            final boolean valid,
            final String seriesCode,
            final int ruleCount,
            final List<String> errors,
            final List<String> warnings,
            final String compiledJson) {
        this.valid = valid;
        this.seriesCode = seriesCode;
        this.ruleCount = ruleCount;
        this.errors = errors == null ? Collections.emptyList() : Collections.unmodifiableList(errors);
        this.warnings = warnings == null ? Collections.emptyList() : Collections.unmodifiableList(warnings);
        this.compiledJson = compiledJson;
    }

    public boolean isValid() {
        return valid;
    }

    public String getSeriesCode() {
        return seriesCode;
    }

    public int getRuleCount() {
        return ruleCount;
    }

    public List<String> getErrors() {
        return errors;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public String getCompiledJson() {
        return compiledJson;
    }
}
