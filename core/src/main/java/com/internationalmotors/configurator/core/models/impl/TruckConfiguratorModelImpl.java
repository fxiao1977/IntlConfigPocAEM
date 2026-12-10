package com.internationalmotors.configurator.core.models.impl;

import com.adobe.cq.export.json.ComponentExporter;
import com.adobe.cq.export.json.ExporterConstants;
import com.internationalmotors.configurator.core.models.TruckConfiguratorModel;
import com.internationalmotors.configurator.core.services.ConfiguratorConfigService;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.models.annotations.Default;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Exporter;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.ValueMapValue;

@Model(
        adaptables = SlingHttpServletRequest.class,
        adapters = { TruckConfiguratorModel.class, ComponentExporter.class },
        resourceType = TruckConfiguratorModelImpl.RESOURCE_TYPE,
        defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL
)
@Exporter(
        name = ExporterConstants.SLING_MODEL_EXPORTER_NAME,
        extensions = ExporterConstants.SLING_MODEL_EXTENSION
)
public class TruckConfiguratorModelImpl implements TruckConfiguratorModel {

    public static final String RESOURCE_TYPE = "intl-config/components/truck-configurator";
    public static final String DEFAULT_QUERY_NAME = "getTruckSeriesByCode";

    @OSGiService
    private ConfiguratorConfigService configService;

    @ValueMapValue
    private String seriesCode;

    @ValueMapValue
    @Default(values = "v02b")
    private String layoutVariant;

    @ValueMapValue
    private String dynamicMediaBaseUrlOverride;

    @ValueMapValue
    @Default(booleanValues = true)
    private boolean enableInterior360;

    @Override
    public String getSeriesCode() {
        if (StringUtils.isNotBlank(seriesCode)) {
            return seriesCode;
        }
        return configService != null ? configService.getDefaultSeriesCode() : "mv-series";
    }

    @Override
    public String getLayoutVariant() {
        return StringUtils.defaultIfBlank(layoutVariant, "v02b");
    }

    @Override
    public String getGraphqlEndpoint() {
        return configService != null
                ? configService.getGraphqlEndpoint()
                : "/content/cq:graphql/international-trucks/endpoint.json";
    }

    @Override
    public String getPersistedQueryUrl() {
        final String effectiveSeries = getSeriesCode();
        if (configService != null) {
            return configService.buildPersistedQueryUrl(DEFAULT_QUERY_NAME, effectiveSeries);
        }
        return "/graphql/execute.json/international-trucks/" + DEFAULT_QUERY_NAME + ";seriesCode=" + effectiveSeries;
    }

    @Override
    public String getDynamicMediaBaseUrl() {
        if (StringUtils.isNotBlank(dynamicMediaBaseUrlOverride)) {
            return StringUtils.removeEnd(dynamicMediaBaseUrlOverride, "/");
        }
        return configService != null
                ? configService.getDynamicMediaBaseUrl()
                : "https://s7d1.scene7.com/is/image/InternationalMotors";
    }

    @Override
    public String getFrontendAppUrl() {
        return configService != null
                ? configService.getFrontendAppUrl()
                : "https://intl-truck-poc.vercel.app";
    }

    @Override
    public boolean isEnableInterior360() {
        return enableInterior360;
    }

    @Override
    public boolean isEmpty() {
        return StringUtils.isBlank(getSeriesCode());
    }

    @Override
    public String getExportedType() {
        return RESOURCE_TYPE;
    }
}
