package com.internationalmotors.configurator.core.rules.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.internationalmotors.configurator.core.rules.RuleValidationResult;
import com.internationalmotors.configurator.core.rules.RuleWorkbookService;
import com.internationalmotors.configurator.core.rules.XlsxSheetReader;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.ModifiableValueMap;
import org.apache.sling.api.resource.PersistenceException;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceUtil;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component(service = RuleWorkbookService.class, immediate = true)
public class RuleWorkbookServiceImpl implements RuleWorkbookService {

    private static final Logger LOG = LoggerFactory.getLogger(RuleWorkbookServiceImpl.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    public static final String SHEET_WATERFALL_ORDER = "00_Waterfall_Step_Order";
    public static final String SHEET_VOCATION_DOWNSTREAM = "01_Vocation_Downstream";

    @Override
    public RuleValidationResult validateAndCompile(final String seriesCode, final InputStream xlsxStream) {
        final List<String> errors = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();
        final String safeSeries = StringUtils.defaultIfBlank(seriesCode, "mv-series").toLowerCase();

        if (!safeSeries.matches("[a-z0-9-]+")) {
            errors.add("Invalid seriesCode '" + safeSeries + "': only lowercase letters, digits, and hyphens are allowed.");
        }

        final Map<String, List<List<String>>> sheets;
        try {
            sheets = XlsxSheetReader.readSheets(xlsxStream);
        } catch (IOException e) {
            errors.add("Unable to parse .xlsx workbook: " + e.getMessage());
            return new RuleValidationResult(false, safeSeries, 0, errors, warnings, null);
        }

        // 1. Parse and validate 00_Waterfall_Step_Order
        final Map<String, Integer> stepOrder = new LinkedHashMap<>();
        final List<String> waterfallOrder = new ArrayList<>();
        final List<List<String>> orderRows = sheets.get(SHEET_WATERFALL_ORDER);
        if (orderRows == null || orderRows.size() < 2) {
            errors.add("Missing required sheet '" + SHEET_WATERFALL_ORDER + "' with at least 1 step row.");
        } else {
            for (int r = 1; r < orderRows.size(); r++) {
                final List<String> row = orderRows.get(r);
                final String stepStr = cell(row, 0);
                final String dimension = cell(row, 1);
                if (StringUtils.isAllBlank(stepStr, dimension)) {
                    continue;
                }
                if (StringUtils.isBlank(dimension)) {
                    errors.add(SHEET_WATERFALL_ORDER + " row " + (r + 1) + ": missing dimension name.");
                    continue;
                }
                try {
                    final int order = Integer.parseInt(stepStr);
                    if (stepOrder.containsKey(dimension)) {
                        errors.add(SHEET_WATERFALL_ORDER + " row " + (r + 1) + ": duplicate dimension '" + dimension + "'.");
                    } else {
                        stepOrder.put(dimension, order);
                        waterfallOrder.add(dimension);
                    }
                } catch (NumberFormatException e) {
                    errors.add(SHEET_WATERFALL_ORDER + " row " + (r + 1) + ": step_order must be an integer, got '" + stepStr + "'.");
                }
            }
        }

        // 2. Parse and validate 01_Vocation_Downstream
        final Map<String, Map<String, List<String>>> vocationDownstream = new LinkedHashMap<>();
        final List<List<String>> vocRows = sheets.get(SHEET_VOCATION_DOWNSTREAM);
        if (vocRows == null || vocRows.size() < 2) {
            errors.add("Missing required sheet '" + SHEET_VOCATION_DOWNSTREAM + "' with at least 1 vocation row.");
        } else {
            for (int r = 1; r < vocRows.size(); r++) {
                final List<String> row = vocRows.get(r);
                final String vocation = cell(row, 0);
                final List<String> powertrains = splitCsv(cell(row, 1));
                final List<String> axles = splitCsv(cell(row, 2));
                final List<String> interiorTrims = splitCsv(cell(row, 3));
                if (StringUtils.isBlank(vocation) && powertrains.isEmpty() && axles.isEmpty() && interiorTrims.isEmpty()) {
                    continue;
                }
                if (StringUtils.isBlank(vocation)) {
                    errors.add(SHEET_VOCATION_DOWNSTREAM + " row " + (r + 1) + ": vocation is required.");
                    continue;
                }
                if (vocationDownstream.containsKey(vocation)) {
                    errors.add(SHEET_VOCATION_DOWNSTREAM + " row " + (r + 1) + ": duplicate vocation '" + vocation + "'.");
                    continue;
                }
                if (powertrains.isEmpty() || axles.isEmpty() || interiorTrims.isEmpty()) {
                    errors.add(SHEET_VOCATION_DOWNSTREAM + " row " + (r + 1)
                            + " ('" + vocation + "'): powertrains, axles, and interiorTrims must all be non-empty.");
                    continue;
                }
                final Map<String, List<String>> entry = new LinkedHashMap<>();
                entry.put("powertrains", powertrains);
                entry.put("axles", axles);
                entry.put("interiorTrims", interiorTrims);
                vocationDownstream.put(vocation, entry);
            }
        }

        // 3. Parse and validate all remaining conditional rule sheets (strict DAG enforcement)
        final List<Map<String, Object>> conditionalRules = new ArrayList<>();
        final Set<String> seenKeys = new HashSet<>();
        for (Map.Entry<String, List<List<String>>> sheetEntry : sheets.entrySet()) {
            final String sheetName = sheetEntry.getKey();
            if (SHEET_WATERFALL_ORDER.equals(sheetName) || SHEET_VOCATION_DOWNSTREAM.equals(sheetName)) {
                continue;
            }
            final List<List<String>> rows = sheetEntry.getValue();
            if (rows.size() < 2) {
                warnings.add("Sheet '" + sheetName + "' has no rule rows.");
                continue;
            }
            for (int r = 1; r < rows.size(); r++) {
                final List<String> row = rows.get(r);
                final String whenRaw = cell(row, 0);
                final String target = cell(row, 1);
                final List<String> allow = splitCsv(cell(row, 2));
                if (StringUtils.isAllBlank(whenRaw, target) && allow.isEmpty()) {
                    continue;
                }
                if (StringUtils.isBlank(whenRaw) || StringUtils.isBlank(target) || allow.isEmpty()) {
                    errors.add(sheetName + " row " + (r + 1) + ": when_conditions, target_dimension, and allow_values are all required.");
                    continue;
                }
                final Integer targetRank = stepOrder.get(target);
                if (targetRank == null) {
                    errors.add(sheetName + " row " + (r + 1) + ": unknown target_dimension '" + target + "' (not declared in " + SHEET_WATERFALL_ORDER + ").");
                    continue;
                }

                final Map<String, String> whenMap = parseWhenConditions(whenRaw, sheetName, r + 1, errors);
                boolean dagValid = true;
                for (String condDim : whenMap.keySet()) {
                    final Integer condRank = stepOrder.get(condDim);
                    if (condRank == null) {
                        errors.add(sheetName + " row " + (r + 1) + ": unknown condition dimension '" + condDim + "'.");
                        dagValid = false;
                    } else if (condRank >= targetRank) {
                        errors.add(sheetName + " row " + (r + 1) + ": DAG violation — upstream/same-level constraint not allowed ('"
                                + condDim + "' [step " + condRank + "] cannot constrain '" + target + "' [step " + targetRank + "]).");
                        dagValid = false;
                    }
                }
                if (!dagValid || whenMap.isEmpty()) {
                    continue;
                }

                final String dedupeKey = target + "|" + whenMap.entrySet().stream()
                        .sorted(Map.Entry.comparingByKey())
                        .map(e -> e.getKey() + "=" + e.getValue())
                        .collect(Collectors.joining(";"));
                if (!seenKeys.add(dedupeKey)) {
                    errors.add(sheetName + " row " + (r + 1) + ": duplicate rule condition '" + dedupeKey + "'.");
                    continue;
                }

                final Map<String, Object> ruleObj = new LinkedHashMap<>();
                ruleObj.put("sheet", sheetName);
                ruleObj.put("when", whenMap);
                ruleObj.put("target", target);
                ruleObj.put("allow", allow);
                conditionalRules.add(ruleObj);
            }
        }

        final int totalRules = vocationDownstream.size() + conditionalRules.size();
        if (!errors.isEmpty()) {
            return new RuleValidationResult(false, safeSeries, totalRules, errors, warnings, null);
        }

        final Map<String, Object> compiled = new LinkedHashMap<>();
        compiled.put("seriesCode", safeSeries);
        compiled.put("version", "1.0");
        compiled.put("status", "VALID");
        compiled.put("compiledAt", Instant.now().toString());
        compiled.put("ruleCount", totalRules);
        compiled.put("waterfallOrder", waterfallOrder);
        compiled.put("vocationDownstream", vocationDownstream);
        compiled.put("conditionalRules", conditionalRules);

        try {
            final String json = OBJECT_MAPPER.writeValueAsString(compiled);
            return new RuleValidationResult(true, safeSeries, totalRules, errors, warnings, json);
        } catch (IOException e) {
            errors.add("Failed to serialize compiled JSON: " + e.getMessage());
            return new RuleValidationResult(false, safeSeries, totalRules, errors, warnings, null);
        }
    }

    @Override
    public RuleValidationResult processDamWorkbook(final ResourceResolver resolver, final String assetPath) {
        final String seriesCode = extractSeriesCode(assetPath);
        final Resource originalContent = resolver.getResource(assetPath + "/jcr:content/renditions/original/jcr:content");
        if (originalContent == null) {
            final List<String> errors = List.of("Asset original rendition not found at " + assetPath);
            return new RuleValidationResult(false, seriesCode, 0, errors, List.of(), null);
        }

        final InputStream dataStream = originalContent.getValueMap().get("jcr:data", InputStream.class);
        if (dataStream == null) {
            final List<String> errors = List.of("Asset original rendition has empty jcr:data at " + assetPath);
            return new RuleValidationResult(false, seriesCode, 0, errors, List.of(), null);
        }

        final RuleValidationResult result = validateAndCompile(seriesCode, dataStream);
        try {
            stampValidationMetadata(resolver, assetPath, result);
            if (result.isValid() && result.getCompiledJson() != null) {
                persistCompiledJson(resolver, seriesCode, result.getCompiledJson());
            }
            resolver.commit();
        } catch (PersistenceException e) {
            LOG.error("Failed persisting rule compilation results for {}", assetPath, e);
        }
        return result;
    }

    @Override
    public String getCompiledRulesJson(final ResourceResolver resolver, final String seriesCode) {
        final String safeSeries = StringUtils.defaultIfBlank(seriesCode, "mv-series").toLowerCase();
        final String compiledContentPath = COMPILED_RULES_ROOT_PATH + "/" + safeSeries + ".json/jcr:content";
        final Resource contentRes = resolver.getResource(compiledContentPath);
        if (contentRes == null) {
            return null;
        }
        final InputStream stream = contentRes.getValueMap().get("jcr:data", InputStream.class);
        if (stream != null) {
            try (InputStream is = stream) {
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOG.error("Error reading compiled rules JSON from {}", compiledContentPath, e);
            }
        }
        return contentRes.getValueMap().get("compiledJson", String.class);
    }

    private void stampValidationMetadata(
            final ResourceResolver resolver,
            final String assetPath,
            final RuleValidationResult result) throws PersistenceException {
        final Resource metadata = ResourceUtil.getOrCreateResource(
                resolver,
                assetPath + "/jcr:content/metadata",
                "nt:unstructured",
                "nt:unstructured",
                false
        );
        final ModifiableValueMap props = metadata.adaptTo(ModifiableValueMap.class);
        if (props != null) {
            props.put("intl:ruleStatus", result.isValid() ? "VALID" : "INVALID");
            props.put("intl:ruleCount", result.getRuleCount());
            props.put("intl:lastValidated", Instant.now().toString());
            props.put("intl:validationErrors", result.getErrors().toArray(new String[0]));
        }
    }

    private void persistCompiledJson(
            final ResourceResolver resolver,
            final String seriesCode,
            final String json) throws PersistenceException {
        final String filePath = COMPILED_RULES_ROOT_PATH + "/" + seriesCode + ".json";
        final Resource compiledFolder = ResourceUtil.getOrCreateResource(
                resolver,
                COMPILED_RULES_ROOT_PATH,
                "sling:Folder",
                "sling:Folder",
                false
        );
        Resource jsonFile = compiledFolder.getChild(seriesCode + ".json");
        if (jsonFile == null) {
            final Map<String, Object> fileProps = new HashMap<>();
            fileProps.put("jcr:primaryType", "nt:file");
            jsonFile = resolver.create(compiledFolder, seriesCode + ".json", fileProps);
        }
        Resource jcrContent = jsonFile.getChild("jcr:content");
        final byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        if (jcrContent == null) {
            final Map<String, Object> contentProps = new HashMap<>();
            contentProps.put("jcr:primaryType", "nt:resource");
            contentProps.put("jcr:mimeType", "application/json");
            contentProps.put("jcr:data", new ByteArrayInputStream(bytes));
            resolver.create(jsonFile, "jcr:content", contentProps);
        } else {
            final ModifiableValueMap contentProps = jcrContent.adaptTo(ModifiableValueMap.class);
            if (contentProps != null) {
                contentProps.put("jcr:mimeType", "application/json");
                contentProps.put("jcr:data", new ByteArrayInputStream(bytes));
            }
        }
        LOG.info("Published compiled rules JSON to {}", filePath);
    }

    static String extractSeriesCode(final String assetPath) {
        final String fileName = StringUtils.substringAfterLast(assetPath, "/");
        String base = StringUtils.removeEndIgnoreCase(fileName, ".xlsx");
        base = StringUtils.removeEndIgnoreCase(base, "-rules");
        base = StringUtils.removeEndIgnoreCase(base, "_rules");
        return StringUtils.defaultIfBlank(base, "mv-series").toLowerCase();
    }

    private static Map<String, String> parseWhenConditions(
            final String raw,
            final String sheetName,
            final int rowNum,
            final List<String> errors) {
        final Map<String, String> map = new LinkedHashMap<>();
        for (String token : raw.split(";")) {
            final String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            final int eq = trimmed.indexOf('=');
            if (eq <= 0 || eq == trimmed.length() - 1) {
                errors.add(sheetName + " row " + rowNum + ": invalid condition '" + trimmed + "' (expected key=value).");
                continue;
            }
            map.put(trimmed.substring(0, eq).trim(), trimmed.substring(eq + 1).trim());
        }
        return map;
    }

    private static List<String> splitCsv(final String value) {
        if (StringUtils.isBlank(value)) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toList());
    }

    private static String cell(final List<String> row, final int index) {
        return index < row.size() && row.get(index) != null ? row.get(index).trim() : "";
    }
}
