package com.jobpilot.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.StringReader;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Personio public Recruiting XML feed connector.
 * Uses https://{company}.jobs.personio.de/xml (or configured baseUrl + /xml).
 */
@Component
public class PersonioJobSourceConnector extends AbstractJobSourceConnector {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public PersonioJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        super(jobSourceRestTemplate, minimumRequestInterval);
    }

    @Override
    public String sourceType() {
        return "PERSONIO";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        String baseUrl = resolveBaseUrl(source);
        String xmlUrl = baseUrl + "/xml";
        String xml = getText(xmlUrl);
        Document doc = parseXmlSafely(xml);
        NodeList positions = doc.getElementsByTagName("position");
        List<JsonNode> records = new ArrayList<>(positions.getLength());
        for (int i = 0; i < positions.getLength(); i++) {
            Element element = (Element) positions.item(i);
            ObjectNode node = MAPPER.createObjectNode();
            putChild(node, element, "id");
            putChild(node, element, "subcompany");
            putChild(node, element, "office");
            putChild(node, element, "department");
            putChild(node, element, "recruitingCategory");
            putChild(node, element, "name");
            putChild(node, element, "employmentType");
            putChild(node, element, "seniority");
            putChild(node, element, "schedule");
            putChild(node, element, "createdAt");
            node.put("baseUrl", baseUrl);

            StringBuilder description = new StringBuilder();
            NodeList descNodes = element.getElementsByTagName("jobDescription");
            for (int j = 0; j < descNodes.getLength(); j++) {
                Element descEl = (Element) descNodes.item(j);
                String sectionTitle = childText(descEl, "name");
                String sectionValue = childText(descEl, "value");
                if (sectionValue != null && !sectionValue.isBlank()) {
                    if (sectionTitle != null && !sectionTitle.isBlank()) {
                        description.append(sectionTitle).append(": ");
                    }
                    description.append(sectionValue).append(" ");
                }
            }
            node.put("description", description.toString().trim());
            records.add(node);
        }
        return new JobSourcePage(records, null);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String id = required(text(record, "id"), "id");
        String title = required(text(record, "name"), "name");
        String company = firstText(record, "subcompany");
        if (company == null || company.isBlank()) {
            company = source.companyName();
        }
        String baseUrl = firstText(record, "baseUrl");
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = resolveBaseUrl(source);
        }
        String jobUrl = baseUrl + "/job/" + id;
        String schedule = text(record, "schedule");
        String employment = normalizeEmployment(
                schedule != null && !schedule.isBlank() ? schedule : text(record, "employmentType"));
        String department = firstText(record, "department", "recruitingCategory");
        String description = plainText(firstText(record, "description"));
        if (description.isBlank()) {
            description = title;
        }

        return new JobListing(
                id,
                title,
                company,
                text(record, "office"),
                description,
                "UNKNOWN",
                employment,
                jobUrl,
                jobUrl,
                parseInstant(text(record, "createdAt")),
                rawRecord(record),
                department,
                null,
                null,
                null,
                null);
    }

    @Override
    public String nextPageCursor(JobSourcePage page, String currentCursor) {
        return null;
    }

    private static String resolveBaseUrl(ConfiguredJobSource source) {
        if (source.baseUrl() != null && !source.baseUrl().isBlank()) {
            return source.baseUrl().trim().replaceAll("/+$", "");
        }
        String board = required(source.boardIdentifier(), "boardIdentifier");
        return "https://" + board + ".jobs.personio.de";
    }

    private static Document parseXmlSafely(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (Exception exception) {
            throw new SourceApiException("Could not parse Personio XML feed", exception);
        }
    }

    private static void putChild(ObjectNode target, Element parent, String tag) {
        String value = childText(parent, tag);
        if (value != null) {
            target.put(tag, value);
        }
    }

    private static String childText(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes.getLength() == 0) {
            return null;
        }
        String text = nodes.item(0).getTextContent();
        return text == null ? null : text.trim();
    }
}
