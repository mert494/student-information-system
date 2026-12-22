package com.example.sis.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

/** Build-evidence check for #53; neither a unit test nor an HTTP application test. */
class HttpContractReportGuard {
    @Test
    void requiresSuccessfulExecutedHttpTests() throws Exception {
        String configured = System.getProperty("http.contract.reportsDirectory");
        assertTrue(configured != null && !configured.isBlank(), "HTTP report directory is not configured");
        Path reports = Path.of(configured);
        HttpEvidenceInventory.verify(reports, Path.of(System.getProperty("http.contract.inventory")),
                System.getProperty("http.contract.buildToken"));
        assertTrue(Files.isDirectory(reports, LinkOption.NOFOLLOW_LINKS),
                "HTTP report guard FAILED: missing current-build report directory: " + reports);

        List<Path> xml;
        try (var entries = Files.list(reports)) {
            xml = entries.filter(p -> p.getFileName().toString().startsWith("TEST-")
                    && p.getFileName().toString().endsWith(".xml")).sorted().toList();
        }
        assertTrue(!xml.isEmpty(), "HTTP report guard FAILED: no current-build XML reports");
        int executed = 0;
        for (Path report : xml) {
            executed = Math.addExact(executed, validate(report));
        }
        assertTrue(executed > 0, "HTTP report guard FAILED: zero HTTP tests executed (all skipped or disabled)");
    }

    private static int validate(Path report) throws Exception {
        assertTrue(Files.isRegularFile(report, LinkOption.NOFOLLOW_LINKS) && Files.size(report) > 0,
                "HTTP report guard FAILED: empty or non-regular report: " + report);
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        Element suite;
        try (var input = Files.newInputStream(report)) {
            suite = factory.newDocumentBuilder().parse(input).getDocumentElement();
        } catch (Exception invalid) {
            fail("HTTP report guard FAILED: malformed XML report: " + report, invalid);
            return 0;
        }
        assertEquals("testsuite", suite.getTagName(), "HTTP report guard FAILED: unexpected report root");
        String name = suite.getAttribute("name");
        assertTrue(name.endsWith("HttpIT") && report.getFileName().toString().equals("TEST-" + name + ".xml"),
                "HTTP report guard FAILED: report does not identify an HTTP suite: " + report);

        int tests = count(suite, "tests");
        int skipped = count(suite, "skipped");
        int failures = count(suite, "failures");
        int errors = count(suite, "errors");
        var cases = suite.getElementsByTagName("testcase");
        assertEquals(tests, cases.getLength(), "HTTP report guard FAILED: inconsistent testcase count");
        int actualSkipped = 0;
        int actualFailures = 0;
        int actualErrors = 0;
        for (int i = 0; i < cases.getLength(); i++) {
            Element test = (Element) cases.item(i);
            assertEquals(name, test.getAttribute("classname"), "HTTP report guard FAILED: foreign testcase");
            assertTrue(!test.getAttribute("name").isBlank(), "HTTP report guard FAILED: unnamed testcase");
            actualSkipped += test.getElementsByTagName("skipped").getLength();
            actualFailures += test.getElementsByTagName("failure").getLength();
            actualErrors += test.getElementsByTagName("error").getLength();
        }
        assertEquals(skipped, actualSkipped, "HTTP report guard FAILED: inconsistent skipped count");
        assertEquals(failures, actualFailures, "HTTP report guard FAILED: inconsistent failure count");
        assertEquals(errors, actualErrors, "HTTP report guard FAILED: inconsistent error count");
        assertTrue(skipped <= tests, "HTTP report guard FAILED: skipped count exceeds tests");
        assertEquals(0, failures + errors, "HTTP report guard FAILED: reported HTTP failures or errors");
        int disabled = suite.hasAttribute("disabled") ? count(suite, "disabled") : 0;
        assertEquals(0, skipped + disabled + suite.getElementsByTagName("disabled").getLength(),
                "HTTP report guard FAILED: skipped or disabled HTTP tests are not allowed");
        return tests;
    }

    private static int count(Element suite, String attribute) {
        String value = suite.getAttribute(attribute);
        assertTrue(value.matches("[0-9]+"), "HTTP report guard FAILED: invalid " + attribute + " count");
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException invalid) {
            return fail("HTTP report guard FAILED: invalid " + attribute + " count", invalid);
        }
    }
}
