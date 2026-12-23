package nl.obren.sokrates.reports.generators.statichtml;

import nl.obren.sokrates.reports.core.RichTextReport;
import nl.obren.sokrates.sourcecode.analysis.results.HistoryPerExtension;
import nl.obren.sokrates.sourcecode.filehistory.DateUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class HistoryPerLanguageGeneratorTest {
    private String dateParam;

    @BeforeEach
    void setUp() {
        dateParam = DateUtils.getDateParam();
        DateUtils.setDateParam("2026-12-01");
    }

    @AfterEach
    void tearDown() {
        DateUtils.setDateParam(dateParam);
    }

    private static HistoryPerExtension history(String extension, String slot, int commits, int added, int deleted, String... contributors) {
        HistoryPerExtension history = new HistoryPerExtension(extension, slot, commits);
        history.setLinesAdded(added);
        history.setLinesDeleted(deleted);
        history.getContributors().addAll(Arrays.asList(contributors));
        return history;
    }

    private static List<HistoryPerExtension> data() {
        return Arrays.asList(
                history("md", "2026", 1, 2, 1, "a@x"),
                history("java", "2026", 3, 10, 4, "a@x", "b@x"),
                history("JAVA", "2026", 2, 5, 0, "c@x"),
                history("java", "2024", 7, 70, 30, "a@x"));
    }

    private static String render(HistoryPerLanguageGenerator generator) {
        RichTextReport report = new RichTextReport("", "");
        generator.addHistoryPerLanguage(report);
        return report.getRichTextFragments().stream().map(f -> f.getFragment()).collect(Collectors.joining());
    }

    @Test
    void sumsCellsIgnoringTheCaseOfTheExtension() {
        String html = render(HistoryPerLanguageGenerator.getInstanceCommits(data(), new ArrayList<>(Arrays.asList("md", "java"))));

        assertTrue(html.contains("java 2026: 5"), html);
        assertTrue(html.contains("java 2024: 7"));
        assertFalse(html.contains("java 2025"), "a year without changes is an empty cell");
        assertTrue(html.indexOf("java 2026") < html.indexOf("md 2026"), "most active extension of the latest slots first");
    }

    @Test
    void drawsTheValueOfItsMode() {
        String contributors = render(HistoryPerLanguageGenerator.getInstanceContributors(data(), new ArrayList<>(Arrays.asList("java", "md"))));
        String churn = render(HistoryPerLanguageGenerator.getInstanceChurn(data(), new ArrayList<>(Arrays.asList("java", "md"))));

        assertTrue(contributors.contains("java 2026: 3"), contributors);
        assertTrue(churn.contains("java 2026: +15 / -4 lines"), churn);
        assertTrue(churn.contains("java 2024: +70 / -30 lines"));
        assertFalse(churn.contains("java 2025"));
    }
}
