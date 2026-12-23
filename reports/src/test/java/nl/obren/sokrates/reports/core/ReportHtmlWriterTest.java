package nl.obren.sokrates.reports.core;

import nl.obren.sokrates.reports.utils.DataImageUtils;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class ReportHtmlWriterTest {
    @TempDir
    File folder;

    @Test
    void storesARepeatedLanguageIconOnceInTheHead() throws IOException {
        RichTextReport report = new RichTextReport("Report", "report.html");
        for (int i = 0; i < 5; i++) {
            report.addHtmlContent(DataImageUtils.getLangDataImageDiv30("java"));
        }

        ReportHtmlWriter.export(folder, report, "report.html", "");

        String html = FileUtils.readFileToString(new File(folder, "report.html"), UTF_8);
        String image = DataImageUtils.getLangDataImage("java");
        assertTrue(html.contains(image));
        assertEquals(html.indexOf(image), html.lastIndexOf(image));
        assertTrue(html.indexOf(image) < html.indexOf("</head>"));
        assertEquals(6, html.split("class='sk-lang-icon sk-lang-icon-Java'", -1).length, "five references");
    }
}
