package com.internationalmotors.configurator.core.servlets;

import com.internationalmotors.configurator.core.models.impl.TruckConfiguratorModelImpl;
import com.internationalmotors.configurator.core.services.impl.ConfiguratorConfigServiceImpl;
import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(AemContextExtension.class)
class TruckConfiguratorBootstrapServletTest {

    private final AemContext context = new AemContext();
    private final TruckConfiguratorBootstrapServlet servlet = new TruckConfiguratorBootstrapServlet();

    @BeforeEach
    void setUp() {
        context.addModelsForClasses(TruckConfiguratorModelImpl.class);
        context.registerInjectActivateService(new ConfiguratorConfigServiceImpl());
    }

    @Test
    void testDoGetReturnsBootstrapJson() throws Exception {
        context.create().resource("/content/intl/mv-configurator",
                "sling:resourceType", TruckConfiguratorModelImpl.RESOURCE_TYPE,
                "seriesCode", "mv-series",
                "layoutVariant", "v02b"
        );
        context.currentResource("/content/intl/mv-configurator");

        servlet.doGet(context.request(), context.response());

        assertEquals(200, context.response().getStatus());
        assertEquals("application/json;charset=UTF-8", context.response().getContentType());
        assertEquals("public, max-age=300", context.response().getHeader("Cache-Control"));

        String body = context.response().getOutputAsString();
        assertTrue(body.contains("\"seriesCode\":\"mv-series\""));
        assertTrue(body.contains("\"layoutVariant\":\"v02b\""));
        assertTrue(body.contains("/graphql/execute.json/international-trucks/getTruckSeriesByCode;seriesCode=mv-series"));
    }
}
