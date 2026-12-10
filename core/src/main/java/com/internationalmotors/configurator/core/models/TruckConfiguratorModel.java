package com.internationalmotors.configurator.core.models;

import com.adobe.cq.export.json.ComponentExporter;

/**
 * Sling Model for the International Trucks Configurator embed component.
 */
public interface TruckConfiguratorModel extends ComponentExporter {

    String getSeriesCode();

    String getLayoutVariant();

    String getGraphqlEndpoint();

    String getPersistedQueryUrl();

    String getDynamicMediaBaseUrl();

    String getFrontendAppUrl();

    boolean isEnableInterior360();

    boolean isEmpty();
}
