package com.internationalmotors.configurator.core.servlets;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.internationalmotors.configurator.core.models.TruckConfiguratorModel;
import com.internationalmotors.configurator.core.models.impl.TruckConfiguratorModelImpl;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.propertytypes.ServiceDescription;

import javax.servlet.Servlet;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resource-type-bound JSON servlet exposing runtime bootstrap parameters
 * for the International Trucks Configurator frontend.
 */
@Component(service = { Servlet.class })
@SlingServletResourceTypes(
        resourceTypes = TruckConfiguratorModelImpl.RESOURCE_TYPE,
        methods = HttpConstants.METHOD_GET,
        selectors = "bootstrap",
        extensions = "json"
)
@ServiceDescription("International Trucks Configurator Bootstrap JSON Servlet")
public class TruckConfiguratorBootstrapServlet extends SlingSafeMethodsServlet {

    private static final long serialVersionUID = 1L;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    protected void doGet(final SlingHttpServletRequest request, final SlingHttpServletResponse response)
            throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "public, max-age=300");

        final TruckConfiguratorModel model = request.adaptTo(TruckConfiguratorModel.class);
        if (model == null) {
            response.setStatus(SlingHttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.getWriter().write("{\"error\":\"Unable to adapt TruckConfiguratorModel\"}");
            return;
        }

        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("seriesCode", model.getSeriesCode());
        payload.put("layoutVariant", model.getLayoutVariant());
        payload.put("graphqlEndpoint", model.getGraphqlEndpoint());
        payload.put("persistedQueryUrl", model.getPersistedQueryUrl());
        payload.put("dynamicMediaBaseUrl", model.getDynamicMediaBaseUrl());
        payload.put("frontendAppUrl", model.getFrontendAppUrl());
        payload.put("enableInterior360", model.isEnableInterior360());

        OBJECT_MAPPER.writeValue(response.getWriter(), payload);
    }
}
