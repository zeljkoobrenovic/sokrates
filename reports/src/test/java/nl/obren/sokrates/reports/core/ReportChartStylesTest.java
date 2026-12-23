package nl.obren.sokrates.reports.core;

import nl.obren.sokrates.reports.generators.statichtml.ContributorsReportUtils;
import nl.obren.sokrates.reports.generators.statichtml.HistoryPerLanguageGenerator;
import nl.obren.sokrates.sourcecode.analysis.results.HistoryPerExtension;
import nl.obren.sokrates.sourcecode.contributors.ContributionTimeSlot;
import nl.obren.sokrates.sourcecode.filehistory.DateUtils;
import nl.obren.sokrates.sourcecode.threshold.Thresholds;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ReportChartStylesTest {

    @Test
    void everyClassOfTheChartsHasARuleInTheReportHeader() {
        RichTextReport report = new RichTextReport("", "");
        ContributionTimeSlot active = new ContributionTimeSlot("2026", Thresholds.defaultCommitFilesCountThresholds());
        active.setCommitsCount(4);
        active.setAiCoAuthoredCommitsCount(1);
        active.setContributorsCount(2);
        active.setLinesAdded(100);
        active.setLinesDeleted(40);
        ContributionTimeSlot empty = new ContributionTimeSlot("2025", Thresholds.defaultCommitFilesCountThresholds());
        ContributorsReportUtils.addContributorsPerTimeSlot(report, new ArrayList<>(Arrays.asList(active, empty)), 20, true, true, 8, false);

        HistoryPerExtension current = new HistoryPerExtension("java", DateUtils.getYear(DateUtils.getAnalysisDate()), 3);
        current.setLinesAdded(10);
        HistoryPerExtension old = new HistoryPerExtension("java", "2010", 3);
        List<HistoryPerExtension> history = Arrays.asList(current, old);
        HistoryPerLanguageGenerator.getInstanceCommits(history).addHistoryPerLanguage(report);
        HistoryPerLanguageGenerator.getInstanceContributors(history).addHistoryPerLanguage(report);
        HistoryPerLanguageGenerator.getInstanceChurn(history, null).addHistoryPerLanguage(report);

        String html = report.getRichTextFragments().stream().map(RichTextFragment::getFragment).collect(Collectors.joining("\n"));
        Set<String> classes = new TreeSet<>();
        Matcher matcher = Pattern.compile("<(?:td|div|p|tr)\\b[^<>]*? class='([^']*)'").matcher(html);
        while (matcher.find()) {
            classes.addAll(Arrays.asList(matcher.group(1).split(" ")));
        }

        assertTrue(classes.containsAll(Arrays.asList("sk-slot", "sk-slot-off", "sk-zero", "sk-bar-risk5", "sk-bar-ai", "sk-churn-up", "sk-ext", "sk-ext-old")), classes.toString());
        List<String> missing = classes.stream()
                .filter(name -> !Pattern.compile("\\." + Pattern.quote(name) + "[ ,{]").matcher(ReportConstants.REPORTS_HTML_HEADER).find())
                .collect(Collectors.toList());
        assertEquals(List.of(), missing, "classes without a CSS rule");
    }

    @Test
    void theFilesPerCommitBarHasItsHoverTextOnce() {
        RichTextReport report = new RichTextReport("", "");
        ContributionTimeSlot slot = new ContributionTimeSlot("2026", Thresholds.defaultCommitFilesCountThresholds());
        slot.setCommitsCount(4);
        ContributorsReportUtils.addContributorsPerTimeSlot(report, new ArrayList<>(List.of(slot)), 20, true, true, 8, false);

        String html = report.getRichTextFragments().stream().map(RichTextFragment::getFragment).collect(Collectors.joining());
        String title = "title='2026: " + slot.getFileUpdatesCount() + "\n\n" + slot.getFileUpdatesCountStats().getDescription() + "'";
        assertEquals(2, html.split(Pattern.quote(title), -1).length, "one hover text");
        assertTrue(html.contains("<div " + title + "><div class='sk-bar sk-bar-risk1'></div><div class='sk-bar sk-bar-risk2'></div>"), html);
    }

    @Test
    void aBarOfOnePixelNeedsNoInlineHeight() {
        assertEquals("", ReportChartStyles.barHeight(1));
        assertEquals(" style='height:0px'", ReportChartStyles.barHeight(0));
        assertEquals(" style='height:65px'", ReportChartStyles.barHeight(65));
    }
}
