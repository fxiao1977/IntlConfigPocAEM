package com.internationalmotors.configurator.core.models.impl;

import com.internationalmotors.configurator.core.models.TruckConfiguratorModel;
import com.internationalmotors.configurator.core.services.impl.ConfiguratorConfigServiceImpl;
import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(AemContextExtension.class)
class TruckConfiguratorModelImplTest {

    private final AemContext context = new AemContext();

    @BeforeEach
    void setUp() {
        context.addModelsForClasses(TruckConfiguratorModelImpl.class);
        context.registerInjectActivateService(new ConfiguratorConfigServiceImpl());
    }

    @Test
    void testAuthoredPropertiesOverrideDefaults() {
        context.create().resource("/content/intl/configurator",
                "sling:resourceType", TruckConfiguratorModelImpl.RESOURCE_TYPE,
                "seriesCode", "hv-series",
                "layoutVariant", "volvo-split",
                "dynamicMediaBaseUrlOverride", "https://s7d1.scene7.com/is/image/CustomAccount/",
                "enableInterior360", false
        );
        context.currentResource("/content/intl/configurator");

        TruckConfiguratorModel model = context.request().adaptTo(TruckConfiguratorModel.class);
        assertNotNull(model);
        assertEquals("hv-series", model.getSeriesCode());
        assertEquals("volvo-split", model.getLayoutVariant());
        assertEquals("https://s7d1.scene7.com/is/image/CustomAccount", model.getDynamicMediaBaseUrl());
        assertEquals(
                "/graphql/execute.json/international-trucks/getTruckSeriesByCode;seriesCode=hv-series",
                model.getPersistedQueryUrl()
        );
        assertFalse(model.isEnableInterior360());
        assertFalse(model.isEmpty());
        assertEquals(TruckConfiguratorModelImpl.RESOURCE_TYPE, model.getExportedType());
    }

    @Test
    void testFallbackToServiceDefaults() {
        context.create().resource("/content/intl/default-configurator",
                "sling:resourceType", TruckConfiguratorModelImpl.RESOURCE_TYPE
        );
        context.currentResource("/content/intl/default-configurator");

        TruckConfiguratorModel model = context.request().adaptTo(TruckConfiguratorModel.class);
        assertNotNull(model);
        assertEquals("mv-series", model.getSeriesCode());
        assertEquals("v02b", model.getLayoutVariant());
        assertEquals("https://s7d1.scene7.com/is/image/InternationalMotors", model.getDynamicMediaBaseUrl());
        assertTrue(model.isEnableInterior360());
    }
}
