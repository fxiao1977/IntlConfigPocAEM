package com.internationalmotors.configurator.core.rules;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Lightweight, zero-external-dependency OpenXML (.xlsx) reader suitable for AEMaaCS OSGi bundles.
 */
public final class XlsxSheetReader {

    private XlsxSheetReader() {
    }

    public static Map<String, List<List<String>>> readSheets(final InputStream inputStream) throws IOException {
        final Map<String, byte[]> entries = unzipEntries(inputStream);
        final List<String> sharedStrings = parseSharedStrings(entries.get("xl/sharedStrings.xml"));
        final Map<String, String> relTargets = parseRelationships(entries.get("xl/_rels/workbook.xml.rels"));
        final Map<String, String> sheetPaths = parseWorkbookSheets(entries.get("xl/workbook.xml"), relTargets);

        final Map<String, List<List<String>>> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> sheet : sheetPaths.entrySet()) {
            final byte[] sheetBytes = entries.get(sheet.getValue());
            if (sheetBytes != null) {
                result.put(sheet.getKey(), parseSheetRows(sheetBytes, sharedStrings));
            }
        }
        return result;
    }

    private static Map<String, byte[]> unzipEntries(final InputStream inputStream) throws IOException {
        final Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(inputStream)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    final ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    final byte[] buffer = new byte[4096];
                    int read;
                    while ((read = zis.read(buffer)) != -1) {
                        baos.write(buffer, 0, read);
                    }
                    entries.put(entry.getName(), baos.toByteArray());
                }
                zis.closeEntry();
            }
        }
        return entries;
    }

    private static Document parseXml(final byte[] bytes) throws IOException {
        try {
            final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setNamespaceAware(true);
            final DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new ByteArrayInputStream(bytes));
        } catch (Exception e) {
            throw new IOException("Failed to parse OpenXML entry", e);
        }
    }

    private static List<String> parseSharedStrings(final byte[] bytes) throws IOException {
        final List<String> strings = new ArrayList<>();
        if (bytes == null) {
            return strings;
        }
        final Document doc = parseXml(bytes);
        final NodeList siNodes = doc.getElementsByTagNameNS("*", "si");
        for (int i = 0; i < siNodes.getLength(); i++) {
            final Element si = (Element) siNodes.item(i);
            final NodeList tNodes = si.getElementsByTagNameNS("*", "t");
            final StringBuilder sb = new StringBuilder();
            for (int j = 0; j < tNodes.getLength(); j++) {
                sb.append(tNodes.item(j).getTextContent());
            }
            strings.add(sb.toString());
        }
        return strings;
    }

    private static Map<String, String> parseRelationships(final byte[] bytes) throws IOException {
        final Map<String, String> rels = new HashMap<>();
        if (bytes == null) {
            return rels;
        }
        final Document doc = parseXml(bytes);
        final NodeList relNodes = doc.getElementsByTagNameNS("*", "Relationship");
        for (int i = 0; i < relNodes.getLength(); i++) {
            final Element el = (Element) relNodes.item(i);
            final String id = el.getAttribute("Id");
            String target = el.getAttribute("Target");
            if (!target.startsWith("xl/")) {
                target = "xl/" + target.replaceFirst("^/+", "");
            }
            rels.put(id, target);
        }
        return rels;
    }

    private static Map<String, String> parseWorkbookSheets(
            final byte[] bytes,
            final Map<String, String> relTargets) throws IOException {
        final Map<String, String> sheets = new LinkedHashMap<>();
        if (bytes == null) {
            return sheets;
        }
        final Document doc = parseXml(bytes);
        final NodeList sheetNodes = doc.getElementsByTagNameNS("*", "sheet");
        for (int i = 0; i < sheetNodes.getLength(); i++) {
            final Element el = (Element) sheetNodes.item(i);
            final String name = el.getAttribute("name");
            String relId = el.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
            if (relId == null || relId.isEmpty()) {
                relId = el.getAttribute("r:id");
            }
            final String target = relTargets.get(relId);
            if (target != null) {
                sheets.put(name, target);
            }
        }
        return sheets;
    }

    private static List<List<String>> parseSheetRows(final byte[] bytes, final List<String> sharedStrings)
            throws IOException {
        final List<List<String>> rows = new ArrayList<>();
        final Document doc = parseXml(bytes);
        final NodeList rowNodes = doc.getElementsByTagNameNS("*", "row");
        for (int i = 0; i < rowNodes.getLength(); i++) {
            final Element rowEl = (Element) rowNodes.item(i);
            final NodeList cellNodes = rowEl.getElementsByTagNameNS("*", "c");
            final List<String> rowValues = new ArrayList<>();
            for (int j = 0; j < cellNodes.getLength(); j++) {
                final Element cell = (Element) cellNodes.item(j);
                final String ref = cell.getAttribute("r");
                final int colIndex = columnRefToIndex(ref);
                while (rowValues.size() < colIndex) {
                    rowValues.add("");
                }
                rowValues.add(extractCellValue(cell, sharedStrings));
            }
            rows.add(rowValues);
        }
        return rows;
    }

    private static String extractCellValue(final Element cell, final List<String> sharedStrings) {
        final String type = cell.getAttribute("t");
        if ("inlineStr".equals(type)) {
            final NodeList tNodes = cell.getElementsByTagNameNS("*", "t");
            return tNodes.getLength() > 0 ? tNodes.item(0).getTextContent().trim() : "";
        }
        final NodeList vNodes = cell.getElementsByTagNameNS("*", "v");
        if (vNodes.getLength() == 0) {
            return "";
        }
        final String raw = vNodes.item(0).getTextContent().trim();
        if ("s".equals(type)) {
            try {
                final int idx = Integer.parseInt(raw);
                return idx >= 0 && idx < sharedStrings.size() ? sharedStrings.get(idx).trim() : "";
            } catch (NumberFormatException ignored) {
                return "";
            }
        }
        return raw;
    }

    private static int columnRefToIndex(final String cellRef) {
        if (cellRef == null || cellRef.isEmpty()) {
            return 0;
        }
        int col = 0;
        for (int i = 0; i < cellRef.length(); i++) {
            final char c = cellRef.charAt(i);
            if (Character.isLetter(c)) {
                col = col * 26 + (Character.toUpperCase(c) - 'A' + 1);
            } else {
                break;
            }
        }
        return Math.max(0, col - 1);
    }
}
