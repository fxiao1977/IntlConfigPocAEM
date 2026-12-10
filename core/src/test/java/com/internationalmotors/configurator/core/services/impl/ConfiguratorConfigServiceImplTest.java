package com.internationalmotors.configurator.core.services.impl;

import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(AemContextExtension.class)
class ConfiguratorConfigServiceImplTest {

    private final AemContext context = new AemContext();

    @Test
    void testDefaultConfigurationAndPersistedQueryBuilder() {
        ConfiguratorConfigServiceImpl service = context.registerInjectActivateService(
                new ConfiguratorConfigServiceImpl(),
                Map.of(
                        "persistedQueryPrefix", "/graphql/execute.json/international-trucks/",
                        "dynamicMediaBaseUrl", "https://s7d1.scene7.com/is/image/InternationalMotors/",
                        "frontendAppUrl", "https://intl-truck-poc.vercel.app/",
                        "defaultSeriesCode", "mv-series"
                )
        );

        assertEquals("/content/cq:graphql/international-trucks/endpoint.json", service.getGraphqlEndpoint());
        assertEquals("/graphql/execute.json/international-trucks", service.getPersistedQueryPrefix());
        assertEquals("https://s7d1.scene7.com/is/image/InternationalMotors", service.getDynamicMediaBaseUrl());
        assertEquals("https://intl-truck-poc.vercel.app", service.getFrontendAppUrl());
        assertEquals(
                "/graphql/execute.json/international-trucks/getTruckSeriesByCode;seriesCode=hv-series",
                service.buildPersistedQueryUrl("getTruckSeriesByCode", "hv-series")
        );
        assertEquals(
                "/graphql/execute.json/international-trucks/getTruckSeriesByCode;seriesCode=mv-series",
                service.buildPersistedQueryUrl(null, "")
        );
    }
}
