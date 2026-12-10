package com.internationalmotors.configurator.core.servlets;

import com.internationalmotors.configurator.core.models.TruckConfiguratorModel;
import com.internationalmotors.configurator.core.models.impl.TruckConfiguratorModelImpl;
import com.internationalmotors.configurator.core.rules.RuleWorkbookService;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.propertytypes.ServiceDescription;

import javax.servlet.Servlet;
import java.io.IOException;

/**
 * Returns the compiled unidirectional waterfall JSON rules for a truck series
 * so the React frontend can dynamically filter allowed options.
 */
@Component(service = { Servlet.class })
@SlingServletResourceTypes(
        resourceTypes = TruckConfiguratorModelImpl.RESOURCE_TYPE,
        methods = HttpConstants.METHOD_GET,
        selectors = "rules",
        extensions = "json"
)
@ServiceDescription("International Trucks Configurator Compiled Rules JSON Servlet")
public class TruckRulesServlet extends SlingSafeMethodsServlet {

    private static final long serialVersionUID = 1L;

    @Reference
    private RuleWorkbookService ruleWorkbookService;

    @Override
    protected void doGet(final SlingHttpServletRequest request, final SlingHttpServletResponse response)
            throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        String seriesCode = request.getParameter("seriesCode");
        if (StringUtils.isBlank(seriesCode)) {
            final TruckConfiguratorModel model = request.adaptTo(TruckConfiguratorModel.class);
            seriesCode = model != null ? model.getSeriesCode() : "mv-series";
        }

        final String compiledJson = ruleWorkbookService.getCompiledRulesJson(request.getResourceResolver(), seriesCode);
        if (compiledJson == null) {
            response.setStatus(SlingHttpServletResponse.SC_NOT_FOUND);
            response.getWriter().write("{\"error\":\"Compiled rules not found for series\",\"seriesCode\":\""
                    + StringUtils.replace(seriesCode, "\"", "") + "\"}");
            return;
        }

        response.setHeader("Cache-Control", "public, max-age=300");
        response.getWriter().write(compiledJson);
    }
}
