package com.internationalmotors.configurator.core.services;

/**
 * Environment-aware configuration for the International Trucks Headless Configurator.
 */
public interface ConfiguratorConfigService {

    String getGraphqlEndpoint();

    String getPersistedQueryPrefix();

    String getDynamicMediaBaseUrl();

    String getFrontendAppUrl();

    String getDefaultSeriesCode();

    String buildPersistedQueryUrl(String queryName, String seriesCode);
}
