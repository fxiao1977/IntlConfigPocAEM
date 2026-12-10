package com.internationalmotors.configurator.core.rules;

import org.apache.sling.api.resource.ResourceResolver;

import java.io.InputStream;

/**
 * Validates uploaded Excel (.xlsx) rule workbooks, compiles them to JSON,
 * and persists the compiled rules into AEM DAM for headless frontend delivery.
 */
public interface RuleWorkbookService {

    String RULES_ROOT_PATH = "/content/dam/international-trucks/rules";
    String COMPILED_RULES_ROOT_PATH = RULES_ROOT_PATH + "/compiled";

    RuleValidationResult validateAndCompile(String seriesCode, InputStream xlsxStream);

    RuleValidationResult processDamWorkbook(ResourceResolver resolver, String assetPath);

    String getCompiledRulesJson(ResourceResolver resolver, String seriesCode);
}
