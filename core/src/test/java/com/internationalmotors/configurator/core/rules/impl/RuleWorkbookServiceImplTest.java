package com.internationalmotors.configurator.core.rules.impl;

import com.internationalmotors.configurator.core.models.impl.TruckConfiguratorModelImpl;
import com.internationalmotors.configurator.core.rules.RuleValidationResult;
import com.internationalmotors.configurator.core.rules.RuleWorkbookService;
import com.internationalmotors.configurator.core.services.impl.ConfiguratorConfigServiceImpl;
import com.internationalmotors.configurator.core.servlets.TruckRulesServlet;
import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;
import org.apache.sling.api.resource.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(AemContextExtension.class)
class RuleWorkbookServiceImplTest {

    private final AemContext context = new AemContext();
    private RuleWorkbookServiceImpl service;

    @BeforeEach
    void setUp() {
        service = context.registerInjectActivateService(new RuleWorkbookServiceImpl());
        context.registerInjectActivateService(new ConfiguratorConfigServiceImpl());
        context.addModelsForClasses(TruckConfiguratorModelImpl.class);
    }

    @Test
    void testValidWorkbookCompilesPersistsAndServesViaServlet() throws Exception {
        byte[] xlsxBytes = buildSampleValidWorkbook();
        String assetPath = RuleWorkbookService.RULES_ROOT_PATH + "/mv-series-rules.xlsx";
        createDamXlsxAsset(assetPath, xlsxBytes);

        RuleValidationResult result = service.processDamWorkbook(context.resourceResolver(), assetPath);

        assertTrue(result.isValid(), "Expected valid workbook, got errors: " + result.getErrors());
        assertEquals("mv-series", result.getSeriesCode());
        assertEquals(6, result.getRuleCount());
        assertNotNull(result.getCompiledJson());

        Resource metadata = context.resourceResolver().getResource(assetPath + "/jcr:content/metadata");
        assertNotNull(metadata);
        assertEquals("VALID", metadata.getValueMap().get("intl:ruleStatus", String.class));

        String persistedJson = service.getCompiledRulesJson(context.resourceResolver(), "mv-series");
        assertNotNull(persistedJson);
        assertTrue(persistedJson.contains("\"seriesCode\" : \"mv-series\""));
        assertTrue(persistedJson.contains("\"target\" : \"aero\""));

        // Verify TruckRulesServlet returns the compiled JSON
        TruckRulesServlet servlet = context.registerInjectActivateService(new TruckRulesServlet());
        context.create().resource("/content/intl/mv",
                "sling:resourceType", TruckConfiguratorModelImpl.RESOURCE_TYPE,
                "seriesCode", "mv-series"
        );
        context.currentResource("/content/intl/mv");
        context.request().setMethod("GET");
        servlet.service(context.request(), context.response());

        assertEquals(200, context.response().getStatus());
        assertTrue(context.response().getOutputAsString().contains("\"vocationDownstream\""));
    }

    @Test
    void testInvalidDagViolationRejectedWithoutOverwritingGoodJson() throws Exception {
        // First publish a valid workbook
        String assetPath = RuleWorkbookService.RULES_ROOT_PATH + "/mv-series-rules.xlsx";
        createDamXlsxAsset(assetPath, buildSampleValidWorkbook());
        RuleValidationResult initial = service.processDamWorkbook(context.resourceResolver(), assetPath);
        assertTrue(initial.isValid());
        String goodJson = service.getCompiledRulesJson(context.resourceResolver(), "mv-series");

        // Now upload a broken workbook with a backward DAG constraint (aero constraining vocation)
        Map<String, List<List<String>>> badSheets = new LinkedHashMap<>();
        badSheets.put("00_Waterfall_Step_Order", List.of(
                List.of("step_order", "dimension"),
                List.of("1", "vocation"),
                List.of("2", "powertrain"),
                List.of("3", "aero")
        ));
        badSheets.put("01_Vocation_Downstream", List.of(
                List.of("vocation", "powertrains", "axles", "interiorTrims"),
                List.of("delivery", "isb6p7,isl9", "4x2,6x4", "base,mid,premium")
        ));
        badSheets.put("02_Conditional_Rules", List.of(
                List.of("when_conditions", "target_dimension", "allow_values"),
                List.of("aero=full_aero", "vocation", "tractor")
        ));

        String badAssetPath = RuleWorkbookService.RULES_ROOT_PATH + "/mv-series-rules-bad.xlsx";
        createDamXlsxAsset(badAssetPath, buildXlsx(badSheets));
        RuleValidationResult invalid = service.validateAndCompile("mv-series", new ByteArrayInputStream(buildXlsx(badSheets)));

        assertFalse(invalid.isValid());
        assertTrue(invalid.getErrors().stream().anyMatch(e -> e.contains("DAG violation")));

        // Process bad workbook under the same series name and verify goodJson is preserved
        context.resourceResolver().delete(context.resourceResolver().getResource(assetPath));
        createDamXlsxAsset(assetPath, buildXlsx(badSheets));
        RuleValidationResult failedUpload = service.processDamWorkbook(context.resourceResolver(), assetPath);
        assertFalse(failedUpload.isValid());

        Resource metadata = context.resourceResolver().getResource(assetPath + "/jcr:content/metadata");
        assertEquals("INVALID", metadata.getValueMap().get("intl:ruleStatus", String.class));
        assertEquals(goodJson, service.getCompiledRulesJson(context.resourceResolver(), "mv-series"));
    }

    @Test
    void testRealBusinessMvSeriesRulesWorkbookValidatesAndCompilesCleanly() throws Exception {
        try (var stream = getClass().getResourceAsStream("/mv-series-rules.xlsx")) {
            assertNotNull(stream, "Test fixture /mv-series-rules.xlsx must exist");
            RuleValidationResult result = service.validateAndCompile("mv-series", stream);

            assertTrue(result.isValid(), "Expected real MV workbook to pass validation, got errors: " + result.getErrors());
            assertEquals("mv-series", result.getSeriesCode());
            assertTrue(result.getRuleCount() >= 55, "Expected all 59+ MV rules to compile, got: " + result.getRuleCount());
            assertNotNull(result.getCompiledJson());
            assertTrue(result.getCompiledJson().contains("\"02_Chassis_Packaging\""));
            assertTrue(result.getCompiledJson().contains("\"03_Aero_Rules\""));
            assertTrue(result.getCompiledJson().contains("\"04_Bumper_Radar\""));
            assertTrue(result.getCompiledJson().contains("\"fueltank\""));
            assertTrue(result.getCompiledJson().contains("\"radar\""));
        }
    }

    private void createDamXlsxAsset(String assetPath, byte[] bytes) {
        context.create().resource(assetPath, "jcr:primaryType", "dam:Asset");
        context.create().resource(assetPath + "/jcr:content", "jcr:primaryType", "dam:AssetContent");
        context.create().resource(assetPath + "/jcr:content/metadata", "jcr:primaryType", "nt:unstructured");
        context.create().resource(assetPath + "/jcr:content/renditions", "jcr:primaryType", "nt:folder");
        context.create().resource(assetPath + "/jcr:content/renditions/original", "jcr:primaryType", "nt:file");
        context.create().resource(assetPath + "/jcr:content/renditions/original/jcr:content",
                "jcr:primaryType", "nt:resource",
                "jcr:mimeType", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "jcr:data", new ByteArrayInputStream(bytes)
        );
    }

    private byte[] buildSampleValidWorkbook() throws IOException {
        Map<String, List<List<String>>> sheets = new LinkedHashMap<>();
        sheets.put("00_Waterfall_Step_Order", List.of(
                List.of("step_order", "dimension"),
                List.of("1", "vocation"),
                List.of("2", "powertrain"),
                List.of("3", "axles"),
                List.of("4", "cabtype"),
                List.of("5", "aero"),
                List.of("6", "interiorTrim")
        ));
        sheets.put("01_Vocation_Downstream", List.of(
                List.of("vocation", "powertrains", "axles", "interiorTrims"),
                List.of("delivery", "isb6p7,isl9,electric", "4x2,6x4", "base,mid,premium"),
                List.of("snow_plow", "isb6p7,isl9", "4x2", "base,mid"),
                List.of("tractor", "isl9,isb6p7", "6x4,4x2", "base,mid,premium")
        ));
        sheets.put("02_Conditional_Rules", List.of(
                List.of("when_conditions", "target_dimension", "allow_values"),
                List.of("powertrain=electric", "axles", "4x2"),
                List.of("vocation=tractor", "cabtype", "day,ext"),
                List.of("vocation=tractor;cabtype=day", "aero", "none,roof_fairing,full_aero")
        ));
        return buildXlsx(sheets);
    }

    private byte[] buildXlsx(Map<String, List<List<String>>> sheets) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            StringBuilder wbSheets = new StringBuilder();
            StringBuilder rels = new StringBuilder();
            int idx = 1;
            for (Map.Entry<String, List<List<String>>> entry : sheets.entrySet()) {
                wbSheets.append("<sheet name=\"").append(entry.getKey())
                        .append("\" sheetId=\"").append(idx)
                        .append("\" r:id=\"rId").append(idx).append("\"/>");
                rels.append("<Relationship Id=\"rId").append(idx)
                        .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\"")
                        .append(" Target=\"worksheets/sheet").append(idx).append(".xml\"/>");

                StringBuilder sheetXml = new StringBuilder();
                sheetXml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
                        .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
                int r = 1;
                for (List<String> row : entry.getValue()) {
                    sheetXml.append("<row r=\"").append(r).append("\">");
                    int c = 0;
                    for (String val : row) {
                        char col = (char) ('A' + c);
                        sheetXml.append("<c r=\"").append(col).append(r).append("\" t=\"inlineStr\"><is><t>")
                                .append(escapeXml(val)).append("</t></is></c>");
                        c++;
                    }
                    sheetXml.append("</row>");
                    r++;
                }
                sheetXml.append("</sheetData></worksheet>");
                addZipEntry(zos, "xl/worksheets/sheet" + idx + ".xml", sheetXml.toString());
                idx++;
            }

            String workbookXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                    + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                    + "<sheets>" + wbSheets + "</sheets></workbook>";
            addZipEntry(zos, "xl/workbook.xml", workbookXml);

            String relsXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + rels + "</Relationships>";
            addZipEntry(zos, "xl/_rels/workbook.xml.rels", relsXml);
        }
        return baos.toByteArray();
    }

    private void addZipEntry(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
