/*
 * Copyright (c) 2021 Željko Obrenović. All rights reserved.
 */

package nl.obren.sokrates.reports.core;

import nl.obren.sokrates.common.renderingutils.ReportTheme;
import nl.obren.sokrates.common.utils.FormattingUtils;
import nl.obren.sokrates.reports.generators.explorers.AiInsightsExplorerGenerator;
import nl.obren.sokrates.reports.utils.DataImageUtils;
import nl.obren.sokrates.reports.utils.HtmlEscapeUtils;
import nl.obren.sokrates.reports.utils.HtmlTemplateUtils;
import nl.obren.sokrates.sourcecode.Link;
import nl.obren.sokrates.sourcecode.Metadata;
import nl.obren.sokrates.sourcecode.analysis.results.CodeAnalysisResults;
import nl.obren.sokrates.sourcecode.analysis.results.ContributorsAnalysisResults;
import nl.obren.sokrates.sourcecode.analysis.scores.MaintainabilityScore;
import nl.obren.sokrates.sourcecode.analysis.scores.MaintainabilityScores;
import nl.obren.sokrates.sourcecode.analysis.scores.SubScore;
import nl.obren.sokrates.sourcecode.core.CodeConfiguration;
import nl.obren.sokrates.sourcecode.core.CustomTab;
import nl.obren.sokrates.sourcecode.core.CodeConfigurationUtils;
import nl.obren.sokrates.sourcecode.filehistory.DateUtils;
import nl.obren.sokrates.sourcecode.metrics.NumericMetric;
import nl.obren.sokrates.sourcecode.stats.SourceFileAgeDistribution;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.function.Predicate;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.stream.Collectors;

import static nl.obren.sokrates.reports.landscape.statichtml.LandscapeReportGenerator.*;

public class ReportFileExporter {
    static String htmlReportsSubFolder = "html";

    public static void exportReportsIndexFile(File reportsFolder, CodeAnalysisResults analysisResults, File sokratesConfigFolder) {
        exportReportsIndexFile(reportsFolder, analysisResults, sokratesConfigFolder, AiInsightsExplorerGenerator.load(reportsFolder));
    }

    /** As above, with the AI scanner findings already loaded (their sidebar groups and tab when there are any). */
    public static void exportReportsIndexFile(File reportsFolder, CodeAnalysisResults analysisResults, File sokratesConfigFolder,
                                              AiInsightsExplorerGenerator aiInsights) {
        File htmlExportFolder = getHtmlReportsFolder(reportsFolder);
        Metadata metadata = analysisResults.getCodeConfiguration().getMetadata();
        RichTextReport indexReport = new RichTextReport(metadata.getName(), "", metadata.getLogoLink());
        if (StringUtils.isNotBlank(metadata.getDescription())) {
            indexReport.setDescription(metadata.getDescription());
        }
        List<CustomTab> customTabs = getCustomTabs(analysisResults, aiInsights);
        indexReport.setNavigation(repositoryNavigation(analysisResults, sokratesConfigFolder, aiInsights), "overview");
        addTabStrip(indexReport, customTabs);
        addOverviewTab(indexReport, analysisResults);
        addHighlightsTab(indexReport, analysisResults);
        addAnalysesTab(indexReport, analysisResults);
        addExplorerTabs(indexReport, customTabs);
        aiInsights.addTab(indexReport);
        ReportActivityTab.addActivityTab(indexReport, analysisResults);
        addVisualsAndDataTabs(indexReport, analysisResults, htmlExportFolder);
        ReportHtmlWriter.export(htmlExportFolder, indexReport, "index.html", analysisResults.getCodeConfiguration().getAnalysis().getCustomHtmlReportHeaderFragment());

        exportRootRedirect(reportsFolder);
    }

    // The index's tab strip; the sidebar (repositoryNavigation) replaces it on screen, so it is hidden
    // (sk-index-tabs) but still marks the active tab for openTab.
    private static void addTabStrip(RichTextReport indexReport, List<CustomTab> customTabs) {
        indexReport.addHtmlContent("<div class=\"tab sk-index-tabs\">");
        indexReport.addTab("overview", "Overview", true);
        indexReport.addTab("highlights", "Highlights", false);
        indexReport.addTab("quality", "Analysis Summary", false);
        indexReport.addTab("structure", "Structure", false);
        indexReport.addTab("commits", "Activity", false);
        indexReport.addTab("files", "Files", false);
        indexReport.addTab("units", "Units*", false);
        // The plain "commits" id is taken by the Activity tab above.
        indexReport.addTab("commits-explorer", "Commits", false);
        indexReport.addTab("ai-cost", "AI Cost Estimator*", false);
        indexReport.addTab("visuals", "Visuals", false);
        indexReport.addTab("data", "Data", false);
        for (int i = 0; i < customTabs.size(); i++) {
            indexReport.addTabText(customTabId(i), customTabs.get(i).getLabel(), false);
        }
        indexReport.endDiv();
    }

    private static void addOverviewTab(RichTextReport indexReport, CodeAnalysisResults analysisResults) {
        int mainLoc = analysisResults.getMainAspectAnalysisResults().getLinesOfCode();
        int mainFilesCount = analysisResults.getMainAspectAnalysisResults().getFilesCount();
        int testLoc = analysisResults.getTestAspectAnalysisResults().getLinesOfCode();
        int secondaryLoc = analysisResults.getBuildAndDeployAspectAnalysisResults().getLinesOfCode()
                + analysisResults.getGeneratedAspectAnalysisResults().getLinesOfCode()
                + analysisResults.getOtherAspectAnalysisResults().getLinesOfCode();
        int testFilesCount = analysisResults.getTestAspectAnalysisResults().getFilesCount();
        int secondaryFilesCount = analysisResults.getBuildAndDeployAspectAnalysisResults().getFilesCount()
                + analysisResults.getGeneratedAspectAnalysisResults().getFilesCount()
                + analysisResults.getOtherAspectAnalysisResults().getFilesCount();

        indexReport.startTabContentSection("overview", true);
        // The repository's own links (metadata.links) belong to the Overview, not above every index tab.
        appendLinks(indexReport, analysisResults);

        indexReport.startDiv("white-space: nowrap; overflow: hidden");

        addInfoBlockWithColor(indexReport, FormattingUtils.getSmallTextForNumberMinK(mainLoc), "lines of main code", FormattingUtils.getSmallTextForNumber(mainFilesCount) + " files", MAIN_LOC_COLOR, "main lines of code", "main", "SourceCodeOverview.html");
        addInfoBlockWithColor(indexReport, FormattingUtils.getSmallTextForNumberMinK(testLoc), "lines of test code", FormattingUtils.getSmallTextForNumber(testFilesCount) + " files", TEST_LOC_COLOR, "test code in scope", "test", "SourceCodeOverview.html");
        addInfoBlockWithColor(indexReport, FormattingUtils.getSmallTextForNumberMinK(secondaryLoc), "lines of other code", FormattingUtils.getSmallTextForNumber(secondaryFilesCount) + " files", TEST_LOC_COLOR, "build & deployment, generated, all other code in scope", "build", "SourceCodeOverview.html");
        ContributorsAnalysisResults contributorsAnalysisResults = analysisResults.getContributorsAnalysisResults();
        if (contributorsAnalysisResults.getCommitsCount() > 0) {
            SourceFileAgeDistribution lastModified = analysisResults.getFilesHistoryAnalysisResults().getOverallFileLastModifiedDistribution();
            SourceFileAgeDistribution firstChange = analysisResults.getFilesHistoryAnalysisResults().getOverallFileFirstModifiedDistribution();
            int notChanged = lastModified.getVeryHighRiskValue();
            double notChangedPerc = lastModified.getVeryHighRiskPercentage();
            int old = firstChange.getVeryHighRiskValue();
            double oldPerc = firstChange.getVeryHighRiskPercentage();
            int ageInDays = analysisResults.getFilesHistoryAnalysisResults().getAgeInDays();
            String age = ageInDays < 365 ? "<1y" : (int) Math.round(ageInDays / 365.0) + "y";
            addInfoBlockWithColor(indexReport, age, "age", FormattingUtils.formatCount(ageInDays) + " days", MAIN_LOC_FRESH_COLOR, "", "file_history", "FileAge.html");
            addInfoBlockWithColor(indexReport, FormattingUtils.getFormattedPercentage(100 - notChangedPerc) + "%", "main code touched", "1 year (" + FormattingUtils.getSmallTextForNumber(mainLoc - notChanged) + " LOC)", MAIN_LOC_FRESH_COLOR, "", "touch", "FileAge.html");
        }
        addMaintainabilityScoreBlocks(indexReport, HealthSummary.shownScores(analysisResults));
        indexReport.endDiv();
        // The per-language icons used to sit here (always "main", above the scope toggle); they now live
        // inside each scope panel of the activity table, showing that scope's languages.
        indexReport.startDiv("margin-left: 0px; margin-top: -33px; margin-bottom: 0px; padding-left: 0px; padding-bottom: 10px");
        indexReport.startDiv("");

        if (contributorsAnalysisResults.getCommitsCount() > 0) {
            ReportActivityTab.addSummaryActivityTable(analysisResults, indexReport);
        } else {
            // No git history: no activity table (and thus no per-scope panels) — still show the main
            // language icons so the Overview isn't missing them.
            addScopeLanguageIcons(indexReport, analysisResults, "main");
        }

        indexReport.endDiv();
        indexReport.endDiv();

        RuleOfThumbEstimates.add(indexReport, analysisResults);

        indexReport.endTabContentSection();
    }

    // The health tiles and the "Where to look first" hotspots (ReportHealthSection).
    private static void addHighlightsTab(RichTextReport indexReport, CodeAnalysisResults analysisResults) {
        indexReport.startTabContentSection("highlights", false);
        ReportHealthSection.add(indexReport, analysisResults);
        indexReport.endTabContentSection();
    }

    private static void addAnalysesTab(RichTextReport indexReport, CodeAnalysisResults analysisResults) {
        indexReport.startTabContentSection("quality", false);
        indexReport.addLineBreak();
        indexReport.startDiv("margin: 10px");
        summarize(indexReport, analysisResults);
        indexReport.addLineBreak();
        indexReport.endDiv();

        indexReport.endTabContentSection();
    }

    private static void addExplorerTabs(RichTextReport indexReport, List<CustomTab> customTabs) {
        // The circle-packing views lay out to the size of their frame, so Structure.html loads only when
        // its tab is first shown (data-sk-src, see sokratesShowTab), never inside a hidden tab.
        indexReport.startTabContentSection("structure", false);
        indexReport.addLineBreak();
        indexReport.addHtmlContent("<iframe data-sk-src='Structure.html' style='width: 100%; border: none; height: calc(100vh - 220px); overflow: hidden; margin-top: -12px'></iframe>");
        indexReport.endTabContentSection();

        indexReport.startTabContentSection("files", false);
        indexReport.addLineBreak();
        indexReport.addHtmlContent("<iframe src='../explorers/files-explorer.html' style='width: 100%; border: none; height: calc(100vh - 220px); overflow: hidden; margin-top: -12px'></iframe>");

        indexReport.endTabContentSection();

        indexReport.startTabContentSection("units", false);
        indexReport.addLineBreak();
        indexReport.addHtmlContent("<iframe src='../explorers/units-explorer.html' style='width: 100%; border: none; height: calc(100vh - 220px); overflow: hidden; margin-top: -12px'></iframe>");

        indexReport.endTabContentSection();

        indexReport.startTabContentSection("commits-explorer", false);
        indexReport.addLineBreak();
        indexReport.addHtmlContent("<iframe src='../explorers/commits-explorer.html' style='width: 100%; border: none; height: calc(100vh - 220px); overflow: hidden; margin-top: -12px'></iframe>");

        indexReport.endTabContentSection();

        indexReport.startTabContentSection("ai-cost", false);
        indexReport.addLineBreak();
        indexReport.addHtmlContent("<iframe data-sk-src='../explorers/ai-cost-estimator.html' style='width: 100%; border: none; height: calc(100vh - 220px); margin-top: -12px'></iframe>");

        indexReport.endTabContentSection();

        for (int i = 0; i < customTabs.size(); i++) {
            indexReport.startTabContentSection(customTabId(i), false);
            indexReport.addLineBreak();
            indexReport.addHtmlContent(customTabIframe(customTabs.get(i)));
            indexReport.endTabContentSection();
        }
    }

    private static void addVisualsAndDataTabs(RichTextReport indexReport, CodeAnalysisResults analysisResults, File htmlExportFolder) {
        indexReport.startTabContentSection("visuals", false);
        indexReport.startDiv("margin: 24px");
        ReportVisualsTab.addVisuals(indexReport, analysisResults, htmlExportFolder);
        indexReport.endDiv();
        indexReport.endTabContentSection();

        indexReport.startTabContentSection("data", false);
        indexReport.startDiv("margin: 24px");
        ReportDataTab.addData(indexReport, analysisResults);
        indexReport.endDiv();
        indexReport.endTabContentSection();
    }


    // Writes a minimal index.html at the reports root that redirects to html/index.html,
    // so opening the reports folder lands on the main report.
    private static void exportRootRedirect(File reportsFolder) {
        String target = htmlReportsSubFolder + "/index.html";
        File redirectFile = new File(reportsFolder, "index.html");
        try {
            PrintWriter out = new PrintWriter(redirectFile);
            out.println("<!DOCTYPE html>");
            out.println("<html lang=\"en\">");
            out.println("<head>");
            out.println("<meta charset=\"UTF-8\">");
            out.println("<meta http-equiv=\"refresh\" content=\"0; url=" + target + "\">");
            out.println("<title>Sokrates report</title>");
            out.println("</head>");
            out.println("<body>");
            out.println("Redirecting to <a href=\"" + target + "\">" + target + "</a>...");
            out.println("</body>");
            out.println("</html>");
            out.flush();
            out.close();
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        }
    }

    // Renders the language icons for a scope inside its activity panel (replacing the old single
    // always-main icon strip above the toggle). No-op when the scope has no extensions. The unscoped tab
    // shows "-" for the number (its files aren't analyzed, so there is no lines-of-code).
    static void addScopeLanguageIcons(RichTextReport indexReport, CodeAnalysisResults analysisResults, String scope) {
        List<NumericMetric> extensions = extensionsForScope(analysisResults, scope);
        if (extensions == null || extensions.isEmpty()) {
            return;
        }
        boolean showDash = "unscoped".equals(scope);
        StringBuilder icons = new StringBuilder("");
        addIconsForExtensions(extensions, icons, showDash);
        indexReport.addHtmlContent(icons.toString());
    }

    // The Human and AI ease of change (maintainability scores), linking to their breakdown on the Highlights tab.
    private static void addMaintainabilityScoreBlocks(RichTextReport report, MaintainabilityScores scores) {
        if (scores == null) {
            return;
        }
        addScoreBlock(report, scores.getHuman(), "for people*", "contributors");
        addScoreBlock(report, scores.getAi(), "for AI*", "bot");
    }

    private static void addScoreBlock(RichTextReport report, MaintainabilityScore score, String audienceLabel, String icon) {
        HealthSummary.Status status = HealthSummary.gradeStatus(score.getGrade());
        String color = status == HealthSummary.Status.GOOD ? "#dff3e3" : (status == HealthSummary.Status.WATCH ? "#fdf0d5" : "#fbe1e1");
        String drags = score.getSubScores().stream().filter(s -> s.getDrag() > 0)
                .sorted(Comparator.comparingDouble(SubScore::getDrag).reversed()).limit(3)
                .map(s -> s.getLabel() + String.format(Locale.US, " -%.1f", s.getDrag())).collect(Collectors.joining(", "));
        String tooltip = String.format(Locale.US, "%.1f of 10, grade %s: ease of change*", score.getValue(), score.getGrade()) + (drags.isEmpty() ? "" : "; biggest drags: " + drags)
                + (score.getCappedBy().isEmpty() ? "" : "; held down by " + score.getCappedBy())
                + (score.getCoverageText().isEmpty() ? "" : "; " + score.getCoverageText());
        // The info block's layout with the grade instead of a number (the number is in the hover text and on Highlights):
        // the A-E scale, current grade large, over a two-line label ("ease of change" / "for people*"), in the same
        // 130 x 102 card as the size cards next to it.
        String audience = score.isFullyMeasured() ? audienceLabel : audienceLabel + " (" + score.getCoverageShort() + ")";
        report.addHtmlContent("<a href='index.html#highlights' style='color: var(--sk-text, black);'>");
        report.startDiv("display: inline-block; text-align: center; margin-top: 12px; cursor: pointer;");
        report.addHtmlContent("<div style='vertical-alignment: bottom; margin: 0px; margin-bottom: -10px; z-index: 3;'>" + getIconSvg(icon, 40) + "</div>");
        report.startDiv("border-radius: 12px; cursor: pointer; margin: 12px 12px 36px 0px; display: inline-block; width: 130px; height: 102px; "
                + "z-index: 2; --sk-tint: " + color + "; background-color: var(--sk-tint); text-align: center; vertical-align: middle; "
                + "box-shadow: rgba(0, 0, 0, 0.15) 2.4px 2.4px 3.2px;", HtmlEscapeUtils.escape(tooltip));
        report.addHtmlContent("<div style='padding-top: 20px; height: 34px;'>" + ReportHealthSection.gradeScale(score.getGrade(), true) + "</div>");
        report.addHtmlContent("<div style='margin-top: 10px; color: var(--sk-text, black); font-size: 12px; line-height: 1.25;'>ease of change<br>"
                + HtmlEscapeUtils.escape(audience) + "</div>");
        report.endDiv();
        report.endDiv();
        report.addHtmlContent("</a>");
    }

    static void addInfoBlockWithColor(RichTextReport report, String mainValue, String subtitle, String extra, String color, String tooltip, String icon, String link) {
        addInfoBlockWithColor(report, mainValue, subtitle, extra, color, tooltip, icon, link, true);
    }

    // newTab false: a plain link, which the shell routes in-page when it names an index tab.
    static void addInfoBlockWithColor(RichTextReport report, String mainValue, String subtitle, String extra, String color, String tooltip, String icon, String link, boolean newTab) {
        boolean isZero = mainValue.replaceAll("<.*?>", "").replaceAll("\\%", "").equals("0");

        String style = "border-radius: 12px;cursor: pointer;";

        style += "margin: 12px 12px 12px 0px;";
        style += "display: inline-block; width: 130px; height: 102px; z-index: 2;";
        style += "--sk-tint: " + color + "; background-color: var(--sk-tint); text-align: center; vertical-align: middle; margin-bottom: 36px;";
        style += "box-shadow: rgba(0, 0, 0, 0.15) 2.4px 2.4px 3.2px;";

        String specialColor = isZero ? " color: var(--sk-text-faint, grey);" : "color: var(--sk-text, black);";
        if (newTab) {
            report.startNewTabLink(link, specialColor + "");
        } else {
            report.addHtmlContent("<a href='" + link + "' style='" + specialColor + "'>");
        }
        report.startDiv("display: inline-block; text-align: center; margin-top: 12px; cursor: pointer;");
        report.addHtmlContent("<div style='vertical-alignment: bottom; margin: 0px; margin-bottom: -10px; z-index: 3;" + (isZero ? "opacity: 0.4;" : "") + "'>" + getIconSvg(icon, 40) + "</div>");
        report.startDiv(style, tooltip);
        report.addHtmlContent("<div style='font-size: 40px; margin-top: 12px;" + specialColor + "'>" + mainValue + "</div>");
        report.addHtmlContent("<div style='color: var(--sk-text-muted, #434343); font-size: 12px;" + specialColor + "'>" + subtitle + "</div>");
        report.addHtmlContent("<div style='margin-top: 4px; color: var(--sk-text-muted, #434343); font-size: 11px;'>" + extra + "</div>");
        report.endDiv();
        report.endDiv();
        report.endNewTabLink();
    }

    private static void addInfoBlockWithColorWithIcon(RichTextReport report, String mainValue, String subtitle, String extra, String color, String tooltip, String icon) {
        String style = "border-radius: 12px;";

        style += "margin: 12px 12px 12px 0px;";
        style += "display: inline-block; width: 130px; height: 93px;";
        style += "--sk-tint: " + color + "; background-color: var(--sk-tint); text-align: center; vertical-align: middle; margin-bottom: 36px;";

        report.startDiv(style, tooltip);
        String specialColor = mainValue.equals("<b>0</b>") ? " color: grey;" : "";
        report.addHtmlContent("<div style='font-size: 40px; margin-top: 10px;" + specialColor + "'>" + mainValue + "</div>");
        report.addHtmlContent("<div style='color: var(--sk-text-muted, #434343); font-size: 12px;" + specialColor + "'>" + subtitle + "</div>");
        report.addHtmlContent("<div style='color: var(--sk-text-muted, #434343); font-size: 11px;color: grey'>" + extra + "</div>");
        report.endDiv();
    }

    // Renders the per-extension language icons for a given extension list. The number line shows the
    // extension's lines of code, unless showDash is true (the unscoped tab, whose files aren't analyzed
    // and have no LOC) — then it shows "-". First/biggest gets a larger icon. No-op (empty div) when
    // there are no extensions.
    private static void addIconsForExtensions(List<NumericMetric> extensions, StringBuilder summary, boolean showDash) {
        summary.append("<div style='margin-bottom: 20px; white-space: nowrap; overflow: hidden;'>");
        boolean first[] = {true};
        extensions.stream().limit(16).forEach(ext -> {
            String lang = ext.getName().toUpperCase().replace("*.", "").trim();
            int value = ext.getValue().intValue();
            int fontSize = 20;
            int width = (first[0] ? value >= 1000 ? 64 : 65 : value >= 1000 ? 42 : 43);
            String numberLine = showDash ? "-" : FormattingUtils.getSmallTextForNumberMinK(value);
            summary.append("<div style='width: " + width + "px; text-align: center; display: inline-block; border-radius: 5px; padding: 8px; margin-right: 4px;'>"
                    + (first[0] ? DataImageUtils.getLangDataImageDiv64(lang) : DataImageUtils.getLangDataImageDiv42(lang))
                    + "<div style='margin-top: 3px; font-size: " + fontSize + "px'>" + numberLine + "</div>"
                    + "<div style='font-size: 10px; white-space: no-wrap; overflow: hidden; color: grey;'>" + HtmlEscapeUtils.escape(lang.toLowerCase()) + "</div>"
                    + "</div>");
            first[0] = false;
        });
        summary.append("</div>");
    }

    // The per-extension list backing a scope's language icons:
    //  - main/test/build/generated/other: that aspect's lines-of-code per extension.
    //  - "All": the union of ALL analyzed scopes' LOC per extension (unscoped excluded — those files
    //    aren't analyzed, so they carry no LOC and would distort the union).
    //  - "unscoped": the residual git-history extensions with distinct file counts (rendered with "-"
    //    for the number, since these files are never analyzed).
    private static List<NumericMetric> extensionsForScope(CodeAnalysisResults analysisResults, String scope) {
        switch (scope) {
            case "main":
                return analysisResults.getMainAspectAnalysisResults().getLinesOfCodePerExtension();
            case "test":
                return analysisResults.getTestAspectAnalysisResults().getLinesOfCodePerExtension();
            case "build":
                return analysisResults.getBuildAndDeployAspectAnalysisResults().getLinesOfCodePerExtension();
            case "generated":
                return analysisResults.getGeneratedAspectAnalysisResults().getLinesOfCodePerExtension();
            case "other":
                return analysisResults.getOtherAspectAnalysisResults().getLinesOfCodePerExtension();
            case "unscoped":
                return analysisResults.getContributorsAnalysisResults().getUnscopedExtensionFileCounts();
            default: // "All": union of analyzed scopes, by LOC desc
                return unionAnalyzedExtensions(analysisResults);
        }
    }

    // Merges the per-extension LOC across all analyzed scopes (main/test/build/generated/other) into a
    // single extension->total-LOC list, ordered by LOC descending. Backs the "All" tab's language icons.
    private static List<NumericMetric> unionAnalyzedExtensions(CodeAnalysisResults analysisResults) {
        Map<String, Integer> locByExtension = new LinkedHashMap<>();
        for (String scope : new String[]{"main", "test", "build", "generated", "other"}) {
            for (NumericMetric ext : extensionsForScope(analysisResults, scope)) {
                locByExtension.merge(ext.getName(), ext.getValue().intValue(), Integer::sum);
            }
        }
        List<NumericMetric> result = new ArrayList<>();
        locByExtension.forEach((name, loc) -> result.add(new NumericMetric(name, loc)));
        result.sort((a, b) -> b.getValue().intValue() - a.getValue().intValue());
        return result;
    }

    public static String getDetailsIcon() {
        return getIconSvg("details", 22);
    }

    private static void summarize(RichTextReport indexReport, CodeAnalysisResults analysisResults) {
        new SummaryUtils().summarize(analysisResults, indexReport);
    }

    private static void appendLinks(RichTextReport report, CodeAnalysisResults analysisResults) {
        List<Link> links = analysisResults.getCodeConfiguration().getMetadata().getLinks();
        if (links.size() > 0) {
            report.startDiv("font-size: 70%; margin-top: 0px; margin-bottom: 14px; margin-top: -2px; margin-left: 0;");
            links.forEach(link -> {
                if (links.indexOf(link) > 0) {
                    report.addHtmlContent(" | ");
                }
                report.startDiv("display: inline-block; padding: 4px 6px; border-radius: 999px; background-color: var(--sk-surface-3, #f4f4f4);");
                report.addNewTabLink(link.getLabel() + "&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON_EXTRA_SMALL, link.getHref());
                report.endDiv();
            });
            report.endDiv();
        }
    }

    static File getHtmlReportsFolder(File reportsFolder) {
        File htmlExportFolder = new File(reportsFolder, htmlReportsSubFolder);
        htmlExportFolder.mkdirs();
        return htmlExportFolder;
    }

    public static String getIconSvg(String icon) {
        return getIconSvg(icon, 80);
    }

    public static String getIconSvg(String icon, int size) {
        String svg = ReportTheme.adaptiveIcon(HtmlTemplateUtils.getResource("/icons/" + icon + ".svg"));
        svg = svg.replaceAll("height='.*?'", "height='" + size + "px'");
        svg = svg.replaceAll("width='.*?'", "width='" + size + "px'");
        return svg;
    }

    /**
     * The configured custom tabs, without one that embeds the sokrates-skills' standalone explorer
     * (ai-insights/index.html, which the skills used to suggest adding) when the report shows the AI
     * findings itself: that page has its own sidebar, so it would repeat the AI Insights items as a second menu.
     */
    static List<CustomTab> getCustomTabs(CodeAnalysisResults analysisResults, AiInsightsExplorerGenerator aiInsights) {
        List<CustomTab> tabs = new ArrayList<>();
        CodeConfiguration configuration = analysisResults.getCodeConfiguration();
        if (configuration != null && configuration.getCustomTabs() != null) {
            configuration.getCustomTabs().stream().filter(tab -> tab != null && tab.isValid())
                    .filter(tab -> aiInsights == null || aiInsights.isEmpty() || !embedsStandaloneAiExplorer(tab))
                    .forEach(tabs::add);
        }
        return tabs;
    }

    static boolean embedsStandaloneAiExplorer(CustomTab tab) {
        String link = tab.getIframeLink() == null ? "" : tab.getIframeLink().trim().split("[?#]")[0];
        return link.equals(AiInsightsExplorerGenerator.INSIGHTS_FOLDER + "/index.html")
                || link.endsWith("/" + AiInsightsExplorerGenerator.INSIGHTS_FOLDER + "/index.html");
    }

    static String customTabId(int index) {
        // Ids must not clash with the built-in tab ids (overview, quality, commits, files, ...)
        return "custom-tab-" + (index + 1);
    }

    /**
     * The custom tab's iframe link for "Open in new tab": http(s) or relative links only (the link comes
     * from the configuration; a javascript: or data: URL gets no link). Null when not safe or blank.
     */
    static String customTabLink(String iframeLink) {
        if (StringUtils.isBlank(iframeLink)) {
            return null;
        }
        String link = iframeLink.trim();
        String scheme = link.matches("^[A-Za-z][A-Za-z0-9+.-]*:.*") ? link.substring(0, link.indexOf(':')).toLowerCase() : "";
        return scheme.isEmpty() || scheme.equals("http") || scheme.equals("https") ? link : null;
    }

    // "Embedded from <host>" for an absolute link, "Embedded page" otherwise.
    static String customTabSubtitle(String link) {
        if (link != null) {
            try {
                String host = new java.net.URI(link).getHost();
                if (StringUtils.isNotBlank(host)) {
                    return "Embedded from " + host;
                }
            } catch (java.net.URISyntaxException e) {
                // not a parsable URI: fall through to the generic subtitle
            }
        }
        return "Embedded page";
    }

    static String customTabIframe(CustomTab tab) {
        String link = customTabLink(tab.getIframeLink());
        if (link == null) {
            // Same rule as the "Open in new tab" link: a javascript: or data: URL is not embedded.
            return "<p style='color: var(--sk-text-muted); margin: 20px'>This tab's link is not an http(s) or relative URL, so it is not embedded.</p>";
        }
        return "<iframe src='" + HtmlEscapeUtils.escape(link) + "' style='width: 100%; border: none; height: calc(100vh - 220px); overflow: hidden;'></iframe>";
    }

    private static void addExplorerFragment(RichTextReport indexReport, String explorer[]) {
        indexReport.addHtmlContent("<div class='group' style='padding: 10px; margin: 10px; width: 180px; height: 200px; text-align: center; display: inline-block'>");

        indexReport.startDiv("font-size:90%; color:deepskyblue");
        indexReport.addHtmlContent("Interactive Explorer");
        indexReport.endDiv();

        indexReport.startDiv("padding: 20px;");
        indexReport.addHtmlContent(ReportConstants.REPORT_SVG_ICON);
        indexReport.endDiv();

        indexReport.startDiv("font-size:100%; color: var(--sk-link, blue); ");
        indexReport.addHtmlContent("<b><a style='text-decoration: none' href=\"../explorers/" + explorer[0] + "\">" + explorer[1] + "</a></b>");
        indexReport.endDiv();

        indexReport.startDiv("margin-top: 10px; font-size: 90%; color: lightgrey");
        SimpleDateFormat format = new SimpleDateFormat("yyyy.MM.dd");
        indexReport.addHtmlContent(format.format(new Date()));
        indexReport.endDiv();

        indexReport.addHtmlContent("</div>");
    }

    /** What the overview can link to: the flags the report list depends on. */
    private static final class ReportAvailability {
        final boolean mainExists, history, duplication, dependencies, concerns, controls, units, findings;

        ReportAvailability(CodeAnalysisResults analysisResults, File sokratesConfigFolder) {
            CodeConfiguration config = analysisResults.getCodeConfiguration();
            mainExists = analysisResults.getMainAspectAnalysisResults().getFilesCount() > 0;
            history = mainExists && config.getFileHistoryAnalysis().filesHistoryImportPathExists(sokratesConfigFolder);
            duplication = mainExists && !analysisResults.skipDuplicationAnalysis();
            dependencies = mainExists && !config.getAnalysis().isSkipDependencies();
            concerns = mainExists && config.countAllConcernsDefinitions() > 1;
            controls = mainExists && config.getGoalsAndControls().size() > 0;
            units = mainExists && analysisResults.getUnitsAnalysisResults().getTotalNumberOfUnits() > 0;
            File findingsFile = CodeConfigurationUtils.getDefaultSokratesFindingsFile(sokratesConfigFolder);
            findings = findingsFile.exists() && FileUtils.sizeOf(findingsFile) > 10;
        }
    }

    /** A report link: file (blank = not available, shown greyed), label, icon, and when it is listed. */
    private static final class ReportEntry {
        final String file, label, icon;
        final Predicate<ReportAvailability> when;

        ReportEntry(String file, String label, String icon, Predicate<ReportAvailability> when) {
            this.file = file;
            this.label = label;
            this.icon = icon;
            this.when = when;
        }
    }

    // The available reports, in display order, followed by the greyed placeholders of what is not available.
    private static final List<ReportEntry> REPORT_ENTRIES = Arrays.asList(
            new ReportEntry("SourceCodeOverview.html", "Code Volume", "codebase", a -> true),
            new ReportEntry("Duplication.html", "Duplication", "duplication", a -> a.duplication),
            new ReportEntry("FileSize.html", "File Size", "file_size", a -> a.mainExists),
            new ReportEntry("FileComplexity.html", "File Complexity*", "conditional", a -> a.units),
            new ReportEntry("FileAge.html", "File Age & Freshness", "file_history", a -> a.history),
            new ReportEntry("FileChurn.html", "File Churn", "change", a -> a.history),
            new ReportEntry("Commits.html", "Commits", "commits", a -> a.history),
            new ReportEntry("Contributors.html", "Contributors", "contributors", a -> a.history),
            new ReportEntry("UnitSize.html", "Unit Size*", "unit_size", a -> a.units),
            new ReportEntry("ConditionalComplexity.html", "Unit Complexity*", "conditional", a -> a.units),
            new ReportEntry("Components.html", "Logical Components", "code_organization", a -> a.mainExists),
            new ReportEntry("FileTemporalDependencies.html", "Temporal Dependencies", "temporal_dependency", a -> a.mainExists && a.history),
            new ReportEntry("ComponentsAndDependencies.html", "Static Dependencies*", "dependencies", a -> a.mainExists && a.dependencies),
            new ReportEntry("FeaturesOfInterest.html", "Features of Interest", "cross_cutting_concerns", a -> a.concerns),
            new ReportEntry("Controls.html", "Goals & Controls", "goal", a -> a.controls),
            new ReportEntry("Metrics.html", "All Metrics", "metrics", a -> true),
            new ReportEntry("", "Components and Dependencies", "dependencies", a -> !a.mainExists && a.dependencies),
            new ReportEntry("", "Components", "dependencies", a -> !a.mainExists && !a.dependencies),
            new ReportEntry("", "Duplication", "duplication", a -> !a.duplication),
            new ReportEntry("", "File Size", "file_size", a -> !a.mainExists),
            new ReportEntry("", "File Complexity", "conditional", a -> !a.units),
            new ReportEntry("", "File Age & Freshness", "file_history", a -> !a.history),
            new ReportEntry("", "File Churn", "change", a -> !a.history),
            new ReportEntry("", "Temporal Dependencies", "temporal_dependency", a -> !a.history),
            new ReportEntry("", "Contributors", "contributors", a -> !a.history),
            new ReportEntry("", "Unit Size", "unit_size", a -> !a.units),
            new ReportEntry("", "Conditional Complexity", "conditional", a -> !a.units),
            new ReportEntry("ComponentsAndDependencies.html", "Component Dependencies*", "dependencies", a -> !a.dependencies),
            new ReportEntry("", "Features of Interest", "cross_cutting_concerns", a -> !a.concerns),
            new ReportEntry("", "Goals & Controls", "goal", a -> !a.controls));

    // Sidebar icon (ReportNavigation) per analysis report.
    private static final Map<String, String> NAVIGATION_ICONS = new HashMap<>();

    static {
        NAVIGATION_ICONS.put("SourceCodeOverview.html", "code");
        NAVIGATION_ICONS.put("Components.html", "components");
        NAVIGATION_ICONS.put("ComponentsAndDependencies.html", "dependencies");
        NAVIGATION_ICONS.put("FileTemporalDependencies.html", "temporal");
        NAVIGATION_ICONS.put("Duplication.html", "duplication");
        NAVIGATION_ICONS.put("FileSize.html", "size");
        NAVIGATION_ICONS.put("FileComplexity.html", "file_complexity");
        NAVIGATION_ICONS.put("FileAge.html", "age");
        NAVIGATION_ICONS.put("FileChurn.html", "churn");
        NAVIGATION_ICONS.put("Commits.html", "commits");
        NAVIGATION_ICONS.put("Contributors.html", "contributors");
        NAVIGATION_ICONS.put("UnitSize.html", "units");
        NAVIGATION_ICONS.put("ConditionalComplexity.html", "complexity");
        NAVIGATION_ICONS.put("FeaturesOfInterest.html", "features");
        NAVIGATION_ICONS.put("Metrics.html", "metrics");
        NAVIGATION_ICONS.put("Controls.html", "controls");
        NAVIGATION_ICONS.put("Notes.html", "notes");
    }

    /**
     * The sidebar shared by the index and every analysis report of a repository: the index tabs (as
     * <code>index.html#&lt;tab&gt;</code> links, routed in-page on the index; the file, unit and commit
     * explorers in their own "Explorers" group, Visuals and Data in a closing "Index" group) and the available analysis
     * reports, in the order of the Analyses tab. A report page's active id is its file name.
     */
    public static ReportNavigation repositoryNavigation(CodeAnalysisResults analysisResults, File sokratesConfigFolder) {
        return repositoryNavigation(analysisResults, sokratesConfigFolder, null);
    }

    /** As above, plus the AI Insights groups (after the analyses, before Index) when aiInsights has findings. */
    public static ReportNavigation repositoryNavigation(CodeAnalysisResults analysisResults, File sokratesConfigFolder,
                                                       AiInsightsExplorerGenerator aiInsights) {
        Metadata metadata = analysisResults.getCodeConfiguration().getMetadata();
        ReportNavigation navigation = new ReportNavigation(metadata.getName(), "index.html#overview");
        String generatedOn = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        String referenceDate = new SimpleDateFormat("yyyy-MM-dd").format(DateUtils.getCalendar().getTime());
        navigation.setGeneratedOn(generatedOn, referenceDate.equals(generatedOn) ? null : referenceDate);
        ReportNavigation.Group report = navigation.addGroup("At a Glance");
        String overviewSubtitle = StringUtils.isNotBlank(metadata.getDescription())
                ? metadata.getDescription() : "Size, age and recent activity of the codebase.";
        report.addTabItem("overview", "At a Glance", "index.html#overview", "overview", overviewSubtitle);
        // The Overview's header shows the configured name and logo; "At a Glance" and its icon when there are none.
        navigation.setPageTitle("overview", metadata.getName());
        navigation.setPageIcon("overview", metadata.getLogoLink());
        report.addTabItem("structure", "Structure", "index.html#structure", "structure",
                "The codebase as nested circles: folders and files sized by lines of code, colored by scope or risk.");
        report.addTabItem("commits", "Activity", "index.html#commits", "activity",
                "Commits, contributors and code churn over time, per year, month, week and day.");
        report.addTabItem("highlights", "Highlights", "index.html#highlights", "highlights",
                "Headline numbers, scores and the files to look at first.");
        List<CustomTab> customTabs = getCustomTabs(analysisResults, aiInsights);
        for (int i = 0; i < customTabs.size(); i++) {
            String link = customTabLink(customTabs.get(i).getIframeLink());
            report.addTabItem(customTabId(i), customTabs.get(i).getLabel(), "index.html#" + customTabId(i), "custom",
                    customTabSubtitle(link), link);
        }
        ReportNavigation.Group explorers = navigation.addGroup("Explorers");
        explorers.addTabItem("files", "File Explorer", "index.html#files", "files",
                "Search, filter and sort all files by size, history and contributors.");
        explorers.addTabItem("units", "Unit Explorer*", "index.html#units", "units",
                "Search, filter and sort the units (functions, methods) by size and complexity.");
        explorers.addTabItem("commits-explorer", "Commit Explorer", "index.html#commits-explorer", "commits",
                "Browse the commits and see which files each one changed.");
        explorers.addTabItem("ai-cost", "AI Cost Estimator*", "index.html#ai-cost", "cost",
                "*An educational tool, not an exact estimate: how AI coding costs build up, and where your levers to control them are.");
        ReportNavigation.Group analyses = navigation.addGroup("Analyses");
        analyses.setCollapsed(true);
        analyses.addTabItem("quality", "Analysis Overview", "index.html#quality", "analyses",
                "A short summary of every analysis, with links to the full reports.");
        for (String[] entry : getReportsList(analysisResults, sokratesConfigFolder)) {
            if (StringUtils.isNotBlank(entry[0])) {
                analyses.addItem(entry[0], entry[1], entry[0], NAVIGATION_ICONS.get(entry[0]));
            }
        }
        if (aiInsights != null) {
            aiInsights.addNavigation(navigation);
        }
        ReportNavigation.Group index = navigation.addGroup("Index");
        index.addTabItem("visuals", "Visuals", "index.html#visuals", "visuals",
                "Interactive visualizations of files, components, contributors and dependencies.");
        index.addTabItem("data", "Data", "index.html#data", "data",
                "The raw analysis data behind the reports, to download or reuse.");
        return navigation;
    }

    private static List<String[]> getReportsList(CodeAnalysisResults analysisResults, File sokratesConfigFolder) {
        ReportAvailability availability = new ReportAvailability(analysisResults, sokratesConfigFolder);
        List<String[]> list = new ArrayList<>();
        for (ReportEntry entry : REPORT_ENTRIES) {
            if (entry.when.test(availability)) {
                list.add(new String[]{entry.file, entry.label, entry.icon});
            }
        }
        return list;
    }

    private static String[][] getExplorersList() {
        return new String[][]{
                {"MainFiles.html", "Files"},
                {"Units.html", "Units"},
                {"Duplicates.html", "Duplicates"},
                {"Dependencies.html", "Dependencies"}
        };
    }
}
