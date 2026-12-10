package com.internationalmotors.configurator.core.rules.impl;

import com.internationalmotors.configurator.core.rules.RuleValidationResult;
import com.internationalmotors.configurator.core.rules.RuleWorkbookService;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.LoginException;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.api.resource.observation.ResourceChange;
import org.apache.sling.api.resource.observation.ResourceChangeListener;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Captures Excel (.xlsx) rule workbook uploads/updates under /content/dam/international-trucks/rules
 * and triggers validation + JSON compilation into /content/dam/international-trucks/rules/compiled/.
 */
@Component(
        service = ResourceChangeListener.class,
        immediate = true,
        property = {
                ResourceChangeListener.PATHS + "=" + RuleWorkbookService.RULES_ROOT_PATH,
                ResourceChangeListener.CHANGES + "=ADDED",
                ResourceChangeListener.CHANGES + "=CHANGED"
        }
)
public class RuleWorkbookUploadListener implements ResourceChangeListener {

    private static final Logger LOG = LoggerFactory.getLogger(RuleWorkbookUploadListener.class);
    public static final String SERVICE_USER = "intl-config-rules-service";

    @Reference
    private ResourceResolverFactory resolverFactory;

    @Reference
    private RuleWorkbookService ruleWorkbookService;

    @Override
    public void onChange(final List<ResourceChange> changes) {
        final Set<String> candidateAssets = new HashSet<>();
        for (ResourceChange change : changes) {
            final String path = change.getPath();
            if (path == null || path.startsWith(RuleWorkbookService.COMPILED_RULES_ROOT_PATH)) {
                continue;
            }
            if (path.contains(".xlsx/jcr:content/renditions/original")) {
                final String assetPath = StringUtils.substringBefore(path, "/jcr:content");
                candidateAssets.add(assetPath);
            }
        }
        if (candidateAssets.isEmpty()) {
            return;
        }

        try (ResourceResolver resolver = resolverFactory.getServiceResourceResolver(
                Collections.singletonMap(ResourceResolverFactory.SUBSERVICE, SERVICE_USER))) {
            for (String assetPath : candidateAssets) {
                final RuleValidationResult result = ruleWorkbookService.processDamWorkbook(resolver, assetPath);
                if (result.isValid()) {
                    LOG.info("Validated and compiled {} rules for series '{}' from {}",
                            result.getRuleCount(), result.getSeriesCode(), assetPath);
                } else {
                    LOG.warn("Rule validation FAILED for {} (series '{}'): {}",
                            assetPath, result.getSeriesCode(), result.getErrors());
                }
            }
        } catch (LoginException e) {
            LOG.error("Unable to obtain service ResourceResolver '{}' for rule workbook processing", SERVICE_USER, e);
        }
    }
}
