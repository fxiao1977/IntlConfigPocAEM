package com.internationalmotors.configurator.core.services.impl;

import com.internationalmotors.configurator.core.services.ConfiguratorConfigService;
import org.apache.commons.lang3.StringUtils;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Component(service = ConfiguratorConfigService.class, immediate = true)
@Designate(ocd = ConfiguratorConfigServiceImpl.Config.class)
public class ConfiguratorConfigServiceImpl implements ConfiguratorConfigService {

    @ObjectClassDefinition(
            name = "International Trucks Configurator - Environment Configuration",
            description = "Configures AEM GraphQL endpoint, Persisted Query prefix, Dynamic Media base URL, and headless frontend URL."
    )
    public @interface Config {

        @AttributeDefinition(
                name = "GraphQL Endpoint Path",
                description = "AEM GraphQL endpoint path used for Content Fragment queries."
        )
        String graphqlEndpoint() default "/content/cq:graphql/international-trucks/endpoint.json";

        @AttributeDefinition(
                name = "Persisted Query Prefix",
                description = "Dispatcher-cacheable AEM GraphQL persisted query base path."
        )
        String persistedQueryPrefix() default "/graphql/execute.json/international-trucks";

        @AttributeDefinition(
                name = "Dynamic Media Base URL",
                description = "Adobe Dynamic Media / Scene7 delivery base URL."
        )
        String dynamicMediaBaseUrl() default "https://s7d1.scene7.com/is/image/InternationalMotors";

        @AttributeDefinition(
                name = "Frontend App URL",
                description = "Base URL of the headless React/Vercel Truck Configurator application."
        )
        String frontendAppUrl() default "https://intl-truck-poc.vercel.app";

        @AttributeDefinition(
                name = "Default Series Code",
                description = "Fallback truck series code when none is authored on a component."
        )
        String defaultSeriesCode() default "mv-series";
    }

    private String graphqlEndpoint;
    private String persistedQueryPrefix;
    private String dynamicMediaBaseUrl;
    private String frontendAppUrl;
    private String defaultSeriesCode;

    @Activate
    @Modified
    protected void activate(final Config config) {
        this.graphqlEndpoint = config.graphqlEndpoint();
        this.persistedQueryPrefix = StringUtils.removeEnd(config.persistedQueryPrefix(), "/");
        this.dynamicMediaBaseUrl = StringUtils.removeEnd(config.dynamicMediaBaseUrl(), "/");
        this.frontendAppUrl = StringUtils.removeEnd(config.frontendAppUrl(), "/");
        this.defaultSeriesCode = config.defaultSeriesCode();
    }

    @Override
    public String getGraphqlEndpoint() {
        return graphqlEndpoint;
    }

    @Override
    public String getPersistedQueryPrefix() {
        return persistedQueryPrefix;
    }

    @Override
    public String getDynamicMediaBaseUrl() {
        return dynamicMediaBaseUrl;
    }

    @Override
    public String getFrontendAppUrl() {
        return frontendAppUrl;
    }

    @Override
    public String getDefaultSeriesCode() {
        return defaultSeriesCode;
    }

    @Override
    public String buildPersistedQueryUrl(final String queryName, final String seriesCode) {
        final String safeQuery = StringUtils.defaultIfBlank(queryName, "getTruckSeriesByCode");
        final String safeSeries = StringUtils.defaultIfBlank(seriesCode, defaultSeriesCode);
        final String encodedSeries = URLEncoder.encode(safeSeries, StandardCharsets.UTF_8);
        return String.format("%s/%s;seriesCode=%s", persistedQueryPrefix, safeQuery, encodedSeries);
    }
}
