/*
 * Copyright (c) 2021 Željko Obrenović. All rights reserved.
 */

package nl.obren.sokrates.reports.landscape.statichtml;

import nl.obren.sokrates.common.io.JsonMapper;
import nl.obren.sokrates.common.renderingutils.ReportTheme;
import nl.obren.sokrates.common.renderingutils.VisualizationItem;
import nl.obren.sokrates.common.renderingutils.VisualizationTemplate;
import nl.obren.sokrates.common.renderingutils.charts.Palette;
import nl.obren.sokrates.common.utils.FormattingUtils;
import nl.obren.sokrates.common.utils.ProcessingStopwatch;
import nl.obren.sokrates.common.utils.RegexUtils;
import nl.obren.sokrates.reports.utils.HtmlEscapeUtils;
import nl.obren.sokrates.reports.charts.SimpleOneBarChart;
import nl.obren.sokrates.reports.core.ReportNavigation;
import nl.obren.sokrates.reports.core.RichTextReport;
import nl.obren.sokrates.reports.core.RuleOfThumbEstimates;
import nl.obren.sokrates.common.io.JsonGenerator;
import nl.obren.sokrates.common.renderingutils.ExplorerTemplate;
import java.util.HashMap;
import nl.obren.sokrates.reports.generators.explorers.AiCostEstimatorData;
import nl.obren.sokrates.reports.generators.explorers.AiCostEstimatorGenerator;
import nl.obren.sokrates.reports.landscape.ai.AiCostEstimatorAggregator;
import nl.obren.sokrates.reports.landscape.ai.AiInsightsAggregator;
import nl.obren.sokrates.reports.landscape.ai.AiInsightsLandscapeExport;
import nl.obren.sokrates.reports.landscape.data.LandscapeDataExport;
import nl.obren.sokrates.reports.landscape.statichtml.repositories.LandscapeRepositoriesTagsMatrixReport;
import nl.obren.sokrates.reports.landscape.statichtml.repositories.LandscapeRepositoriesTagsReport;
import nl.obren.sokrates.reports.landscape.statichtml.repositories.TagMap;
import nl.obren.sokrates.reports.landscape.utils.CorrelationDiagramGenerator;
import nl.obren.sokrates.reports.landscape.utils.ExtractStringListValue;
import nl.obren.sokrates.reports.landscape.utils.Force3DGraphExporter;
import nl.obren.sokrates.reports.landscape.utils.LandscapeGeneratorUtils;
import nl.obren.sokrates.reports.utils.*;
import nl.obren.sokrates.sourcecode.Link;
import nl.obren.sokrates.sourcecode.Metadata;
import nl.obren.sokrates.sourcecode.contributors.ContributionTimeSlot;
import nl.obren.sokrates.sourcecode.contributors.Contributor;
import nl.obren.sokrates.sourcecode.dependencies.ComponentDependency;
import nl.obren.sokrates.sourcecode.filehistory.DateUtils;
import nl.obren.sokrates.sourcecode.githistory.CommitsPerExtension;
import nl.obren.sokrates.sourcecode.landscape.*;
import nl.obren.sokrates.sourcecode.landscape.analysis.ContributorRepositories;
import nl.obren.sokrates.sourcecode.landscape.analysis.LandscapeAnalysisResults;
import nl.obren.sokrates.sourcecode.landscape.analysis.LandscapeAnalysisResultsReadData;
import nl.obren.sokrates.sourcecode.landscape.analysis.RepositoryAnalysisResults;
import nl.obren.sokrates.sourcecode.metrics.NumericMetric;
import nl.obren.sokrates.sourcecode.stats.RiskDistributionStats;
import nl.obren.sokrates.sourcecode.stats.SourceFileAgeDistribution;
import nl.obren.sokrates.sourcecode.threshold.Thresholds;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;

public class LandscapeReportGenerator {
    public static final String DEPENDENCIES_ICON = ReportTheme.adaptiveIcon("\n" +
            "<svg height='100px' width='100px'  fill=\"#000000\" xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" version=\"1.1\" x=\"0px\" y=\"0px\" viewBox=\"0 0 48 48\" enable-background=\"new 0 0 48 48\" xml:space=\"preserve\"><path d=\"M12,19.666v6.254l1.357-1.357c0.391-0.391,1.023-0.391,1.414,0s0.391,1.023,0,1.414l-3.064,3.064  c-0.195,0.195-0.451,0.293-0.707,0.293s-0.512-0.098-0.707-0.293l-3.064-3.064c-0.391-0.391-0.391-1.023,0-1.414  s1.023-0.391,1.414,0L10,25.92v-6.254c0-0.552,0.448-1,1-1S12,19.114,12,19.666z M28.334,36H22.08l1.357-1.357  c0.391-0.391,0.391-1.023,0-1.414s-1.023-0.391-1.414,0l-3.064,3.064c-0.391,0.391-0.391,1.023,0,1.414l3.064,3.064  c0.195,0.195,0.451,0.293,0.707,0.293s0.512-0.098,0.707-0.293c0.391-0.391,0.391-1.023,0-1.414L22.08,38h6.254c0.553,0,1-0.447,1-1  S28.887,36,28.334,36z M37,18.666c-0.553,0-1,0.448-1,1v6.254l-1.357-1.357c-0.391-0.391-1.023-0.391-1.414,0s-0.391,1.023,0,1.414  l3.064,3.064c0.195,0.195,0.451,0.293,0.707,0.293s0.512-0.098,0.707-0.293l3.064-3.064c0.391-0.391,0.391-1.023,0-1.414  s-1.023-0.391-1.414,0L38,25.92v-6.254C38,19.114,37.553,18.666,37,18.666z M31.58,16.421c-0.391-0.391-1.023-0.391-1.414,0  L18.127,28.458v-1.92c0-0.553-0.448-1-1-1s-1,0.447-1,1v4.334c0,0.13,0.027,0.26,0.077,0.382c0.101,0.245,0.296,0.439,0.541,0.541  c0.122,0.051,0.251,0.077,0.382,0.077h4.333c0.552,0,1-0.447,1-1s-0.448-1-1-1h-1.919L31.58,17.835  C31.971,17.444,31.971,16.812,31.58,16.421z M16.334,37c0,2.941-2.393,5.334-5.334,5.334S5.666,39.941,5.666,37  S8.059,31.666,11,31.666S16.334,34.059,16.334,37z M14.334,37c0-1.838-1.496-3.334-3.334-3.334S7.666,35.162,7.666,37  S9.162,40.334,11,40.334S14.334,38.838,14.334,37z M42.334,37c0,2.941-2.393,5.334-5.334,5.334S31.666,39.941,31.666,37  s2.393-5.334,5.334-5.334S42.334,34.059,42.334,37z M40.334,37c0-1.838-1.496-3.334-3.334-3.334S33.666,35.162,33.666,37  s1.496,3.334,3.334,3.334S40.334,38.838,40.334,37z M5.666,11c0-2.941,2.393-5.334,5.334-5.334S16.334,8.059,16.334,11  S13.941,16.334,11,16.334S5.666,13.941,5.666,11z M7.666,11c0,1.838,1.496,3.334,3.334,3.334s3.334-1.496,3.334-3.334  S12.838,7.666,11,7.666S7.666,9.162,7.666,11z M31.666,11c0-2.941,2.393-5.334,5.334-5.334S42.334,8.059,42.334,11  S39.941,16.334,37,16.334S31.666,13.941,31.666,11z M33.666,11c0,1.838,1.496,3.334,3.334,3.334s3.334-1.496,3.334-3.334  S38.838,7.666,37,7.666S33.666,9.162,33.666,11z\"></path></svg>");

    public static final int RECENT_THRESHOLD_DAYS = 30;
    public static final String OVERVIEW_TAB_ID = "overview";
    public static final String STRUCTURE_TAB_ID = "structure";
    public static final String SUB_LANDSCAPES_TAB_ID = "sub-landscapes";
    public static final String REPOSITORIES_TAB_ID = "repositories";
    // A tab without a tab button: only repositories.html, full height, opened by the Repositories sub-items.
    public static final String REPOSITORIES_LIST_TAB_ID = "repositories-list";
    // The same for contributors-report.html, opened by the Contributors sub-items.
    public static final String CONTRIBUTORS_LIST_TAB_ID = "contributors-list";

    public static final String CONTRIBUTORS_TAB_ID = "contributors";
    public static final String ACTIVITY_TAB_ID = "activity";
    public static final String TOPOLOGIES_TAB_ID = "topologies";
    public static final String DATA_TAB_ID = "data";
    private static final String AI_INSIGHTS_TAB_ID = "ai-insights";
    public static final String AI_INSIGHTS_FILE_NAME = "ai-insights.html";
    private static final String AI_COST_TAB_ID = "ai-cost";
    public static final String TEAMS_TAB_ID = "teams";
    public static final String CUSTOM_TAB_ID_PREFIX = "custom_tab_";
    public static final String CONTRIBUTORS_30_D = "contributors_30d_";
    public static final String COMMITS_30_D = "commits_30d_";
    public static final String MAIN_LOC = "main_loc_";
    private static final Log LOG = LogFactory.getLog(LandscapeReportGenerator.class);
    public static final String DEVELOPER_SVG_ICON = ReportTheme.adaptiveIcon("<svg width=\"16pt\" height=\"16pt\" version=\"1.1\" viewBox=\"0 0 100 100\" xmlns=\"http://www.w3.org/2000/svg\">\n" +
            " <g>\n" +
            "  <path d=\"m82 61.801-14-14c-2.1016-2.1016-4.8008-3.1992-7.8008-3.1992h-20.398c-2.8984 0-5.6992 1.1016-7.8008 3.1992l-14 14c-1.3008 1.3008-2 3.1016-2 4.8984 0 1.8984 0.69922 3.6016 2 5l3.8984 3.8984c1.3008 1.3008 3.1016 2.1016 5 2.1016 1.8984 0 3.6016-0.69922 4.8984-2.1016l1.6016-1.6016v10c0 3.8984 3.1016 7 7 7h19.102c3.8984 0 7-3.1016 7-7v-9.9961l1.6016 1.6016c1.3008 1.3008 3.1016 2.1016 5 2.1016 1.8984 0 3.6016-0.69922 4.8984-2.1016l3.8984-3.8984c2.8008-2.8047 2.8008-7.2031 0.10156-9.9023zm-4.3008 5.5977-3.8984 3.8984c-0.39844 0.39844-1 0.39844-1.3984 0l-6.6992-6.6992c-0.89844-0.89844-2.1016-1.1016-3.3008-0.69922-1.1016 0.5-1.8984 1.6016-1.8984 2.8008l-0.003906 17.301c0 0.60156-0.39844 1-1 1h-19c-0.60156 0-1-0.39844-1-1v-17.301c0-1.1992-0.69922-2.3008-1.8984-2.8008-0.39844-0.19922-0.80078-0.19922-1.1016-0.19922-0.80078 0-1.6016 0.30078-2.1016 0.89844l-6.6992 6.6992c-0.39844 0.39844-1 0.39844-1.3984 0l-3.8984-3.8984c-0.39844-0.39844-0.39844-1 0-1.3984l14-14c0.89844-0.89844 2.1992-1.5 3.5-1.5h20.5c1.3008 0 2.6016 0.5 3.5 1.5l14 14c0.19922 0.19922 0.30078 0.39844 0.30078 0.69922-0.003906 0.30078-0.30469 0.5-0.50391 0.69922z\"></path>\n" +
            "  <path d=\"m50 42.102c9.1016 0 16.5-7.3984 16.5-16.5 0-9.2031-7.3984-16.602-16.5-16.602s-16.5 7.3984-16.5 16.5c0 9.1992 7.3984 16.602 16.5 16.602zm0-27.102c5.8008 0 10.5 4.6992 10.5 10.5s-4.6992 10.602-10.5 10.602-10.5-4.6992-10.5-10.5c0-5.8008 4.6992-10.602 10.5-10.602z\"></path>\n" +
            " </g>\n" +
            "</svg>");
    public static final String TEAM_SVG_ICON = ReportTheme.adaptiveIcon("<svg width=\"14pt\" height=\"14pt\" version=\"1.1\" viewBox=\"0 0 100 100\" xmlns=\"http://www.w3.org/2000/svg\">\n" +
            " <path d=\"m27.75 13.996c-0.33203-10.332-15.305-10.332-15.637 0 0.33594 10.324 15.293 10.328 15.637 0z\"/>\n" +
            " <path d=\"m28.844 21.113-0.48438-0.15625c-2.0703 2.5234-5.1641 3.9883-8.4297 3.9883-3.2656 0-6.3594-1.4648-8.4297-3.9883l-0.48438 0.15625c-2.7812 0.93359-4.6602 3.5391-4.6602 6.4727v2.7227c0.003906 1.6914 1.375 3.0625 3.0664 3.0625h21.016c1.6914 0 3.0625-1.3711 3.0664-3.0625v-2.7227c0-2.9336-1.8789-5.5391-4.6602-6.4727z\"/>\n" +
            " <path d=\"m27.75 74.141c-0.33203-10.332-15.305-10.332-15.637 0l-0.003906-0.003906c0.027344 4.3008 3.5195 7.7734 7.8203 7.7734 4.3008 0 7.793-3.4727 7.8203-7.7695z\"/>\n" +
            " <path d=\"m28.844 81.254-0.48438-0.15625c-2.082 2.5078-5.1719 3.9609-8.4297 3.9609-3.2578 0-6.3477-1.4531-8.4297-3.9609-3.0195 0.78516-5.1328 3.5078-5.1445 6.6289v2.7227c0.003906 1.6914 1.375 3.0625 3.0664 3.0625h21.016c1.6914 0 3.0625-1.3711 3.0664-3.0625v-2.7227c0-2.9336-1.8789-5.5391-4.6602-6.4727z\"/>\n" +
            " <path d=\"m72.25 74.137c0.027344 4.3008 3.5195 7.7734 7.8203 7.7734 4.3008 0 7.793-3.4727 7.8203-7.7695-0.33203-10.332-15.309-10.332-15.641-0.003906z\"/>\n" +
            " <path d=\"m88.984 81.254-0.48438-0.15625c-2.082 2.5078-5.1719 3.9609-8.4297 3.9609-3.2578 0-6.3477-1.4531-8.4297-3.9609-3.0195 0.78516-5.1328 3.5078-5.1445 6.6289v2.7227c0.003906 1.6914 1.375 3.0625 3.0664 3.0625h21.016c1.6914 0 3.0625-1.3711 3.0664-3.0625v-2.7227c0-2.9336-1.8789-5.5391-4.6602-6.4727z\"/>\n" +
            " <path d=\"m87.891 13.996c-0.33203-10.332-15.305-10.332-15.637 0 0.33594 10.324 15.293 10.328 15.637 0z\"/>\n" +
            " <path d=\"m88.984 21.113-0.48438-0.15625c-2.0703 2.5234-5.1641 3.9883-8.4297 3.9883-3.2656 0-6.3594-1.4648-8.4297-3.9883l-0.48438 0.15625c-2.7812 0.93359-4.6602 3.5391-4.6602 6.4727v2.7227c0.003906 1.6914 1.375 3.0625 3.0664 3.0625h21.016c1.6914 0 3.0625-1.3711 3.0664-3.0625v-2.7227c0-2.9336-1.8789-5.5391-4.6602-6.4727z\"/>\n" +
            " <path d=\"m16.973 37.285c-4.4219 7.8867-5.8906 17.094-4.1445 25.965 0.16797 0.84766 0.98828 1.3984 1.8359 1.2305 0.84766-0.16797 1.4023-0.98828 1.2344-1.8359-1.6055-8.1406-0.25781-16.586 3.7969-23.824 0.40625-0.75 0.13672-1.6875-0.60547-2.1055-0.74219-0.41797-1.6836-0.16406-2.1172 0.57031z\"/>\n" +
            " <path d=\"m61.293 88.742c-7.3203 2.5-15.266 2.5-22.586 0-0.80859-0.26563-1.6797 0.16797-1.9609 0.97266-0.27734 0.80469 0.13672 1.6836 0.93359 1.9805 7.9844 2.7383 16.656 2.7383 24.641 0 0.79688-0.29687 1.2109-1.1758 0.93359-1.9805-0.28125-0.80469-1.1523-1.2383-1.9609-0.97266z\"/>\n" +
            " <path d=\"m85.641 64.512c0.74609-0.003907 1.3867-0.53125 1.5312-1.2617 1.7461-8.8711 0.27734-18.078-4.1445-25.965-0.43359-0.73438-1.375-0.98828-2.1172-0.57031-0.74219 0.41797-1.0117 1.3555-0.60547 2.1055 4.0547 7.2383 5.4023 15.684 3.7969 23.824-0.085937 0.45703 0.035157 0.93359 0.33203 1.293 0.29688 0.36328 0.73828 0.57031 1.207 0.57422z\"/>\n" +
            " <path d=\"m63.82 20.586c-8.8867-3.4648-18.754-3.4648-27.641 0-0.78516 0.33203-1.1602 1.2266-0.84766 2.0195s1.2031 1.1875 2 0.88672c8.3516-3.1797 17.59-3.1406 25.914 0.11328 0.74219-0.015625 1.3711-0.54688 1.5117-1.2773 0.14063-0.72656-0.25-1.457-0.9375-1.7422z\"/>\n" +
            " <path d=\"m57.82 47.32c-0.32031-10.332-15.316-10.332-15.637 0 0.32422 10.328 15.305 10.332 15.637 0z\"/>\n" +
            " <path d=\"m58.914 54.438-0.48437-0.15625c-2.0859 2.5-5.1719 3.9453-8.4297 3.9453s-6.3438-1.4453-8.4297-3.9492c-3.0234 0.78516-5.1367 3.5078-5.1445 6.6328v2.707-0.003907c0 0.81641 0.32422 1.5938 0.89844 2.1719 0.57422 0.57422 1.3555 0.89453 2.168 0.89453h21.016c0.8125 0 1.5938-0.32031 2.168-0.89453 0.57812-0.57812 0.89844-1.3555 0.89844-2.1719v-2.7031c0.003906-2.9375-1.875-5.5469-4.6602-6.4727z\"/>\n" +
            "</svg>");
    public static final String OPEN_IN_NEW_TAB_SVG_ICON = "<svg fill=\"currentColor\" width=\"14pt\" height=\"14pt\" version=\"1.1\" viewBox=\"0 0 100 100\" xmlns=\"http://www.w3.org/2000/svg\">\n" +
            " <path d=\"m87.5 16.918-35.289 35.289c-1.2266 1.1836-3.1719 1.168-4.3789-0.039062s-1.2227-3.1523-0.039062-4.3789l35.289-35.289h-23.707c-1.7266 0-3.125-1.3984-3.125-3.125s1.3984-3.125 3.125-3.125h31.25c0.82812 0 1.625 0.32812 2.2109 0.91406 0.58594 0.58594 0.91406 1.3828 0.91406 2.2109v31.25c0 1.7266-1.3984 3.125-3.125 3.125s-3.125-1.3984-3.125-3.125zm-56.25 1.832h-15.633c-5.1719 0-9.3672 4.1797-9.3672 9.3516v56.305c0 5.1562 4.2422 9.3516 9.3867 9.3516h56.219c2.4922 0 4.8828-0.98437 6.6406-2.7461 1.7617-1.7617 2.75-4.1523 2.7461-6.6445v-15.613 0.003906c0-1.7266-1.3984-3.125-3.125-3.125-1.7227 0-3.125 1.3984-3.125 3.125v15.613-0.003906c0.003906 0.83594-0.32422 1.6328-0.91406 2.2227s-1.3906 0.91797-2.2227 0.91797h-56.219c-1.7148-0.007812-3.1094-1.3867-3.1367-3.1016v-56.305c0-1.7148 1.3945-3.1016 3.1172-3.1016h15.633c1.7266 0 3.125-1.3984 3.125-3.125s-1.3984-3.125-3.125-3.125z\"/>\n" +
            "</svg>";
    public static final String OPEN_IN_NEW_TAB_SVG_ICON_SMALL = "<svg width=\"14pt\" height=\"10pt\" version=\"1.1\" viewBox=\"0 0 100 100\" xmlns=\"http://www.w3.org/2000/svg\">\n" +
            " <path d=\"m87.5 16.918-35.289 35.289c-1.2266 1.1836-3.1719 1.168-4.3789-0.039062s-1.2227-3.1523-0.039062-4.3789l35.289-35.289h-23.707c-1.7266 0-3.125-1.3984-3.125-3.125s1.3984-3.125 3.125-3.125h31.25c0.82812 0 1.625 0.32812 2.2109 0.91406 0.58594 0.58594 0.91406 1.3828 0.91406 2.2109v31.25c0 1.7266-1.3984 3.125-3.125 3.125s-3.125-1.3984-3.125-3.125zm-56.25 1.832h-15.633c-5.1719 0-9.3672 4.1797-9.3672 9.3516v56.305c0 5.1562 4.2422 9.3516 9.3867 9.3516h56.219c2.4922 0 4.8828-0.98437 6.6406-2.7461 1.7617-1.7617 2.75-4.1523 2.7461-6.6445v-15.613 0.003906c0-1.7266-1.3984-3.125-3.125-3.125-1.7227 0-3.125 1.3984-3.125 3.125v15.613-0.003906c0.003906 0.83594-0.32422 1.6328-0.91406 2.2227s-1.3906 0.91797-2.2227 0.91797h-56.219c-1.7148-0.007812-3.1094-1.3867-3.1367-3.1016v-56.305c0-1.7148 1.3945-3.1016 3.1172-3.1016h15.633c1.7266 0 3.125-1.3984 3.125-3.125s-1.3984-3.125-3.125-3.125z\"/>\n" +
            "</svg>";
    public static final String OPEN_IN_NEW_TAB_SVG_ICON_EXTRA_SMALL = "<svg width=\"10pt\" height=\"7pt\" version=\"1.1\" viewBox=\"0 0 100 100\" xmlns=\"http://www.w3.org/2000/svg\">\n" +
            " <path d=\"m87.5 16.918-35.289 35.289c-1.2266 1.1836-3.1719 1.168-4.3789-0.039062s-1.2227-3.1523-0.039062-4.3789l35.289-35.289h-23.707c-1.7266 0-3.125-1.3984-3.125-3.125s1.3984-3.125 3.125-3.125h31.25c0.82812 0 1.625 0.32812 2.2109 0.91406 0.58594 0.58594 0.91406 1.3828 0.91406 2.2109v31.25c0 1.7266-1.3984 3.125-3.125 3.125s-3.125-1.3984-3.125-3.125zm-56.25 1.832h-15.633c-5.1719 0-9.3672 4.1797-9.3672 9.3516v56.305c0 5.1562 4.2422 9.3516 9.3867 9.3516h56.219c2.4922 0 4.8828-0.98437 6.6406-2.7461 1.7617-1.7617 2.75-4.1523 2.7461-6.6445v-15.613 0.003906c0-1.7266-1.3984-3.125-3.125-3.125-1.7227 0-3.125 1.3984-3.125 3.125v15.613-0.003906c0.003906 0.83594-0.32422 1.6328-0.91406 2.2227s-1.3906 0.91797-2.2227 0.91797h-56.219c-1.7148-0.007812-3.1094-1.3867-3.1367-3.1016v-56.305c0-1.7148 1.3945-3.1016 3.1172-3.1016h15.633c1.7266 0 3.125-1.3984 3.125-3.125s-1.3984-3.125-3.125-3.125z\"/>\n" +
            "</svg>";
    private static final int BAR_WIDTH = 800;
    private static final int BAR_HEIGHT = 42;
    public static final String REPOSITORIES_COLOR = "#EADDCA";
    public static final String MAIN_LOC_FRESH_COLOR = "#E0FFFF";
    public static final String MAIN_LOC_COLOR = "#D6E4E1";
    public static final String TEST_LOC_COLOR = "#f0f0f0";
    public static final String PEOPLE_COLOR = "#ADD8E6";
    private final TagMap customTagsMap;
    private final TeamsConfig teamsConfig;
    private final LandscapeReportContributorsTab landscapeReportContributorsTab;
    private final LandscapeReportPeopleTopologyTab contributorsTopologyTab;
    private final LandscapeReportPeopleTopologyTab teamsTopologyTab;
    private final LandscapeReportContributorsTab landscapeReportTeamsTab;
    private TagMap extensionsTagsMap;
    private List<TagGroup> extensionTagGroups;
    private RichTextReport landscapeReport = new RichTextReport("Landscape Report", "index.html");

    private RichTextReport landscapeRepositoriesTags = new RichTextReport("", "repositories-tags.html");
    private RichTextReport landscapeRepositoriesTagsMatrix = new RichTextReport("", "repositories-tags-matrix.html");

    private RichTextReport landscapeRepositoriesExtensionTags = new RichTextReport("", "repositories-extensions.html");
    private RichTextReport
            landscapeRepositoriesExtensionTagsMatrix = new RichTextReport("", "repositories-extensions-matrix.html");
    private LandscapeAnalysisResults landscapeAnalysisResults;
    private List<TagGroup> tagGroups;
    private final boolean dataOnly;
    // The AI scanner findings of the repositories (sokrates-skills, via -postAnalysis or by hand); empty when no repository has any.
    private AiInsightsLandscapeExport aiInsights = new AiInsightsLandscapeExport();
    private AiCostEstimatorData aiCostEstimator = new AiCostEstimatorData();
    private File folder;
    private File reportsFolder;
    private Map<String, List<String>> contributorsPerWeekMap = new HashMap<>();
    private Map<String, List<String>> rookiesPerWeekMap = new HashMap<>();
    private Map<String, List<String>> contributorsPerDayMap = new HashMap<>();
    private Map<String, List<String>> rookiesPerDayMap = new HashMap<>();
    private Map<String, List<String>> contributorsPerMonthMap = new HashMap<>();
    private Map<String, List<String>> rookiesPerMonthMap = new HashMap<>();
    private Map<String, List<String>> contributorsPerYearMap = new HashMap<>();
    private Map<String, List<String>> rookiesPerYearMap = new HashMap<>();
    // Per-scope (main/test/build/generated/other/unscoped) year -> distinct contributor emails, backing
    // the scope toggle on the Overview summary's per-year chart. Empty for analyses without per-scope
    // contributor data (only the all-scope chart shows then). currentSummaryScope selects which one the
    // chart reads; the panels render sequentially so a single mutable field is safe.
    private final Map<String, Map<String, List<String>>> contributorsPerYearMapByScope = new LinkedHashMap<>();
    private String currentSummaryScope = ContributorTimeSlots.ALL_SCOPE;
    private SourceFileAgeDistribution overallFileLastModifiedDistribution;
    private SourceFileAgeDistribution overallFileFirstModifiedDistribution;

    public LandscapeReportGenerator(LandscapeAnalysisResults analysisResults, List<TagGroup> tagGroups, File folder, File reportsFolder) {
        this(analysisResults, tagGroups, folder, reportsFolder, false);
    }

    /**
     * @param dataOnly when true, only the landscape's data/ folder is exported (repositories, files,
     *                 contributors, teams, landscapeAnalysisResults.json — what a parent landscape
     *                 reads); no report is built, so {@link #report()} and the individual reports are empty.
     */
    public LandscapeReportGenerator(LandscapeAnalysisResults analysisResults, List<TagGroup> tagGroups, File folder, File reportsFolder, boolean dataOnly) {
        this.tagGroups = tagGroups;
        this.dataOnly = dataOnly;
        this.teamsConfig = analysisResults.getTeamsConfig();
        this.folder = folder;
        this.reportsFolder = reportsFolder;

        this.landscapeAnalysisResults = analysisResults;

        overallFileFirstModifiedDistribution = analysisResults.getOverallFileFirstModifiedDistribution();
        overallFileLastModifiedDistribution = analysisResults.getOverallFileLastModifiedDistribution();
        populateTimeSlotMaps();

        // Seed the routing sets before any people link is rendered, so getContributorUrl routes each
        // link regardless of report-generation order: teams → team-report.html, recent (last-30-days)
        // contributors → contributor-report.html (small), everyone else (non-recent contributors +
        // bots) → contributor-report-all.html.
        LandscapeIndividualContributorsReports.registerTeams(analysisResults.getTeams());
        LandscapeIndividualContributorsReports.registerRecentContributors(analysisResults.getContributors());

        landscapeReportContributorsTab = new LandscapeReportContributorsTab(analysisResults, analysisResults.getContributors(), landscapeReport, folder, reportsFolder, LandscapeReportContributorsTab.Type.CONTRIBUTORS, teamsConfig);
        landscapeReportTeamsTab = new LandscapeReportContributorsTab(analysisResults, analysisResults.getTeams(), landscapeReport, folder, reportsFolder, LandscapeReportContributorsTab.Type.TEAMS, teamsConfig);

        contributorsTopologyTab = new LandscapeReportPeopleTopologyTab(analysisResults, analysisResults.getContributors(), landscapeReport, folder, reportsFolder, LandscapeReportContributorsTab.Type.CONTRIBUTORS, teamsConfig);
        teamsTopologyTab = new LandscapeReportPeopleTopologyTab(analysisResults, analysisResults.getTeams(), landscapeReport, folder, reportsFolder, LandscapeReportContributorsTab.Type.TEAMS, teamsConfig);

        LOG.info("Exporting repositories...");
        List<RepositoryAnalysisResults> repositories = getRepositories();

        customTagsMap = updateTagsData(analysisResults, tagGroups, repositories);

        exportData(analysisResults, folder);
        exportAiInsightsData(repositories);
        exportAiCostEstimatorData(repositories);

        if (dataOnly) {
            LOG.info("Data only: landscape data exported, skipping the report generation.");
            return;
        }

        addReportHead();

        addTabsLine();


        addOverviewTab();
        addStructureTab();
        addSublandscapesTab();
        addRepositoriesTab(repositories);
        addRepositoriesListTab();
        addContributorsListTab();
        addAiInsightsTab();
        addAiCostEstimatorTab();
        addDataTab();

        landscapeReportContributorsTab.addContributorsTabs(CONTRIBUTORS_TAB_ID);
        if (teamsConfig.getTeams().size() > 0) {
            landscapeReportTeamsTab.addContributorsTabs(TEAMS_TAB_ID);
        }
        landscapeReportContributorsTab.addActivityTab(ACTIVITY_TAB_ID);

        addTopologyTag(TOPOLOGIES_TAB_ID);

        addCustomTabs();

        LOG.info("Done report generation.");
    }

    void addTopologyTag(String tabId) {
        landscapeReport.startTabContentSection(tabId, false);

        ProcessingStopwatch.start("reporting/team topologies");
        LOG.info("Adding Contributor Dependencies...");
        landscapeReport.addLineBreak();
        contributorsTopologyTab.render30DaysTopology();
        if (teamsConfig.getTeams().size() > 0) {
            teamsTopologyTab.render30DaysTopology();
        }
        contributorsTopologyTab.renderRepoAndKnowlegeTopologies();
        contributorsTopologyTab.renderDetails();

        if (teamsConfig.getTeams().size() > 0) {
            // set dummy report to render graphs, but not add section in the HTML report
            // teamsTopologyTab.setLandscapeReport(new RichTextReport("dummy report", ""));

            teamsTopologyTab.renderDetails();

            // teamsTopologyTab.setLandscapeReport(landscapeReport);
        }

        ProcessingStopwatch.end("reporting/team topologies");

        landscapeReport.endTabContentSection();
    }


    private void addReportHead() {
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        Metadata metadata = configuration.getMetadata();
        String landscapeName = metadata.getName();
        if (StringUtils.isNotBlank(landscapeName)) {
            landscapeReport.setDisplayName(landscapeName);
        }
        landscapeReport.setParentUrl(configuration.getParentUrl());
        landscapeReport.setDescription(metadata.getDescription());
        String logoLink = metadata.getLogoLink();
        if (StringUtils.isBlank(logoLink)) {
            logoLink = "https://zeljkoobrenovic.github.io/sokrates-media/icons/landscape.png";
        }
        landscapeReport.setLogoLink(logoLink);
        landscapeReport.setBreadcrumbs(configuration.getBreadcrumbs());
    }

    // Kept after exportData: the sidebar asks it whether repositories.html has a Features of Interest tab.
    private LandscapeDataExport dataExport;

    private void exportData(LandscapeAnalysisResults landscapeAnalysisResults, File folder) {
        dataExport = new LandscapeDataExport(landscapeAnalysisResults, folder);
        dataExport.setDataOnly(dataOnly);
        dataExport.exportRepositories(customTagsMap);
        LOG.info("Exporting contributors...");
        dataExport.exportContributors();
        LOG.info("Exporting teams...");
        dataExport.exportTeams(teamsConfig);
        LOG.info("Exporting analysis results...");
        dataExport.exportAnalysisResults();
    }

    private void addDescription() {
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        Metadata metadata = configuration.getMetadata();
        String description = metadata.getDescription();
        String tooltip = metadata.getTooltip();
        if (StringUtils.isNotBlank(description)) {
            if (StringUtils.isBlank(tooltip)) {
                landscapeReport.addParagraph(description, "font-size: 90%; color: #787878; margin-top: 5px; margin-bottom: 12px;");
            }
            if (StringUtils.isNotBlank(tooltip)) {
                landscapeReport.addParagraphWithTooltip(description, tooltip, "font-size: 90%; color: #787878; margin-top: 8px; margin-bottom: 12px;");
            }
        }
    }


    private void addLinks() {
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        Metadata metadata = configuration.getMetadata();
        if (metadata.getLinks().size() > 0) {
            landscapeReport.startDiv("font-size: 70%; margin-top: 0px; margin-bottom: 0; margin-top: -2px; margin-left: 0;");
            //landscapeReport.startDiv("margin-left: 2px; font-size: 80%; margin-top: 6px; margin-bottom: 0; margin-left: 2px;");
            boolean first[] = {true};
            metadata.getLinks().forEach(link -> {
                if (!first[0]) {
                    landscapeReport.addHtmlContent(" | ");
                }
                landscapeReport.startDiv("display: inline-block; padding: 4px 6px; border-radius: 999px; background-color: var(--sk-surface-3, #f4f4f4);");
                landscapeReport.addNewTabLink(link.getLabel() + "&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON_EXTRA_SMALL, link.getHref());
                landscapeReport.endDiv();
                first[0] = false;
            });
            landscapeReport.endDiv();
        }
    }

    private void addTabsLine() {
        int recentContributorsCount = landscapeAnalysisResults.getRecentContributorsCount(landscapeAnalysisResults.getContributors());
        int recentTeamsCount = landscapeAnalysisResults.getRecentContributorsCount(landscapeAnalysisResults.getTeams());
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        List<SubLandscapeLink> subLandscapes = configuration.getSubLandscapes();

        List<SubLandscapeLink> level1SubLandscapes = configuration.getSubLandscapes().stream().filter(l -> subLandscapeDepth(l) == 1).collect(Collectors.toList());

        landscapeReport.setNavigation(landscapeNavigation(recentContributorsCount, recentTeamsCount, level1SubLandscapes.size() == 0 ? subLandscapes.size() : level1SubLandscapes.size()),
                OVERVIEW_TAB_ID);

        // The tab strip; the sidebar (landscapeNavigation) replaces it on screen, so it is hidden
        // (sk-index-tabs) but still marks the active tab for openTab.
        landscapeReport.addHtmlContent("<div class=\"tab sk-index-tabs\">");
        landscapeReport.addTab(OVERVIEW_TAB_ID, "At a Glance", true);
        landscapeReport.addTab(STRUCTURE_TAB_ID, "Structure", false);
        if (subLandscapes.size() > 0) {
            landscapeReport.addTab(SUB_LANDSCAPES_TAB_ID, "Sub-Landscapes (" + (level1SubLandscapes.size() == 0 ? subLandscapes.size() : level1SubLandscapes.size()) + ")", false);
        }
        // Contribution trends (per year/month/week/day), moved out of the Contributors tab.
        landscapeReport.addTab(ACTIVITY_TAB_ID, "Activity", false);
        landscapeReport.addTab(REPOSITORIES_TAB_ID, "Repositories (" + landscapeAnalysisResults.getFilteredRepositoryAnalysisResults().size() + ")", false);
        landscapeReport.addTab(CONTRIBUTORS_TAB_ID, "Contributors" + (recentContributorsCount > 0 ? " (" + recentContributorsCount + ")" + "" : ""), false);
        if (teamsConfig.getTeams().size() > 0) {
            landscapeReport.addTab(TEAMS_TAB_ID, "Teams" + (recentContributorsCount > 0 ? " (" + recentTeamsCount + ")" + "" : ""), false);
        }
        // "Topology", not "Team Topology" — the tab shows contributor topology too, even when no
        // teams are configured.
        landscapeReport.addTab(TOPOLOGIES_TAB_ID, "Topology", false);
        if (!aiInsights.isEmpty()) {
            landscapeReport.addTab(AI_INSIGHTS_TAB_ID, "AI Insights (" + aiInsights.getFindings().size() + ")", false);
        }
        if (hasAiCostEstimator()) {
            landscapeReport.addTab(AI_COST_TAB_ID, "AI Cost Estimator*", false);
        }
        configuration.getCustomTabs().forEach(tab -> {
            int index = configuration.getCustomTabs().indexOf(tab);
            landscapeReport.addTabText(CUSTOM_TAB_ID_PREFIX + index, tab.getName(), false);
        });
        landscapeReport.addTab(DATA_TAB_ID, "Data", false);
        landscapeReport.endDiv();
    }

    // The tabs of repositories.html as sub-items of Repositories: each opens just repositories.html
    // (REPOSITORIES_LIST_TAB_ID) on repositories.html?tab=<id> (the same ids and conditions as the page's own tab bar).
    private void addRepositoriesSubItems(ReportNavigation navigation, ReportNavigation.Group group) {
        boolean commits = landscapeAnalysisResults.getCommitsCount() > 0;
        addRepositoriesSubItem(navigation, group, "repositories", "Overview", "Size, commits and contributors per repository.");
        if (hasMaintainabilityScores()) {
            addRepositoriesSubItem(navigation, group, "scores", "Ease of Change*", "How easily people and AI agents can understand and change each repository, against the size of its main code.");
        }
        if (commits) {
            addRepositoriesSubItem(navigation, group, "churnTrend", "Churn", "Lines added and deleted per repository, recent windows and trend.");
            addRepositoriesSubItem(navigation, group, "commitsTrend", "Commits Trend", "Commits per repository over time.");
            addRepositoriesSubItem(navigation, group, "contributorsTrend", "Contributors Trend", "Contributors per repository over time.");
            addRepositoriesSubItem(navigation, group, "history", "History", "Age, first and latest commits of each repository.");
        }
        addRepositoriesSubItem(navigation, group, "metrics", "Metrics", "Duplication, size and complexity profiles, and controls per repository.");
        if (dataExport != null && dataExport.hasFeaturesOfInterest()) {
            addRepositoriesSubItem(navigation, group, "features", "Features of Interest", "Where the features of interest occur across the repositories.");
        }
    }

    // The repositories page shows its Scores tab under the same condition (options.showScores, scores present).
    private boolean hasMaintainabilityScores() {
        return landscapeAnalysisResults.getConfiguration().isShowMaintainabilityScores()
                && landscapeAnalysisResults.getFilteredRepositoryAnalysisResults().stream()
                .anyMatch(r -> r.getAnalysisResults() != null && r.getAnalysisResults().getMaintainabilityScores() != null
                        && r.getAnalysisResults().getMaintainabilityScores().getHuman() != null);
    }

    private void addRepositoriesSubItem(ReportNavigation navigation, ReportNavigation.Group group, String tab, String label, String subtitle) {
        group.addSubTabItem(REPOSITORIES_LIST_TAB_ID, tab, label, "repositories", "repositories.html?tab=" + tab, subtitle);
        navigation.setPageTitle(REPOSITORIES_LIST_TAB_ID + "/" + tab, "Repositories: " + label);
    }

    // The tabs of contributors-report.html as sub-items of Contributors (the same ids and conditions as the
    // page's own tab bar: the Bots tab only when there are bots).
    private void addContributorsSubItems(ReportNavigation navigation, ReportNavigation.Group group) {
        addContributorsSubItem(navigation, group, "recent", "Recently Active", "Contributors with commits in the past 30 days.");
        addContributorsSubItem(navigation, group, "all", "All Time", "Everyone who ever contributed to the repositories.");
        if (!landscapeAnalysisResults.getBots().isEmpty()) {
            addContributorsSubItem(navigation, group, "bots", "Bots", "Automated contributors (bots), kept apart from people.");
        }
    }

    private void addContributorsSubItem(ReportNavigation navigation, ReportNavigation.Group group, String tab, String label, String subtitle) {
        group.addSubTabItem(CONTRIBUTORS_LIST_TAB_ID, tab, label, "contributors", "contributors-report.html?tab=" + tab, subtitle);
        navigation.setPageTitle(CONTRIBUTORS_LIST_TAB_ID + "/" + tab, "Contributors: " + label);
    }

    /**
     * The landscape's sidebar, as on the repository reports: the tabs as index.html#tab items in groups,
     * without the search field (too few items to search), the landscape's name above the page header and the generation
     * date in the footer. Counts go into the subtitles, so the labels (and page titles) stay short.
     */
    private ReportNavigation landscapeNavigation(int recentContributorsCount, int recentTeamsCount, int subLandscapesCount) {
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        Metadata metadata = configuration.getMetadata();
        String name = StringUtils.isNotBlank(metadata.getName()) ? metadata.getName() : "Landscape";
        ReportNavigation navigation = new ReportNavigation(name, "index.html#" + OVERVIEW_TAB_ID);
        String generatedOn = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        String referenceDate = new SimpleDateFormat("yyyy-MM-dd").format(DateUtils.getCalendar().getTime());
        navigation.setGeneratedOn(generatedOn, referenceDate.equals(generatedOn) ? null : referenceDate);
        // A handful of tabs: nothing to search.
        navigation.setSearchable(false);

        int repositoriesCount = landscapeAnalysisResults.getFilteredRepositoryAnalysisResults().size();
        ReportNavigation.Group landscape = navigation.addGroup("Landscape");
        landscape.addTabItem(OVERVIEW_TAB_ID, "At a Glance", "index.html#" + OVERVIEW_TAB_ID, "overview",
                StringUtils.isNotBlank(metadata.getDescription()) ? metadata.getDescription()
                        : "Size, languages and activity of the landscape's " + repositoriesCount + (repositoriesCount == 1 ? " repository." : " repositories."));
        landscape.addTabItem(STRUCTURE_TAB_ID, "Structure", "index.html#" + STRUCTURE_TAB_ID, "structure",
                "The repositories by size: how many fall in each size category, and all of them as circles sized by main lines of code.");
        if (subLandscapesCount > 0) {
            landscape.addTabItem(SUB_LANDSCAPES_TAB_ID, "Sub-Landscapes", "index.html#" + SUB_LANDSCAPES_TAB_ID, "components",
                    subLandscapesCount + (subLandscapesCount == 1 ? " sub-landscape" : " sub-landscapes") + ", each with its own report.");
        }
        landscape.addTabItem(ACTIVITY_TAB_ID, "Activity", "index.html#" + ACTIVITY_TAB_ID, "activity",
                "Commits, contributors and churn over time, per year, month, week and day.");
        landscape.addTabItem(REPOSITORIES_TAB_ID, "Repositories", "index.html#" + REPOSITORIES_TAB_ID, "repositories",
                repositoriesCount + (repositoriesCount == 1 ? " repository" : " repositories") + ": size, languages and activity, searchable and sortable.");
        addRepositoriesSubItems(navigation, landscape);
        for (int i = 0; i < configuration.getCustomTabs().size(); i++) {
            String tabName = configuration.getCustomTabs().get(i).getName();
            landscape.addTabItem(CUSTOM_TAB_ID_PREFIX + i, StringUtils.defaultIfBlank(tabName, "Custom"), "index.html#" + CUSTOM_TAB_ID_PREFIX + i, "custom", null);
        }

        ReportNavigation.Group people = navigation.addGroup("People");
        people.addTabItem(CONTRIBUTORS_TAB_ID, "Contributors", "index.html#" + CONTRIBUTORS_TAB_ID, "contributors",
                (recentContributorsCount > 0 ? recentContributorsCount + " contributors active in the past 30 days; " : "")
                        + "everyone who contributed, and the bots.");
        addContributorsSubItems(navigation, people);
        if (teamsConfig.getTeams().size() > 0) {
            people.addTabItem(TEAMS_TAB_ID, "Teams", "index.html#" + TEAMS_TAB_ID, "teams",
                    (recentTeamsCount > 0 ? recentTeamsCount + " teams active in the past 30 days; " : "") + "the configured teams and their members.");
        }
        people.addTabItem(TOPOLOGIES_TAB_ID, "Topology", "index.html#" + TOPOLOGIES_TAB_ID, "dependencies",
                "Who works with whom: contributors (and teams) connected by the repositories they share.");

        if (!aiInsights.isEmpty() || hasAiCostEstimator()) {
            ReportNavigation.Group insights = navigation.addGroup("Insights");
            if (!aiInsights.isEmpty()) {
                insights.addTabItem(AI_INSIGHTS_TAB_ID, "AI Insights", "index.html#" + AI_INSIGHTS_TAB_ID, "ai",
                        aiInsights.getFindings().size() + " findings of the AI scanners across the repositories.");
            }
            if (hasAiCostEstimator()) {
                insights.addTabItem(AI_COST_TAB_ID, "AI Cost Estimator*", "index.html#" + AI_COST_TAB_ID, "cost",
                        "*An educational tool, not an exact estimate: how AI coding costs build up, and where your levers to control them are.");
            }
        }
        navigation.addGroup("Index").addTabItem(DATA_TAB_ID, "Data", "index.html#" + DATA_TAB_ID, "data",
                "The landscape's data exports.");
        // At a Glance's header shows the configured name and logo; "At a Glance" and its icon when there are none.
        navigation.setPageTitle(OVERVIEW_TAB_ID, metadata.getName());
        navigation.setPageIcon(OVERVIEW_TAB_ID, metadata.getLogoLink());
        return navigation;
    }

    /**
     * Collects the repositories' AI scanner findings (<repo>/reports/ai-insights/*.json, the
     * sokrates-skills format) into data/ai-insights.json; the tab and page follow when there are any.
     */
    private void exportAiInsightsData(List<RepositoryAnalysisResults> repositories) {
        String prefix = landscapeAnalysisResults.getConfiguration().getRepositoryReportsUrlPrefix();
        aiInsights = AiInsightsAggregator.aggregate(repositories, folder, prefix);
        if (aiInsights.isEmpty()) {
            return;
        }
        LOG.info("AI insights: " + aiInsights.getFindings().size() + " findings in " + aiInsights.getRepositories().size() + " repositories.");
        try {
            FileUtils.write(new File(new File(folder, "data"), "ai-insights.json"), new JsonGenerator().generate(aiInsights), UTF_8);
        } catch (IOException e) {
            LOG.error(e);
        }
    }

    /** Tasks from the history, or main code for a naive rebuild. */
    private boolean hasAiCostEstimator() {
        return !aiCostEstimator.getTasks().isEmpty() || aiCostEstimator.getMainLinesOfCode() > 0;
    }

    /**
     * Merges the repositories' AI Cost Estimator data (data/aiCostEstimator.json in their data.zip) into
     * data/aiCostEstimator.json; the tab and page follow when there are tasks.
     */
    private void exportAiCostEstimatorData(List<RepositoryAnalysisResults> repositories) {
        String prefix = landscapeAnalysisResults.getConfiguration().getRepositoryReportsUrlPrefix();
        aiCostEstimator = AiCostEstimatorAggregator.aggregate(repositories, folder, prefix);
        if (!hasAiCostEstimator()) {
            return;
        }
        LOG.info("AI cost estimator: " + aiCostEstimator.getTasks().size() + " tasks, " + aiCostEstimator.getMainLinesOfCode()
                + " lines of main code in " + aiCostEstimator.getRepositories().size() + " repositories.");
        AiCostEstimatorGenerator.saveData(aiCostEstimator, new File(folder, "data"));
    }

    /** The AI Cost Estimator tab: the same client-rendered page as a repository's, over all repositories' tasks. */
    private void addAiCostEstimatorTab() {
        if (!hasAiCostEstimator()) {
            return;
        }
        new AiCostEstimatorGenerator(reportsFolder).exportPage(aiCostEstimator, reportsFolder);
        addFullPageFrameTab(AI_COST_TAB_ID, AiCostEstimatorGenerator.PAGE_FILE_NAME);
    }

    /** The AI Insights tab: the client-rendered ai-insights.html (all findings, searchable; a Repositories view) in an iframe. */
    private void addAiInsightsTab() {
        if (aiInsights.isEmpty()) {
            return;
        }
        try {
            FileUtils.write(new File(reportsFolder, AI_INSIGHTS_FILE_NAME), new ExplorerTemplate().render("landscape-ai-insights.html", aiInsights, new HashMap<>()), UTF_8);
        } catch (IOException e) {
            LOG.error(e);
        }
        landscapeReport.startTabContentSection(AI_INSIGHTS_TAB_ID, false);
        landscapeReport.addLineBreak();
        landscapeReport.addParagraph("Findings written by AI scanners (the <a href='https://github.com/zeljkoobrenovic/sokrates-skills' target='_blank'>sokrates-skills</a>) "
                + "on " + aiInsights.getRepositories().size() + " repositor" + (aiInsights.getRepositories().size() == 1 ? "y" : "ies")
                + "; each finding links to its evidence in the repository's own AI Insights explorer. "
                + "<a href='" + AI_INSIGHTS_FILE_NAME + "' target='_blank'>Open in a new tab " + OPEN_IN_NEW_TAB_SVG_ICON_SMALL + "</a>", "font-size: 90%; color: #606060");
        landscapeReport.addHtmlContent("<iframe src='" + AI_INSIGHTS_FILE_NAME + "' frameborder=0 style='height: 1400px; width: 100%; margin-bottom: 0px; padding: 0;'></iframe>");
        landscapeReport.endTabContentSection();
    }

    private void addCustomTabs() {
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        configuration.getCustomTabs().forEach(tab -> {
            int index = configuration.getCustomTabs().indexOf(tab);
            landscapeReport.startTabContentSection(CUSTOM_TAB_ID_PREFIX + index, false);
            landscapeReport.addLineBreak();
            addIFrames(tab.getiFrames());
            landscapeReport.endTabContentSection();
        });
    }

    // Repositories grouped by file extension and by tags — formerly the "Tags & Extensions" tab,
    // now sections of the Repositories tab (both are groupings of repositories).
    private void addExtensionsAndTagsSections(List<RepositoryAnalysisResults> repositories) {
        landscapeReport.addLineBreak();
        landscapeReport.startSubSection("<a href='repositories-extensions.html' target='_blank' style='text-decoration: none'>" +
                "File Extension Stats</a>&nbsp;&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON, "");
        landscapeReport.addHtmlContent("<iframe src='repositories-extensions.html' frameborder=0 style='height: 600px; width: 100%; margin-bottom: 0px; padding: 0;'></iframe>");
        landscapeReport.endSection();

        ProcessingStopwatch.start("reporting/tags");
        landscapeReport.addLineBreak();
        addTagsSection(repositories);
        ProcessingStopwatch.end("reporting/tags");
    }

    // The "Data & AI" tab: direct links to the exported data and configuration files (for anyone
    // who wants the raw data) plus curated AI prompts to analyze that data with LLM tools.
    private void addDataTab() {
        ProcessingStopwatch.start("reporting/prompts");

        landscapeReport.startTabContentSection(DATA_TAB_ID, false);
        landscapeReport.startDiv("margin: 20px;");
        landscapeReport.addLevel2Header("DATA");
        landscapeReport.addParagraph("Sokrates exports the analysis data as JSON and text files that you can use directly " +
                "or feed to generative AI tools (like ChatGPT, Claude or Gemini) using the curated prompts below.", "");

        landscapeReport.startSubSection("Data & Configuration", "");
        landscapeReport.addParagraph("<b>All data</b>: <a href='data/data.zip'>data.zip</a> (everything below in one archive)", "");
        landscapeReport.addParagraph("<b>Data files</b> (preview &amp; download): "
                + dataPreviewLink("landscapeAnalysisResults.json")
                + " | " + dataPreviewLink("repositories.json")
                + " | " + dataPreviewLink("repositories.txt")
                + " | " + dataPreviewLink("contributors.json")
                + " | " + dataPreviewLink("contributors.txt")
                + " | " + dataPreviewLink("teams.json")
                + " | " + dataPreviewLink("teams.txt")
                + " | " + dataPreviewLink("files.json"), "");
        landscapeReport.addParagraph("<b>Configuration</b>: "
                + "<a href='config.json' target='_blank'>config.json</a>"
                + " | <a href='config-tags.json' target='_blank'>config-tags.json</a>"
                + " | <a href='config-people.json' target='_blank'>config-people.json</a>"
                + " | <a href='config-teams.json' target='_blank'>config-teams.json</a>", "");
        landscapeReport.endSection();

        landscapeReport.addLineBreak();
        landscapeReport.addLevel2Header("AI PROMPTS");

        PromptsUtils.addLandscapePromptSection("landscape-repository-insights", landscapeReport, landscapeAnalysisResults, "Prompt 1: Simple Repository Insights (based on repository names and basic stats)", "", Arrays.asList(new Link("repositories.txt", "data/repositories.txt"), new Link("repositories.json", "data/repositories.json")));

        PromptsUtils.addLandscapePromptSection("landscape-commits-analyzer", landscapeReport, landscapeAnalysisResults, "Prompt 2: Simple Commits & Contributor Insights", "", Arrays.asList(new Link("contributors.txt", "data/contributors.txt"), new Link("contributors.json", "data/contributors.json")));

        ProcessingStopwatch.end("reporting/prompts");

        landscapeReport.endDiv();
        landscapeReport.endTabContentSection();
    }

    // A link that opens a data.zip entry in the data preview page (with its Download button).
    private static String dataPreviewLink(String entryName) {
        return "<a href='#' onclick=\"return downloadDataFile('" + entryName + "')\">" + entryName + "</a>";
    }

    // The former "Statistics" and "Tags & Extensions" tabs are dissolved into this tab: summary
    // blocks (repository counts by recency window) on top, then the searchable repositories list,
    // then repositories grouped by extension and tags, then the deeper statistics visuals and the
    // configured iframes.
    // Just repositories.html (the sidebar's Repositories sub-items point it at one of its tabs), without the
    // rest of the Repositories tab; loaded on first show (data-sk-src), filling the window below the header.
    private void addRepositoriesListTab() {
        addFullPageFrameTab(REPOSITORIES_LIST_TAB_ID, "repositories.html");
    }

    // Just contributors-report.html, for the Contributors sub-items (Recently Active, All Time, Bots).
    private void addContributorsListTab() {
        addFullPageFrameTab(CONTRIBUTORS_LIST_TAB_ID, "contributors-report.html");
    }

    private void addFullPageFrameTab(String tabId, String page) {
        landscapeReport.startTabContentSection(tabId, false);
        landscapeReport.addHtmlContent("<iframe data-sk-src='" + page + "' frameborder=0 "
                + "style='width: 100%; height: calc(100vh - 190px); min-height: 600px; margin: 0; padding: 0; border: 0;'></iframe>");
        landscapeReport.endTabContentSection();
    }

    private void addRepositoriesTab(List<RepositoryAnalysisResults> repositories) {
        landscapeReport.startTabContentSection(REPOSITORIES_TAB_ID, false);
        LOG.info("Adding repository section...");
        ProcessingStopwatch.start("reporting/repositories");
        addBigRepositoriesSummary(landscapeAnalysisResults);
        addIFrames(landscapeAnalysisResults.getConfiguration().getiFramesRepositoriesAtStart());
        addRepositoriesSection(repositories);
        addExtensionsAndTagsSections(repositories);
        addRepositoriesStatisticsSection(repositories);
        addIFrames(landscapeAnalysisResults.getConfiguration().getiFramesRepositories());
        ProcessingStopwatch.end("reporting/repositories");
        landscapeReport.endTabContentSection();
    }

    private void addSublandscapesTab() {
        List<SubLandscapeLink> subLandscapes = landscapeAnalysisResults.getConfiguration().getSubLandscapes();
        if (subLandscapes.size() > 0) {
            landscapeReport.startTabContentSection(SUB_LANDSCAPES_TAB_ID, false);
            ProcessingStopwatch.start("reporting/sub-landscapes");
            LOG.info("Adding sub landscape section...");
            addSubLandscapeSection(subLandscapes);
            WebFrameLink iframe = new WebFrameLink();
            iframe.setSrc("visuals/sub_landscapes_zoomable_circles_main_loc_.html");
            iframe.setMoreInfoLink("visuals/sub_landscapes_zoomable_circles_main_loc_.html");
            iframe.setTitle("Sub-Landscape repositories (by size)");
            iframe.setStyle("width: 100%; height: 970px;");
            iframe.setScrolling(false);
            addIFrame(iframe);
            ProcessingStopwatch.end("reporting/sub-landscapes");

            landscapeReport.startSubSection("Level 1 Sub-Landscape Dependencies", "");
            landscapeReport.startSubSection("Via Recent Contributors (30 days)", "");
            renderSubLandscapeDependenciesViaContributors();
            landscapeReport.endSection();
            landscapeReport.startSubSection("Via Same Repository Names", "");
            renderSubLandscapeDependenciesViaRepoName();
            landscapeReport.endSection();
            landscapeReport.endSection();

            landscapeReport.endTabContentSection();
        }
    }

    private void addOverviewTab() {
        ProcessingStopwatch.start("reporting/big summary");
        landscapeReport.startTabContentSection(OVERVIEW_TAB_ID, true);
        // The landscape's own links (metadata.links) belong to the Overview, not above every tab.
        addLinks();
        ProcessingStopwatch.start("reporting/overview");
        addBigSummary(landscapeAnalysisResults);
        // The extensions block has ONE fixed home: this tab (it used to move to the former
        // Statistics tab when showExtensionsOnFirstTab was false; that flag is gone).
        addExtensions();
        // File age/freshness (moved here from the Repositories tab's statistics section).
        ProcessingStopwatch.start("reporting/overview/file age & freshness");
        addFileAgeAndFreshnessSection();
        ProcessingStopwatch.end("reporting/overview/file age & freshness");
        addIFrames(landscapeAnalysisResults.getConfiguration().getiFrames());
        RuleOfThumbEstimates.addForLandscape(landscapeReport, landscapeAnalysisResults.getFilteredRepositoryAnalysisResults()
                .stream().map(RepositoryAnalysisResults::getAnalysisResults).collect(Collectors.toList()));
        ProcessingStopwatch.end("reporting/overview");
        landscapeReport.endTabContentSection();
        ProcessingStopwatch.end("reporting/big summary");
    }

    // Structure tab (under At a Glance): the repository size distribution and the repositories
    // circle-packing chart, both moved out of At a Glance.
    private void addStructureTab() {
        ProcessingStopwatch.start("reporting/structure");
        landscapeReport.startTabContentSection(STRUCTURE_TAB_ID, false);
        addZooSection();
        addRepositoriesBubbleChart();
        landscapeReport.endTabContentSection();
        ProcessingStopwatch.end("reporting/structure");
    }

    // Structure tab (after the size distribution): a circle-packing chart of all repositories
    // (size = main lines of code, color = main language; grouped into one circle per language), plus
    // a color legend listing every language present. Iframed from a self-contained visual file.
    private void addRepositoriesBubbleChart() {
        List<RepositoryAnalysisResults> repositories = getRepositories();
        if (repositories.isEmpty()) {
            return;
        }
        exportRepositoriesBubbleChart(repositories);

        WebFrameLink iframe = new WebFrameLink();
        iframe.setSrc("visuals/" + REPOSITORIES_BUBBLE_CHART_FILE_NAME);
        iframe.setMoreInfoLink("visuals/" + REPOSITORIES_BUBBLE_CHART_FILE_NAME);
        iframe.setTitle("Repositories (size = main lines of code, color = main language)");
        iframe.setStyle("width: 100%; height: 970px;");
        iframe.setScrolling(false);
        // The circles lay out to the frame's size, so the frame loads when the tab is first shown.
        addIFrame(iframe, true);

        List<String> languages = repositoryLanguagesByLoc(repositories);
        if (!languages.isEmpty()) {
            landscapeReport.startDiv("margin: 4px 0 16px 0; line-height: 26px;");
            languages.forEach(lang -> landscapeReport.addHtmlContent(
                    "<span style='display: inline-block; margin-right: 18px; white-space: nowrap;'>"
                            + "<span style='display: inline-block; width: 14px; height: 14px; border-radius: 3px; "
                            + "border: 1px solid #ccc; vertical-align: middle; background-color: " + LanguageColors.getColor(lang) + ";'></span>"
                            + "&nbsp;" + lang + "</span>"));
            landscapeReport.endDiv();
        }
    }

    private void renderSubLandscapeDependenciesViaContributors() {
        GraphvizDependencyRenderer renderer = new GraphvizDependencyRenderer();
        renderer.setMaxNumberOfDependencies(100);
        renderer.setDefaultNodeFillColor("deepskyblue2");
        renderer.setOrientation("LR");
        renderer.setTypeGraph();
        List<ComponentDependency> dependencies = landscapeAnalysisResults.getSubLandscapeDependenciesViaRepositoriesWithSameContributors();
        String graphvizContent = renderer.getMermaidContent(landscapeAnalysisResults.getLevel1SubLandscapes().stream().collect(Collectors.toCollection(ArrayList::new)), landscapeAnalysisResults.getSubLandscapeIndirectDependenciesViaRepositoriesWithSameContributors());

        landscapeReport.startDetailsBlock("show sub-landscape/repository dependencies...");
        landscapeReport.addGraphvizFigure("sub_landscape_dependencies_same_contributors", "Extension dependencies", graphvizContent);
        addDownloadLinks("sub_landscape_dependencies_same_contributors");
        landscapeReport.endDetailsBlock();
        landscapeReport.addLineBreak();
        landscapeReport.addNewTabLink(" - show dependencies as 2D force graph&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON, "visuals/sub_landscape_dependencies_same_contributors_force_2d.html");
        landscapeReport.addNewTabLink(" - show dependencies as 3D force graph&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON, "visuals/sub_landscape_dependencies_same_contributors_force_3d.html");
        new Force3DGraphExporter().export2D3DForceGraph(dependencies, reportsFolder, "sub_landscape_dependencies_same_contributors");

    }

    private void renderSubLandscapeDependenciesViaRepoName() {
        GraphvizDependencyRenderer renderer = new GraphvizDependencyRenderer();
        renderer.setMaxNumberOfDependencies(100);
        renderer.setDefaultNodeFillColor("deepskyblue2");
        renderer.setOrientation("LR");
        renderer.setTypeGraph();
        List<ComponentDependency> dependencies = landscapeAnalysisResults.getSubLandscapeDependenciesViaRepositoriesWithSameName();
        String graphvizContent = renderer.getMermaidContent(landscapeAnalysisResults.getLevel1SubLandscapes().stream().collect(Collectors.toCollection(ArrayList::new)), landscapeAnalysisResults.getSubLandscapeIndirectDependenciesViaRepositoriesWithSameName());

        landscapeReport.startDetailsBlock("show sub-landscape/repository dependencies...");
        landscapeReport.addGraphvizFigure("sub_landscape_dependencies_same_name_repos", "Extension dependencies", graphvizContent);
        addDownloadLinks("sub_landscape_dependencies_same_name_repos");
        landscapeReport.endDetailsBlock();
        landscapeReport.addLineBreak();
        landscapeReport.addNewTabLink(" - show dependencies as 2D force graph&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON, "visuals/sub_landscape_dependencies_same_name_repos_force_2d.html");
        landscapeReport.addNewTabLink(" - show dependencies as 3D force graph&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON, "visuals/sub_landscape_dependencies_same_name_repos_force_3d.html");
        new Force3DGraphExporter().export2D3DForceGraph(dependencies, reportsFolder, "sub_landscape_dependencies_same_name_repos");

    }

    private void getHiddenFilesTagGroup(List<RepositoryAnalysisResults> repositories, List<TagGroup> extensionTagGroups) {
        Set<String> hiddenFiles = new HashSet<>();
        Set<String> hiddenFolders = new HashSet<>();
        repositories.forEach(repository -> {
            repository.getFiles().forEach(path -> {
                File file = new File(path.getPath());
                String name = file.getName();
                if (name.startsWith(".")) {
                    hiddenFiles.add(name);
                }
                File parentFile = file.getParentFile();
                while (parentFile != null) {
                    if (parentFile.getName().startsWith(".")) {
                        hiddenFolders.add(parentFile.getName());
                    }
                    parentFile = parentFile.getParentFile();
                }
            });
        });

        TagGroup hiddenFoldersTags = new TagGroup("hidden folders");
        hiddenFoldersTags.setDescription("folders with \".*\" like names");
        hiddenFoldersTags.setColor("lightgrey");

        hiddenFolders.forEach(hiddenFolder -> {
            RepositoryTag tag = new RepositoryTag();
            tag.setGroup(hiddenFoldersTags);
            tag.setTag(hiddenFolder);
            tag.getPathPatterns().add("(|\\/)" + hiddenFolder.replaceAll("\\.", "[.]").replaceAll("\\-", "[-]") + "/.*");
            hiddenFoldersTags.getRepositoryTags().add(tag);
        });

        TagGroup hiddenFileTags = new TagGroup("hidden files");
        hiddenFileTags.setDescription("files with \".*\" like names");
        hiddenFileTags.setColor("lightgrey");

        hiddenFiles.forEach(hiddenFile -> {
            RepositoryTag tag = new RepositoryTag();
            tag.setGroup(hiddenFileTags);
            tag.setTag(hiddenFile);
            tag.getPathPatterns().add("(|\\/)" + hiddenFile.replaceAll("\\.", "[.]").replaceAll("\\-", "[-]"));
            hiddenFileTags.getRepositoryTags().add(tag);
        });

        extensionTagGroups.add(hiddenFoldersTags);
        extensionTagGroups.add(hiddenFileTags);
    }

    private TagMap updateTagsData(LandscapeAnalysisResults landscapeAnalysisResults, List<TagGroup> tagGroups, List<RepositoryAnalysisResults> repositories) {
        final TagMap customTagsMap;
        ProcessingStopwatch.start("reporting/tags/custom tags map");
        customTagsMap = new TagMap(landscapeAnalysisResults, tagGroups);
        customTagsMap.updateTagMap(repositories);
        ProcessingStopwatch.end("reporting/tags/custom tags map");

        ProcessingStopwatch.start("reporting/tags/extensions tags map");
        extensionTagGroups = getExtensionTagGroups();
        getHiddenFilesTagGroup(repositories, extensionTagGroups);
        extensionsTagsMap = new TagMap(landscapeAnalysisResults, extensionTagGroups);
        extensionsTagsMap.updateTagMap(repositories);
        ProcessingStopwatch.end("reporting/tags/extensions tags map");


        return customTagsMap;
    }

    public static List<ContributionTimeSlot> getContributionDays(List<ContributionTimeSlot> contributorsPerDayOriginal, int pastDays, String lastCommitDate) {
        List<ContributionTimeSlot> contributorsPerDay = new ArrayList<>(contributorsPerDayOriginal);
        List<String> slots = contributorsPerDay.stream().map(slot -> slot.getTimeSlot()).collect(Collectors.toCollection(ArrayList::new));
        List<String> pastDates = DateUtils.getPastDays(pastDays, lastCommitDate);
        pastDates.forEach(pastDate -> {
            if (!slots.contains(pastDate)) {
                contributorsPerDay.add(new ContributionTimeSlot(pastDate, Thresholds.defaultCommitFilesCountThresholds()));
            }
        });
        return contributorsPerDay;
    }

    public static List<ContributionTimeSlot> getContributionWeeks(List<ContributionTimeSlot> contributorsPerWeekOriginal, int pastWeeks, String lastCommitDate) {
        List<ContributionTimeSlot> contributorsPerWeek = new ArrayList<>(contributorsPerWeekOriginal);
        List<String> slots = contributorsPerWeek.stream().map(slot -> slot.getTimeSlot()).collect(Collectors.toCollection(ArrayList::new));
        List<String> pastDates = DateUtils.getPastWeeks(pastWeeks, lastCommitDate);
        pastDates.forEach(pastDate -> {
            if (!slots.contains(pastDate)) {
                contributorsPerWeek.add(new ContributionTimeSlot(pastDate, Thresholds.defaultCommitFilesCountThresholds()));
            }
        });
        return contributorsPerWeek;
    }

    public static List<ContributionTimeSlot> getContributionYears(List<ContributionTimeSlot> contributorsPerWeekOriginal, int pastYears, String lastCommitDate) {
        List<ContributionTimeSlot> contributorsPerWeek = new ArrayList<>(contributorsPerWeekOriginal);
        List<String> slots = contributorsPerWeek.stream().map(slot -> slot.getTimeSlot()).collect(Collectors.toCollection(ArrayList::new));
        List<String> pastDates = DateUtils.getPastYears(pastYears, lastCommitDate);
        pastDates.forEach(pastDate -> {
            if (!slots.contains(pastDate)) {
                contributorsPerWeek.add(new ContributionTimeSlot(pastDate, Thresholds.defaultCommitFilesCountThresholds()));
            }
        });
        return contributorsPerWeek;
    }

    private List<RepositoryAnalysisResults> getRepositories() {
        return landscapeAnalysisResults.getFilteredRepositoryAnalysisResults();
    }

    private int getPathDepth(String path) {
        return path.replace("\\", "/")
                .replace("/_sokrates_landscape/index.html", "")
                .split("/").length;
    }

    // Virtual landscapes are flat (treated as level 1); folder sub-landscapes use their path depth.
    private int subLandscapeDepth(SubLandscapeLink subLandscape) {
        return subLandscape.isVirtual() ? 1 : getPathDepth(subLandscape.getIndexFilePath());
    }

    private void addSubLandscapeSection(List<SubLandscapeLink> subLandscapes) {
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        final int maxDepth = configuration.getMaxSublandscapeDepth();
        List<SubLandscapeLink> links = subLandscapes.stream().filter(l -> maxDepth == 0 || subLandscapeDepth(l) <= maxDepth).collect(Collectors.toList());
        if (links.size() > 0) {
            Collections.sort(links, Comparator.comparing(a -> getLabel(a).toLowerCase()));
            landscapeReport.startDiv("margin: 12px; margin-bottom: 22px");

            landscapeReport.addHtmlContent("zoomable circles: ");
            landscapeReport.addNewTabLink("contributors (30d)", "visuals/sub_landscapes_zoomable_circles_" + CONTRIBUTORS_30_D + ".html");
            landscapeReport.addHtmlContent(" | ");
            landscapeReport.addNewTabLink("commits (30d)", "visuals/sub_landscapes_zoomable_circles_" + COMMITS_30_D + ".html");
            landscapeReport.addHtmlContent(" | ");
            landscapeReport.addNewTabLink("lines of code (main)", "visuals/sub_landscapes_zoomable_circles_" + MAIN_LOC + ".html");
            landscapeReport.addLineBreak();
            landscapeReport.addHtmlContent("zoomable sunburst: ");
            landscapeReport.addNewTabLink("contributors (30d)", "visuals/sub_landscapes_zoomable_sunburst_" + CONTRIBUTORS_30_D + ".html");
            landscapeReport.addHtmlContent(" | ");
            landscapeReport.addNewTabLink("commits (30d)", "visuals/sub_landscapes_zoomable_sunburst_" + COMMITS_30_D + ".html");
            landscapeReport.addHtmlContent(" | ");
            landscapeReport.addNewTabLink("lines of code (main)", "visuals/sub_landscapes_zoomable_sunburst_" + MAIN_LOC + ".html");
            landscapeReport.addLineBreak();
            landscapeReport.addLineBreak();

            landscapeReport.startTable();
            landscapeReport.addTableHeader("", "", "repositories", "main loc", "test loc", "other loc", "commits<br>(all time)", "contributors<br>(30 days)", "commits<br>(30 days)", "commit period");
            String prevRoot[] = {""};
            List<LandscapeAnalysisResultsReadData> loadedSubLandscapes = new ArrayList<>();
            links.stream().sorted((a, b) -> compareSubLandscapeLinks(a, b)).forEach(subLandscape -> {
                LOG.info("Adding " + subLandscape.getIndexFilePath());
                String labelText = StringUtils.removeEnd(getLabel(subLandscape), "/");
                String label = labelText;
                String style = "";
                String root = label.replaceAll("/.*", "");
                boolean isRoot;
                if (!prevRoot[0].equals(root)) {
                    isRoot = true;
                    label = "<b>" + label + "</b>";
                    style = "color: var(--sk-text, black); font-weight: bold;";
                } else {
                    isRoot = false;
                    int lastIndex = label.lastIndexOf("/");
                    label = "<span style='color: lightgrey'>" + label.substring(0, lastIndex + 1) + "</span>" + label.substring(lastIndex + 1) + "";
                    style = "color: grey; font-size: 90%";
                }
                String linkPrefix = subLandscapePrefix(subLandscape);
                String href = linkPrefix + subLandscape.getIndexFilePath();
                LandscapeAnalysisResultsReadData subLandscapeAnalysisResults = getSubLandscapeAnalysisResults(subLandscape);
                landscapeReport.startTableRow(style);
                LandscapeConfiguration subLandscapeConfig = getSubLandscapeConfig(subLandscape);
                // getSubLandscapeConfig returns null when the sub-landscape's config.json is missing
                // or unreadable (e.g. a stale folder link, or a child report that did not finish
                // generating). Fall back to defaults so the row still renders instead of crashing the
                // whole parent report — mirrors the null-tolerance below for subLandscapeAnalysisResults.
                if (subLandscapeConfig == null) {
                    subLandscapeConfig = new LandscapeConfiguration();
                }
                Metadata metadata = subLandscapeConfig.getMetadata();
                landscapeReport.addTableCell(!labelText.contains("/") ? ("<a href='" + href + "' target='_blank'>" +
                        (StringUtils.isNotBlank(metadata.getLogoLink())
                                ? "<img src='" + getLogoLink(linkPrefix + subLandscape.getIndexFilePath().replace("/index.html", ""), metadata.getLogoLink()) + "' " +
                                "style='vertical-align: middle; width: 24px' " +
                                "onerror=\"this.onerror=null;this.src='https://zeljkoobrenovic.github.io/sokrates-media/icons/landscape.png'\">"
                                : "<img src='https://zeljkoobrenovic.github.io/sokrates-media/icons/landscape.png' style='vertical-align: middle; width: 24px'>") +
                        "</a>") : "", "text-align: center;");

                landscapeReport.startTableCell();
                landscapeReport.addNewTabLink(label, href);
                loadedSubLandscapes.add(subLandscapeAnalysisResults);
                landscapeReport.endTableCell();
                landscapeReport.startTableCell("text-align: right;");
                if (subLandscapeAnalysisResults != null) {
                    landscapeReport.addHtmlContent(FormattingUtils.formatCount(subLandscapeAnalysisResults.getRepositoriesCount()) + "");
                }
                landscapeReport.endTableCell();
                landscapeReport.startTableCell("text-align: right;");
                if (subLandscapeAnalysisResults != null) {
                    landscapeReport.addHtmlContent(FormattingUtils.formatCount(subLandscapeAnalysisResults.getMainLoc()) + "");
                }
                landscapeReport.endTableCell();
                landscapeReport.startTableCell("text-align: right;");
                if (subLandscapeAnalysisResults != null) {
                    landscapeReport.addHtmlContent(FormattingUtils.formatCount(subLandscapeAnalysisResults.getTestLoc()) + "");
                }
                landscapeReport.endTableCell();
                landscapeReport.endTableCell();
                landscapeReport.startTableCell("text-align: right;");
                if (subLandscapeAnalysisResults != null) {
                    int other = subLandscapeAnalysisResults.getBuildAndDeploymentLoc()
                            + subLandscapeAnalysisResults.getGeneratedLoc() + subLandscapeAnalysisResults.getOtherLoc();
                    landscapeReport.addHtmlContent("<span style='color: lightgrey'>" + FormattingUtils.formatCount(other) + "</span>");
                }
                landscapeReport.endTableCell();
                landscapeReport.startTableCell("text-align: right;");
                if (subLandscapeAnalysisResults != null) {
                    landscapeReport.addHtmlContent(FormattingUtils.formatCount(subLandscapeAnalysisResults.getCommitsCount()) + "");
                }
                landscapeReport.endTableCell();
                landscapeReport.startTableCell("text-align: right;");
                if (subLandscapeAnalysisResults != null) {
                    landscapeReport.addHtmlContent(FormattingUtils.formatCount(subLandscapeAnalysisResults.getRecentContributorsCount()) + "");
                }
                landscapeReport.endTableCell();
                landscapeReport.startTableCell("text-align: right;");
                if (subLandscapeAnalysisResults != null) {
                    landscapeReport.addHtmlContent(FormattingUtils.formatCount(subLandscapeAnalysisResults.getCommitsCount30Days()) + "");
                }
                landscapeReport.endTableCell();
                landscapeReport.startTableCell("text-align: right; font-size: 70%");
                if (subLandscapeAnalysisResults != null) {
                    String firstYear = DateUtils.getYear(subLandscapeAnalysisResults.getFirstCommitDate());
                    String lastYear = DateUtils.getYear(subLandscapeAnalysisResults.getLatestCommitDate());
                    landscapeReport.addHtmlContent(firstYear);
                    landscapeReport.addHtmlContent("-");
                    landscapeReport.addHtmlContent(lastYear);
                    try {
                        int first = Integer.parseInt(firstYear);
                        int last = Integer.parseInt(lastYear);
                        if (last >= first) {
                            int width = Math.min(20, last - first + 1) * 7;
                            String periodStyle = "margin-left: auto; margin-right: 0; margin-top: 2px; padding: 0; width: " + width + "px;";
                            if (!isRoot) {
                                periodStyle += "background-color: lightgrey; height: 4px;";
                            } else {
                                periodStyle += "height: 7px; background-color: green;";
                            }
                            landscapeReport.addContentInDiv("", periodStyle);
                        }
                    } catch (NumberFormatException e) {
                    }
                }
                landscapeReport.endTableCell();
                landscapeReport.endTableRow();

                prevRoot[0] = root;
            });
            landscapeReport.endTable();

            landscapeReport.endDiv();
        }

    }

    private int compareSubLandscapeLinks(SubLandscapeLink a, SubLandscapeLink b) {
        if (a.getLandscapeAnalysisResults() != null && b.getLandscapeAnalysisResults() != null) {
            return b.getLandscapeAnalysisResults().getFirstCommitDate().compareTo(a.getLandscapeAnalysisResults().getFirstCommitDate());
        }

        return 0;
    }

    private String getLogoLink(String repositoryLinkPrefix, String link) {
        return link.startsWith("/") || link.contains("://") || link.startsWith("data:image")
                ? link
                : StringUtils.appendIfMissing(repositoryLinkPrefix, "/") + link;
    }

    private VisualizationItem getParent(Map<String, VisualizationItem> parents, List<String> pathElements) {
        String parentName = "";
        for (int i = 0; i < pathElements.size() - 1; i++) {
            if (parentName.length() > 0) {
                parentName += "/";
            }
            parentName += pathElements.get(i);
        }

        if (parents.containsKey(parentName)) {
            return parents.get(parentName);
        }

        VisualizationItem newParent = new VisualizationItem(parentName, 0);
        parents.put(parentName, newParent);

        if (parentName.length() > 0) {
            getParent(parents, pathElements.subList(0, pathElements.size() - 1)).getChildren().add(newParent);
        }

        return newParent;
    }

    private void exportZoomableCircles(String type, List<RepositoryAnalysisResults> repositoryAnalysisResults, ZommableCircleCountExtractors zommableCircleCountExtractors) {
        VirtualLandscapesConfig virtualLandscapes = landscapeAnalysisResults.getConfiguration().getVirtualLandscapes();
        List<VisualizationItem> rootChildren;
        if (VirtualLandscapeBuilder.hasVirtualLandscapes(virtualLandscapes)) {
            // When virtual landscapes are configured, group repositories into a circle per virtual
            // landscape (and a Remainder) instead of by folder path, recursing for nested virtual
            // landscapes. This gives a meaningful hierarchy even when repositories sit flat.
            rootChildren = buildVirtualLandscapeCircles(virtualLandscapes, repositoryAnalysisResults, zommableCircleCountExtractors);
        } else {
            rootChildren = buildFolderPathCircles(repositoryAnalysisResults, zommableCircleCountExtractors);
        }
        try {
            File folder = new File(reportsFolder, "visuals");
            folder.mkdirs();
            FileUtils.write(new File(folder, "sub_landscapes_zoomable_circles_" + type + ".html"), new VisualizationTemplate().renderZoomableCircles(rootChildren), UTF_8);
            FileUtils.write(new File(folder, "sub_landscapes_zoomable_sunburst_" + type + ".html"), new VisualizationTemplate().renderZoomableSunburst(rootChildren), UTF_8);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // File name of the Overview tab's repositories circle-packing chart (size = main LOC, color =
    // main language), written into <reports>/visuals/ and iframed at the bottom of the Overview tab.
    private static final String REPOSITORIES_BUBBLE_CHART_FILE_NAME = "repositories_bubble_chart.html";

    // Builds + writes the language-colored repositories circle-packing chart. Each repository is a
    // leaf sized by main LOC and colored by its main language; grouping (zoomable) mirrors the
    // sub-landscape circles — by virtual landscape when configured, else by folder path when there
    // are sub-landscapes, else a flat single level. Uses renderZoomableCirclesColored so the data is
    // embedded inline (self-contained, opens from file://) and leaf colors are honored.
    private void exportRepositoriesBubbleChart(List<RepositoryAnalysisResults> repositories) {
        List<VisualizationItem> rootChildren = buildLanguageCircles(repositories);
        try {
            File folder = new File(reportsFolder, "visuals");
            folder.mkdirs();
            FileUtils.write(new File(folder, REPOSITORIES_BUBBLE_CHART_FILE_NAME),
                    new VisualizationTemplate().renderZoomableCirclesColored(rootChildren), UTF_8);
        } catch (IOException e) {
            LOG.warn(e);
        }
    }

    // Groups the repository circles by MAIN LANGUAGE: one (zoomable) group circle per language —
    // colored with that language's hue, so the whole group shares the color — containing the repos
    // written in it (each leaf sized by main LOC). Groups are ordered by total main LOC desc. Repos
    // with no detectable main language / zero main LOC are skipped.
    private List<VisualizationItem> buildLanguageCircles(List<RepositoryAnalysisResults> repositories) {
        List<RepositoryBubble> bubbles = new ArrayList<>();
        repositories.forEach(r -> {
            int mainLoc = r.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode();
            bubbles.add(new RepositoryBubble(r.getAnalysisResults().getMetadata().getName(), getMainLanguage(r), mainLoc));
        });
        return groupByLanguage(bubbles);
    }

    // A flattened repository for the language-grouped bubble chart: just what the chart needs.
    static class RepositoryBubble {
        final String name;
        final String lang;
        final int mainLoc;

        RepositoryBubble(String name, String lang, int mainLoc) {
            this.name = name;
            this.lang = lang;
            this.mainLoc = mainLoc;
        }
    }

    // Pure grouping: one group circle per language (ordered by total main LOC desc, then name),
    // containing a repo leaf (sized by main LOC) per repo. Only the LEAVES are colored by the
    // language hue; the group circle stays uncolored (depth gradient). Repos with a blank language
    // or zero main LOC are skipped. Package-private + static for testing.
    static List<VisualizationItem> groupByLanguage(List<RepositoryBubble> bubbles) {
        Map<String, List<RepositoryBubble>> byLang = new HashMap<>();
        Map<String, Long> locByLang = new HashMap<>();
        bubbles.forEach(b -> {
            if (b.lang != null && !b.lang.isEmpty() && b.mainLoc > 0) {
                byLang.computeIfAbsent(b.lang, k -> new ArrayList<>()).add(b);
                locByLang.merge(b.lang, (long) b.mainLoc, Long::sum);
            }
        });

        List<String> ordered = locByLang.entrySet().stream()
                .sorted((a, b) -> {
                    int byLoc = Long.compare(b.getValue(), a.getValue());
                    return byLoc != 0 ? byLoc : a.getKey().compareTo(b.getKey());
                })
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());

        List<VisualizationItem> groups = new ArrayList<>();
        ordered.forEach(lang -> {
            List<VisualizationItem> leaves = new ArrayList<>();
            byLang.get(lang).forEach(b -> {
                // Leaf label = repo name (group already shows "[lang]"); tooltip carries the detail.
                VisualizationItem leaf = new VisualizationItem(b.name, b.mainLoc);
                leaf.setColor(LanguageColors.getColor(lang));
                leaf.setTooltip(b.name + " · " + FormattingUtils.getPlainTextForNumber(b.mainLoc) + " LOC · " + lang);
                leaves.add(leaf);
            });
            int n = leaves.size();
            VisualizationItem group = new VisualizationItem("[" + lang + "] (" + n
                    + (n == 1 ? " repository)" : " repositories)"), 0);
            // The group circle is left uncolored (depth gradient) — only the leaves carry the
            // language color. inheritedColor() in the template checks the leaf before its ancestors,
            // so leaves keep their explicit color and the grouping circle stays neutral.
            group.setTooltip(lang + " · " + n + (n == 1 ? " repository" : " repositories"));
            group.setChildren(leaves);
            groups.add(group);
        });
        return groups;
    }

    // The distinct main languages present across the repositories, ordered by total main LOC desc
    // (then name) — used for the Overview chart's color legend.
    private List<String> repositoryLanguagesByLoc(List<RepositoryAnalysisResults> repositories) {
        Map<String, Long> locByLang = new HashMap<>();
        repositories.forEach(r -> {
            String lang = getMainLanguage(r);
            if (lang != null && !lang.isEmpty()) {
                locByLang.merge(lang, (long) r.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode(), Long::sum);
            }
        });
        return locByLang.entrySet().stream()
                .sorted((a, b) -> {
                    int byLoc = Long.compare(b.getValue(), a.getValue());
                    return byLoc != 0 ? byLoc : a.getKey().compareTo(b.getKey());
                })
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    private List<VisualizationItem> buildFolderPathCircles(List<RepositoryAnalysisResults> repositoryAnalysisResults, ZommableCircleCountExtractors zommableCircleCountExtractors) {
        Map<String, VisualizationItem> parents = new HashMap<>();
        VisualizationItem root = new VisualizationItem("", 0);
        parents.put("", root);

        repositoryAnalysisResults.forEach(analysisResults -> {
            String name = getRepositoryCircleName(analysisResults);
            String[] elements = name.split("/");
            LOG.info(name);
            if (elements.length > 1) {
                name = name.substring(elements[0].length() + 1);
            }
            int count = zommableCircleCountExtractors.getCount(analysisResults);
            if (count > 0) {
                VisualizationItem item = new VisualizationItem(name + " (" + FormattingUtils.getPlainTextForNumber(count) + ")", count);
                getParent(parents, Arrays.asList(elements)).getChildren().add(item);
            }
        });
        return root.getChildren();
    }

    /**
     * Builds zoomable-circle groups for a landscape that has virtual landscapes: one grouping circle
     * per virtual landscape (containing its matching repositories, recursing into nested virtual
     * landscapes) plus a Remainder circle for repositories matched by no virtual landscape. Mirrors
     * {@link VirtualLandscapeBuilder}'s include/exclude membership (multi-membership allowed).
     */
    private List<VisualizationItem> buildVirtualLandscapeCircles(VirtualLandscapesConfig virtualLandscapes,
                                                                 List<RepositoryAnalysisResults> repositories,
                                                                 ZommableCircleCountExtractors extractor) {
        List<VisualizationItem> groups = new ArrayList<>();
        boolean[] assigned = new boolean[repositories.size()];

        for (VirtualLandscapeConfig vlConfig : virtualLandscapes.getLandscapes()) {
            List<RepositoryAnalysisResults> members = new ArrayList<>();
            for (int i = 0; i < repositories.size(); i++) {
                if (matchesVirtualLandscape(repositories.get(i), vlConfig)) {
                    members.add(repositories.get(i));
                    assigned[i] = true;
                }
            }
            VisualizationItem group = new VisualizationItem(vlConfig.getMetadata().getName(), 0);
            if (VirtualLandscapeBuilder.hasVirtualLandscapes(vlConfig.getVirtualLandscapes())) {
                group.getChildren().addAll(buildVirtualLandscapeCircles(vlConfig.getVirtualLandscapes(), members, extractor));
            } else {
                group.getChildren().addAll(repositoryLeaves(members, extractor));
            }
            if (!group.getChildren().isEmpty()) {
                groups.add(group);
            }
        }

        List<RepositoryAnalysisResults> remainder = new ArrayList<>();
        for (int i = 0; i < repositories.size(); i++) {
            if (!assigned[i]) {
                remainder.add(repositories.get(i));
            }
        }
        VisualizationItem remainderGroup = new VisualizationItem(
                virtualLandscapes.getRemainderLandscapeMetadata().getName(), 0);
        remainderGroup.getChildren().addAll(repositoryLeaves(remainder, extractor));
        if (!remainderGroup.getChildren().isEmpty()) {
            groups.add(remainderGroup);
        }

        return groups;
    }

    private boolean matchesVirtualLandscape(RepositoryAnalysisResults repository, VirtualLandscapeConfig vlConfig) {
        String name = repository.getAnalysisResults().getMetadata().getName();
        List<String> include = vlConfig.getIncludeRepoNamePatterns();
        List<String> exclude = vlConfig.getExcludeRepoNamePatterns();
        boolean included = include != null && !include.isEmpty() && RegexUtils.matchesAnyPattern(name, include);
        if (!included) {
            return false;
        }
        return exclude == null || exclude.isEmpty() || !RegexUtils.matchesAnyPattern(name, exclude);
    }

    private List<VisualizationItem> repositoryLeaves(List<RepositoryAnalysisResults> repositories, ZommableCircleCountExtractors extractor) {
        List<VisualizationItem> leaves = new ArrayList<>();
        repositories.forEach(analysisResults -> {
            int count = extractor.getCount(analysisResults);
            if (count > 0) {
                String name = analysisResults.getAnalysisResults().getMetadata().getName();
                leaves.add(new VisualizationItem(name + " (" + FormattingUtils.getPlainTextForNumber(count) + ")", count));
            }
        });
        return leaves;
    }

    // The repository's main language = the dominant main-aspect extension (LOC-sorted), e.g. "java".
    // Mirrors RepositoryExport.mainLang. Returns "" when unknown.
    static String getMainLanguage(RepositoryAnalysisResults analysisResults) {
        List<NumericMetric> mainPerExtension = analysisResults.getAnalysisResults()
                .getMainAspectAnalysisResults().getLinesOfCodePerExtension();
        if (mainPerExtension != null && !mainPerExtension.isEmpty()) {
            return mainPerExtension.get(0).getName().replace("*.", "").trim().toLowerCase();
        }
        return "";
    }

    private String getRepositoryCircleName(RepositoryAnalysisResults analysisResults) {
        String name = analysisResults.getSokratesRepositoryLink().getAnalysisResultsPath().replace("\\", "/");
        name = name.replace("/data/analysisResults.json", "");
        return name;
    }

    // Virtual landscapes live inside the landscape folder, so they resolve relative to it
    // without the repository-reports prefix; folder sub-landscapes keep the prefix.
    private String subLandscapePrefix(SubLandscapeLink subLandscape) {
        return subLandscape.isVirtual() ? "" : landscapeAnalysisResults.getConfiguration().getRepositoryReportsUrlPrefix();
    }

    private LandscapeAnalysisResultsReadData getSubLandscapeAnalysisResults(SubLandscapeLink subLandscape) {
        try {
            String prefix = subLandscapePrefix(subLandscape);
            File childDataFolder = new File(new File(folder, prefix + subLandscape.getIndexFilePath()).getParentFile(), "data");
            String json = readLandscapeDataEntry(childDataFolder, "landscapeAnalysisResults.json");
            if (json == null) {
                LOG.info("No landscapeAnalysisResults.json in " + childDataFolder.getPath());
                return null;
            }
            return (LandscapeAnalysisResultsReadData) new JsonMapper().getObject(json, LandscapeAnalysisResultsReadData.class);
        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }

    // Reads a landscape data entry from a (sub-)landscape's data folder: the data/data.zip entry
    // first, then the loose data/<entryName> file (older landscapes before data.zip packaging).
    private static String readLandscapeDataEntry(File dataFolder, String entryName) {
        File zipFile = new File(dataFolder, "data.zip");
        if (zipFile.exists()) {
            ZipEntryContent entry = ZipUtils.unzipAllEntriesAsStrings(zipFile).get(entryName);
            if (entry != null) {
                return entry.getContent();
            }
        }
        File looseFile = new File(dataFolder, entryName);
        if (looseFile.exists()) {
            try {
                return FileUtils.readFileToString(looseFile, StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOG.warn("Could not read " + looseFile.getPath(), e);
            }
        }
        return null;
    }

    private LandscapeConfiguration getSubLandscapeConfig(SubLandscapeLink subLandscape) {
        try {
            String prefix = subLandscapePrefix(subLandscape);
            File resultsFile = new File(new File(folder, prefix + subLandscape.getIndexFilePath()).getParentFile(), "config.json");
            LOG.info(resultsFile.getPath());
            String json = FileUtils.readFileToString(resultsFile, StandardCharsets.UTF_8);
            return (LandscapeConfiguration) new JsonMapper().getObject(json, LandscapeConfiguration.class);
        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }

    private String getLabel(SubLandscapeLink subLandscape) {
        if (subLandscape.isVirtual() && StringUtils.isNotBlank(subLandscape.getLabel())) {
            return subLandscape.getLabel();
        }
        return subLandscape.getIndexFilePath()
                .replaceAll("(/|\\\\)_sokrates_landscape(/|\\\\).*", "");
    }

    private void addBigSummary(LandscapeAnalysisResults landscapeAnalysisResults) {
        landscapeReport.startDiv("margin-top: 0px;");
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        int size = getRepositories().size();
        addFreshInfoBlock(FormattingUtils.getSmallTextForNumber(size), (size == 1 ? "repository" : "repositories"),
                "", "all repositories updated after " + configuration.getIgnoreRepositoriesLastUpdatedBefore() + " with at least " + FormattingUtils.formatCountPlural(configuration.getRepositoryThresholdContributors(), "contributor", "contributors"), REPOSITORIES_COLOR, "repository");
        addLocInfoBlock(landscapeAnalysisResults);
        int mainLoc1YearActive = landscapeAnalysisResults.getMainLoc1YearActive();
        int totalValue = getSumOfValues(overallFileLastModifiedDistribution);
        addActiveCodeBlock(landscapeAnalysisResults, totalValue);

        List<ContributorRepositories> contributors = landscapeAnalysisResults.getContributors();
        long contributorsCount = contributors.size();
        if (contributorsCount > 0) {
            int recentContributorsCount = landscapeAnalysisResults.getRecentContributorsCount(contributors);
            int locPerRecentContributor = 0;
            if (recentContributorsCount > 0) {
                locPerRecentContributor = (int) Math.round((double) mainLoc1YearActive / recentContributorsCount);
            }
            addPeopleInfoBlock(FormattingUtils.getSmallTextForNumber(recentContributorsCount), "recent contributors",
                    "(past 30 days)", getExtraPeopleInfo(contributors, contributorsCount) + "\n" + FormattingUtils.formatCount(locPerRecentContributor) + " active lines of code per recent contributor");
        }

        // Scope toggle over the Overview summary's per-year activity chart. The per-year bars (churn,
        // commits, contributors) filter by scope; the headline trend cards stay all-scope (summary
        // figures). Only "All" shows when there is no per-scope contributor data (older analyses).
        boolean showTrends = configuration.isShowContributorsTrendsOnFirstTab();
        java.util.LinkedHashMap<String, Runnable> summaryScopePanels = new java.util.LinkedHashMap<>();
        getAvailableSummaryScopes().forEach(scope -> {
            String label = nl.obren.sokrates.reports.generators.statichtml.ContributorsReportUtils.SCOPE_LABELS.get(scope);
            summaryScopePanels.put(label, () -> {
                String prev = currentSummaryScope;
                currentSummaryScope = scope;
                try { addContributorsPerYear(showTrends); } finally { currentSummaryScope = prev; }
            });
        });
        summaryScopePanels.put("All", () -> {
            String prev = currentSummaryScope;
            currentSummaryScope = ContributorTimeSlots.ALL_SCOPE;
            try { addContributorsPerYear(showTrends); } finally { currentSummaryScope = prev; }
        });
        nl.obren.sokrates.reports.generators.statichtml.ContributorsReportUtils.addScopeToggle(landscapeReport, "landscape_summary_activity_scope", summaryScopePanels);

        landscapeReport.endDiv();
        landscapeReport.addLineBreak();
    }

    private void addBigRepositoriesSummary(LandscapeAnalysisResults landscapeAnalysisResults) {
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        landscapeAnalysisResults.getRecentContributorsCount(landscapeAnalysisResults.getContributors());
        List<RepositoryAnalysisResults> repositories = getRepositories();
        int recentSize = (int) repositories.stream().filter(p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount30Days() > 0).count();
        int recentLoc = repositories.stream().filter(p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount30Days() > 0).map(p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode()).reduce(0, (a, b) -> a + b);

        String style = "margin-right: 8px";
        landscapeReport.startDiv(style);

        int size = repositories.size();
        int locAll = landscapeAnalysisResults.getMainLoc();
        int size90Days = (int) repositories.stream().filter(p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount90Days() > 0).count();
        int loc90Days = repositories.stream().filter(p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount90Days() > 0).map(p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode()).reduce(0, (a, b) -> a + b);
        int size180Days = (int) repositories.stream().filter(p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount180Days() > 0).count();
        int loc180Days = repositories.stream().filter(p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount180Days() > 0).map(p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode()).reduce(0, (a, b) -> a + b);
        int size365Days = (int) repositories.stream().filter(p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount365Days() > 0).count();
        int loc365Days = repositories.stream().filter(p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount365Days() > 0).map(p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode()).reduce(0, (a, b) -> a + b);
        String contributorConstraint = " with at least " + FormattingUtils.formatCountPlural(configuration.getRepositoryThresholdContributors(), "contributor", "repository");
        addInfoBlock(FormattingUtils.getSmallTextForNumber(size), "all time",
                FormattingUtils.getSmallTextForNumber(locAll) + " LOC",
                "all repositories updated after " + configuration.getIgnoreRepositoriesLastUpdatedBefore() + " with at least " + contributorConstraint, REPOSITORIES_COLOR, "repository");
        addInfoBlock(FormattingUtils.getSmallTextForNumber(size365Days), "past 365d",
                FormattingUtils.getSmallTextForNumber(loc365Days) + " LOC (" + FormattingUtils.getFormattedPercentage(100.0 * loc365Days / Math.max(1, locAll)) + "%)",
                "all repositories updated in the past 365 days with at least " + contributorConstraint, REPOSITORIES_COLOR, "repository");
        addInfoBlock(FormattingUtils.getSmallTextForNumber(size180Days), "past 180d",
                FormattingUtils.getSmallTextForNumber(loc180Days) + " LOC (" + FormattingUtils.getFormattedPercentage(100.0 * loc180Days / Math.max(1, locAll)) + "%)",
                "all repositories updated in the past 180 days with at least " + contributorConstraint, REPOSITORIES_COLOR, "repository");
        addInfoBlock(FormattingUtils.getSmallTextForNumber(size90Days), "past 90d",
                FormattingUtils.getSmallTextForNumber(loc90Days) + " LOC (" + FormattingUtils.getFormattedPercentage(100.0 * loc90Days / Math.max(1, locAll)) + "%)",
                "all repositories updated in the past 90 days with at least " + contributorConstraint, REPOSITORIES_COLOR, "repository");
        addFreshInfoBlock(FormattingUtils.getSmallTextForNumber(recentSize), "past 30d",
                FormattingUtils.getSmallTextForNumber(recentLoc) + " LOC (" + FormattingUtils.getFormattedPercentage(100.0 * recentLoc / Math.max(1, locAll)) + "%)",
                "all repositories updated in the past 30 days with at least " + contributorConstraint, REPOSITORIES_COLOR, "repository");
        landscapeReport.endDiv();
    }

    private void addCorrelations() {
        List<RepositoryAnalysisResults> repositories = landscapeAnalysisResults.getRepositoryAnalysisResults();
        CorrelationDiagramGenerator<RepositoryAnalysisResults> correlationDiagramGenerator = new CorrelationDiagramGenerator<>(landscapeReport, repositories);
        // Each diagram in its own collapsible details block (summary = "title: N points").
        correlationDiagramGenerator.setCollapsible(true);

        correlationDiagramGenerator.addCorrelations("Recent Contributors vs. Commits (30 days)", "commits (30d)", "recent contributors (30d)",
                p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount30Days(),
                p -> p.getAnalysisResults().getContributorsAnalysisResults().getContributors().stream().filter(c -> c.isActive(Contributor.RECENTLY_ACTIVITY_THRESHOLD_DAYS)).count(),
                p -> p.getAnalysisResults().getMetadata().getName());

        correlationDiagramGenerator.addCorrelations("Recent Contributors vs. Repository Main LOC", "main LOC", "recent contributors (30d)",
                p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode(),
                p -> p.getAnalysisResults().getContributorsAnalysisResults().getContributors().stream().filter(c -> c.isActive(Contributor.RECENTLY_ACTIVITY_THRESHOLD_DAYS)).count(),
                p -> p.getAnalysisResults().getMetadata().getName());

        correlationDiagramGenerator.addCorrelations("Recent Commits (30 days) vs. Repository Main LOC", "main LOC", "commits (30d)",
                p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode(),
                p -> p.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount30Days(),
                p -> p.getAnalysisResults().getMetadata().getName());

        correlationDiagramGenerator.addCorrelations("Age in Years vs. Repository Main LOC", "main LOC", "age (years)",
                p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode(),
                p -> Math.round(10 * p.getAnalysisResults().getFilesHistoryAnalysisResults().getAgeInDays() / 365.0) / 10.0,
                p -> p.getAnalysisResults().getMetadata().getName());

        correlationDiagramGenerator.addCorrelations("Number of Files vs. Repository Main LOC", "main LOC", "# main files",
                p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode(),
                p -> p.getAnalysisResults().getMainAspectAnalysisResults().getFilesCount(),
                p -> p.getAnalysisResults().getMetadata().getName());

        correlationDiagramGenerator.addCorrelations("Duplication vs. Repository Main LOC", "main LOC", "% duplication",
                p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode(),
                p -> Math.round(10 * p.getAnalysisResults().getDuplicationAnalysisResults().getOverallDuplication().getDuplicationPercentage().doubleValue()) / 10.0,
                p -> p.getAnalysisResults().getMetadata().getName());
    }

    private void addActiveCodeBlock(LandscapeAnalysisResults landscapeAnalysisResults, int locAll) {
        int mainLocActive = landscapeAnalysisResults.getMainLoc1YearActive();
        addInfoBlock(FormattingUtils.getSmallTextForNumber(mainLocActive), "main code touched", "1 year (" + FormattingUtils.getFormattedPercentage(100.0 * mainLocActive / Math.max(1, locAll)) + "%)",
                "files updated in past year", MAIN_LOC_FRESH_COLOR, "touch");
        int mainLocNew = landscapeAnalysisResults.getMainLocNew();
        addInfoBlock(FormattingUtils.getSmallTextForNumber(mainLocNew),
                "new main code", "1 year (+" + FormattingUtils.getFormattedPercentage(100.0 * mainLocNew / Math.max(1, locAll)) + "%)",
                "files created in past year", MAIN_LOC_FRESH_COLOR, "new");
    }

    private void addLocInfoBlock(LandscapeAnalysisResults landscapeAnalysisResults) {
        int mainLoc = landscapeAnalysisResults.getMainLoc();
        int secondaryLoc = landscapeAnalysisResults.getSecondaryLoc();
        int mainFilesCount = landscapeAnalysisResults.getMainFilesCount();
        int secondaryFilesCount = landscapeAnalysisResults.getSecondaryFilesCount();
        addFreshInfoBlock(FormattingUtils.getSmallTextForNumber(mainLoc), "lines of main code", FormattingUtils.getSmallTextForNumber(mainFilesCount) + " files", "main lines of code", MAIN_LOC_COLOR, "main");
        addFreshInfoBlock(FormattingUtils.getSmallTextForNumber(secondaryLoc), "lines of other code", FormattingUtils.getSmallTextForNumber(secondaryFilesCount) + " files", "test, build & deployment, generated, all other code in scope", TEST_LOC_COLOR, "build");
    }

    private void addIFrames(List<WebFrameLink> iframes) {
        if (iframes.size() > 0) {
            iframes.forEach(iframe -> {
                addIFrame(iframe);
            });
        }
    }

    private void addIFrame(WebFrameLink iframe) {
        addIFrame(iframe, false);
    }

    // lazy: the frame gets its src when its tab is first shown (data-sk-src, see sokratesShowTab)
    private void addIFrame(WebFrameLink iframe, boolean lazy) {
        if (StringUtils.isNotBlank(iframe.getTitle())) {
            String title;
            if (StringUtils.isNotBlank(iframe.getMoreInfoLink())) {
                title = "<a href='" + iframe.getMoreInfoLink() + "' target='_blank' style='text-decoration: none'>" + iframe.getTitle() + "</a>";
                title += "&nbsp;&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON;
            } else {
                title = iframe.getTitle();
            }
            landscapeReport.startSubSection(title, "");
        }
        String style = StringUtils.defaultIfBlank(iframe.getStyle(), "width: 100%; height: 200px; border: 1px solid lightgrey;");
        landscapeReport.addHtmlContent("<iframe " + (lazy ? "data-sk-src='" : "src='") + iframe.getSrc()
                + "' frameborder='0' style='" + style + "'"
                + (iframe.getScrolling() ? "" : " scrolling='no' ")
                + "></iframe>");
        if (StringUtils.isNotBlank(iframe.getTitle())) {
            landscapeReport.endSection();
        }
    }

    private void addExtensions() {
        addLinesOfCodePerExtension();
        if (landscapeAnalysisResults.getRecentContributorsCount(landscapeAnalysisResults.getContributors()) > 0) {
            landscapeReport.startDetailsBlock("", "Contributors per file extensions (past 30 days)...");
            addContributorsPerExtension(true);
            landscapeReport.endDetailsBlock();
        }
        landscapeReport.addLineBreak();

        addIFrames(landscapeAnalysisResults.getConfiguration().getiFramesAtStart());

        // No Tags section here — tags live in the Repositories tab (addExtensionsAndTagsSections).
        landscapeReport.addLineBreak();
    }

    // One section with a tab per scope that has files (Main, Test, ..., Unscoped, All).
    private void addLinesOfCodePerExtension() {
        int threshold = landscapeAnalysisResults.getConfiguration().getExtensionThresholdLoc();
        Map<String, Runnable> scopePanels = new LinkedHashMap<>();
        nl.obren.sokrates.reports.generators.statichtml.ContributorsReportUtils.SCOPE_LABELS.forEach((scope, label) ->
                addExtensionsPanel(scopePanels, label, LandscapeAnalysisResults.CodeCategory.valueOf(scope.toUpperCase(Locale.ROOT))));
        addExtensionsPanel(scopePanels, "All", LandscapeAnalysisResults.CodeCategory.ALL);

        landscapeReport.startSubSection("Lines of Code Per File Extension", threshold >= 1 ? threshold + "+ lines of code" : "");
        nl.obren.sokrates.reports.generators.statichtml.ContributorsReportUtils.addScopeToggle(landscapeReport, "landscape_extensions_scope", scopePanels);
        String excludedExtensions = landscapeAnalysisResults.getConfiguration().getIgnoreExtensions().stream().collect(Collectors.joining(", "));
        if (StringUtils.isNotBlank(excludedExtensions)) {
            landscapeReport.addParagraph("The following extensions are configured not to be displayed: [" + excludedExtensions + "]", "margin-top: 12px; font-size: 70%; color: grey;");
        }
        landscapeReport.endSection();
    }

    private void addExtensionsPanel(Map<String, Runnable> scopePanels, String label, LandscapeAnalysisResults.CodeCategory category) {
        // Unscoped values are numbers of files, so the lines of code threshold does not apply to them.
        int threshold = category == LandscapeAnalysisResults.CodeCategory.UNSCOPED ? 0 : landscapeAnalysisResults.getConfiguration().getExtensionThresholdLoc();
        List<NumericMetric> extensions = LandscapeGeneratorUtils.mergeAndFilterExtensions(landscapeAnalysisResults,
                landscapeAnalysisResults.getLinesOfCodePerExtension(category), threshold);
        if (!extensions.isEmpty()) {
            scopePanels.put(label, () -> addExtensions(label, extensions, category));
        }
    }

    private void addExtensions(String label, List<NumericMetric> extensions, LandscapeAnalysisResults.CodeCategory category) {
        String count = " (" + FormattingUtils.formatCountPlural(extensions.size(), "file extension", "file extensions") + ")";
        landscapeReport.startDiv("margin: 0 0 12px 10px; color: var(--sk-text-muted, grey);");
        if (category == LandscapeAnalysisResults.CodeCategory.UNSCOPED) {
            landscapeReport.addHtmlContent("Number of files in no scope" + count
                    + ": found in the git history only (deleted, moved or excluded), not analyzed, so without lines of code");
        } else {
            landscapeReport.addHtmlContent("Lines of code in " + label.toLowerCase() + " code" + count);
        }
        if (category == LandscapeAnalysisResults.CodeCategory.MAIN) {
            landscapeReport.addHtmlContent(" | ");
            landscapeReport.addNewTabLink("bubble chart", "visuals/bubble_chart_extensions.html");
            landscapeReport.addHtmlContent(" | ");
            landscapeReport.addNewTabLink("tree map", "visuals/tree_map_extensions.html");
        }
        landscapeReport.endDiv();
        landscapeReport.startDiv("");
        int maxVisible = 25;
        extensions.stream().limit(maxVisible).forEach(extension -> addLangInfo(extension, category));
        if (extensions.size() > maxVisible) {
            landscapeReport.startShowMoreBlockDisappear("", "show all...");
            extensions.stream().skip(maxVisible).forEach(extension -> addLangInfo(extension, category));
            landscapeReport.endShowMoreBlockDisappear();
        }
        landscapeReport.endDiv();
    }

    private void addContributorsPerExtension(boolean linkCharts) {
        landscapeReport.startSubSection("Contributors Per File Extension", "past 30 days");
        if (linkCharts) {
            landscapeReport.startDiv("");
            landscapeReport.addNewTabLink("bubble chart", "visuals/bubble_chart_extensions_contributors_30d.html");
            landscapeReport.addHtmlContent(" | ");
            landscapeReport.addNewTabLink("tree map", "visuals/tree_map_extensions_contributors_30d.html");
            landscapeReport.addLineBreak();
            landscapeReport.addLineBreak();
            landscapeReport.endDiv();
        }
        landscapeReport.startDiv("");
        List<String> mainExtensions = getMainExtensions();
        List<CommitsPerExtension> contributorsPerExtension = landscapeAnalysisResults.getContributorsPerExtension()
                .stream().filter(c -> mainExtensions.contains(c.getExtension())).collect(Collectors.toList());
        Collections.sort(contributorsPerExtension, (a, b) -> b.getCommitters30Days().size() - a.getCommitters30Days().size());
        boolean tooLong = contributorsPerExtension.size() > 25;
        List<CommitsPerExtension> contributorsPerExtensionDisplay = tooLong ? contributorsPerExtension.subList(0, 25) : contributorsPerExtension;
        List<CommitsPerExtension> linesOfCodePerExtensionHide = tooLong ? contributorsPerExtension.subList(25, contributorsPerExtension.size()) : new ArrayList<>();
        contributorsPerExtensionDisplay.stream().filter(e -> e.getCommitters30Days().size() > 0).forEach(extension -> {
            addLangInfo(extension, (e) -> e.getCommitters30Days(), extension.getCommitsCount30Days(), DEVELOPER_SVG_ICON);
        });
        if (linesOfCodePerExtensionHide.stream().filter(e -> e.getCommitters30Days().size() > 0).count() > 0) {
            landscapeReport.startShowMoreBlockDisappear("", "show all...");
            linesOfCodePerExtensionHide.stream().filter(e -> e.getCommitters30Days().size() > 0).forEach(extension -> {
                addLangInfo(extension, (e) -> e.getCommitters30Days(), extension.getCommitsCount30Days(), DEVELOPER_SVG_ICON);
            });
            landscapeReport.endShowMoreBlockDisappear();
        }
        landscapeReport.endDiv();
        addContributorDependencies(contributorsPerExtension);
        landscapeReport.endSection();
    }

    private void addContributorDependencies(List<CommitsPerExtension> contributorsPerExtension) {
        Map<String, List<String>> contrExtMap = new HashMap<>();
        Set<String> extensionsNames = new HashSet<>();
        contributorsPerExtension.stream().filter(e -> e.getCommitters30Days().size() > 0).forEach(commitsPerExtension -> {
            String extensionDisplayLabel = commitsPerExtension.getExtension() + " (" + commitsPerExtension.getCommitters30Days().size() + ")";
            extensionsNames.add(extensionDisplayLabel);
            commitsPerExtension.getCommitters30Days().forEach(contributor -> {
                if (contrExtMap.containsKey(contributor)) {
                    contrExtMap.get(contributor).add(extensionDisplayLabel);
                } else {
                    contrExtMap.put(contributor, new ArrayList<>(Arrays.asList(extensionDisplayLabel)));
                }
            });
        });
        List<ComponentDependency> dependencies = new ArrayList<>();
        Map<String, ComponentDependency> dependencyMap = new HashMap<>();

        List<String> mainExtensions = getMainExtensions();
        contrExtMap.values().stream().filter(v -> v.size() > 1).forEach(extensions -> {
            extensions.stream().filter(extension1 -> mainExtensions.contains(extension1.replaceAll("\\(.*\\)", "").trim())).forEach(extension1 -> {
                extensions.stream().filter(extension2 -> mainExtensions.contains(extension2.replaceAll("\\(.*\\)", "").trim())).filter(extension2 -> !extension1.equalsIgnoreCase(extension2)).forEach(extension2 -> {
                    String key1 = extension1 + "::" + extension2;
                    String key2 = extension2 + "::" + extension1;

                    if (dependencyMap.containsKey(key1)) {
                        dependencyMap.get(key1).increment(1);
                    } else if (dependencyMap.containsKey(key2)) {
                        dependencyMap.get(key2).increment(1);
                    } else {
                        ComponentDependency dependency = new ComponentDependency(extension1, extension2);
                        dependencyMap.put(key1, dependency);
                        dependencies.add(dependency);
                    }
                });
            });
        });

        dependencies.forEach(dependency -> dependency.setCount(dependency.getCount() / 2));

        GraphvizDependencyRenderer renderer = new GraphvizDependencyRenderer();
        renderer.setMaxNumberOfDependencies(100);
        renderer.setDefaultNodeFillColor("deepskyblue2");
        renderer.setTypeGraph();
        String graphvizContent = renderer.getMermaidContent(new ArrayList<>(extensionsNames), dependencies);

        landscapeReport.startDetailsBlock("extension dependencies...");
        landscapeReport.addGraphvizFigure("extension_dependencies_30d", "Extension dependencies", graphvizContent);
        addDownloadLinks("extension_dependencies_30d");
        landscapeReport.addLineBreak();
        landscapeReport.addNewTabLink(" - show extension dependencies as 2D force graph&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON, "visuals/extension_dependencies_30d_force_2d.html");
        landscapeReport.addNewTabLink(" - show extension dependencies as 3D force graph&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON, "visuals/extension_dependencies_30d_force_3d.html");
        landscapeReport.endDetailsBlock();
        new Force3DGraphExporter().export2D3DForceGraph(dependencies, reportsFolder, "extension_dependencies_30d");
    }

    private List<String> getMainExtensions() {
        return landscapeAnalysisResults.getMainLinesOfCodePerExtension().stream()
                .map(l -> l.getName().replace("*.", "").trim()).collect(Collectors.toList());
    }

    private void addLangInfo(CommitsPerExtension extension, ExtractStringListValue<CommitsPerExtension> extractor, int commitsCount, String suffix) {
        int size = extractor.getValue(extension).size();
        String smallTextForNumber = FormattingUtils.getSmallTextForNumber(size) + suffix;
        addLangInfoBlockExtra(smallTextForNumber, extension.getExtension().replace("*.", "").trim(),
                size + " " + (size == 1 ? "contributor" : "contributors (" + commitsCount + " commits)") + ":\n" +
                        HtmlEscapeUtils.escape(extractor.getValue(extension).stream().limit(100)
                                .collect(Collectors.joining(", "))), FormattingUtils.getSmallTextForNumber(commitsCount) + " commits");
    }

    private void addLangInfo(NumericMetric extension, LandscapeAnalysisResults.CodeCategory category) {
        boolean unscoped = category == LandscapeAnalysisResults.CodeCategory.UNSCOPED;
        String lang = extension.getName().replace("*.", "").trim();
        int size = extension.getDescription().size();
        Collections.sort(extension.getDescription(), (a, b) -> b.getValue().intValue() - a.getValue().intValue());
        String tooltip = size + " " + (size == 1 ? "repository" : "repositories") + ":\n  " +
                extension.getDescription().stream()
                        .map(a -> HtmlEscapeUtils.escape(a.getName()) + " (" + (unscoped
                                ? FormattingUtils.formatCountPlural(a.getValue().intValue(), "file", "files")
                                : FormattingUtils.formatCount(a.getValue().intValue()) + " LOC") + ")")
                        .collect(Collectors.joining("\n  "));
        // The link is limited to the shown scope, so the opened repositories list matches the badge. The list
        // has no languages of unscoped files, so these badges have no link.
        String link = unscoped ? null
                : repositoriesByLangLink(lang, category == LandscapeAnalysisResults.CodeCategory.ALL ? "" : category.name());
        InfoBlocks.addLangInfoBlock(landscapeReport, FormattingUtils.getSmallTextForNumber(extension.getValue().intValue()), lang, tooltip, link);
    }

    private void addRepositoriesSection(List<RepositoryAnalysisResults> repositoryAnalysisResults) {
        Collections.sort(repositoryAnalysisResults, (a, b) -> b.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode() - a.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode());
        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();

        if (repositoryAnalysisResults.size() > 0) {
            // The repositories list is now a single client-rendered page (repositories.html),
            // generated by LandscapeDataExport with embedded JSON; it provides per-tab search and
            // sorting in the browser instead of a large pre-rendered static HTML. Embedded in a
            // titled section (like the contributors list); the title link opens it in a new window.
            landscapeReport.startSubSectionNoMargins("<a href='repositories.html' target='_blank' style='text-decoration: none'>" +
                            "Repositories (" + repositoryAnalysisResults.size() + ")</a>&nbsp;&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON,
                    "");
            landscapeReport.addHtmlContent("<iframe src='repositories.html' frameborder=0 style='height: 650px; width: 100%; margin-left: 0; margin-bottom: 0px; padding: 0;'></iframe>");
            landscapeReport.endSection();
        }

        List<RepositoryAnalysisResults> ignoredRepositoriess = landscapeAnalysisResults.getIgnoredRepositoryAnalysisResults();
        if (ignoredRepositoriess.size() > 0) {
            String lastUpdatedBefore = configuration.getIgnoreRepositoriesLastUpdatedBefore();
            int thresholdContributors = configuration.getRepositoryThresholdContributors();
            int thresholdLocMain = configuration.getRepositoryThresholdLocMain();
            int ignoredLocMain = ignoredRepositoriess.stream().mapToInt(p -> p.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode()).reduce(0, (a, b) -> a + b);
            landscapeReport.addContentInDiv("<a href='#' onclick=\"return downloadDataFile('ignoredRepositories.txt')\">" + ignoredRepositoriess.size() +
                            " repositories (" + FormattingUtils.getSmallTextForNumber(ignoredLocMain) + " lines of main code) are ignored</a> based on any of the following criteria: " +
                            (StringUtils.isNoneBlank(lastUpdatedBefore) ? "not updated after " + lastUpdatedBefore + "; " : "") +
                            ((thresholdContributors > 0) ? "have < " + FormattingUtils.formatCountPlural(thresholdContributors, "contributor", "contributors") + "; " : "") +
                            (thresholdLocMain > 0 ? "have less than " + thresholdLocMain + " lines of main code" : ""),
                    "color: grey; margin: 10px; font-size: 80%");
        }

    }

    private void addRepositoriesStatisticsSection(List<RepositoryAnalysisResults> repositoryAnalysisResults) {
        ProcessingStopwatch.start("reporting/repositories/preparing");
        Collections.sort(repositoryAnalysisResults, (a, b) -> b.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode() - a.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode());
        ProcessingStopwatch.end("reporting/repositories/preparing");

        ProcessingStopwatch.start("reporting/repositories/export visuals");
        exportZoomableCircles(CONTRIBUTORS_30_D, repositoryAnalysisResults, new ZommableCircleCountExtractors() {
            @Override
            public int getCount(RepositoryAnalysisResults repositoryAnalysisResults) {
                List<ContributionTimeSlot> contributorsPerMonth = repositoryAnalysisResults.getAnalysisResults().getContributorsAnalysisResults().getContributorsPerMonth();
                if (contributorsPerMonth.size() > 0) {
                    return contributorsPerMonth.get(0).getContributorsCount();
                }
                return 0;
            }
        });
        exportZoomableCircles(COMMITS_30_D, repositoryAnalysisResults, new ZommableCircleCountExtractors() {
            @Override
            public int getCount(RepositoryAnalysisResults repositoryAnalysisResults) {
                return repositoryAnalysisResults.getAnalysisResults().getContributorsAnalysisResults().getCommitsCount30Days();
            }
        });
        exportZoomableCircles(MAIN_LOC, repositoryAnalysisResults, new ZommableCircleCountExtractors() {
            @Override
            public int getCount(RepositoryAnalysisResults repositoryAnalysisResults) {
                return repositoryAnalysisResults.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode();
            }
        });
        ProcessingStopwatch.end("reporting/repositories/export visuals");

        landscapeReport.startSubSection("Correlations", "");
        addCorrelations();
        landscapeReport.endSection();

    }

    private void addTagsSection(List<RepositoryAnalysisResults> repositoryAnalysisResults) {
        landscapeReport.startSubSection("<a href='repositories-tags.html' target='_blank' style='text-decoration: none'>" +
                "Custom Tags (" + customTagsMap.tagsCount() + ")</a>&nbsp;&nbsp;" + OPEN_IN_NEW_TAB_SVG_ICON, "As defined in <a href='config-tags.json' target='_blank' style='text-decoration: none'>config-tags.json</a>");

        if (repositoryAnalysisResults.size() > 0) {
            ProcessingStopwatch.start("reporting/repositories/tags");

            ProcessingStopwatch.start("reporting/tags/custom");
            new LandscapeRepositoriesTagsReport(landscapeAnalysisResults, tagGroups, customTagsMap, "custom", "repositories-tags-matrix.html", false)
                    .saveRepositoriesReport(landscapeRepositoriesTags, reportsFolder);
            ProcessingStopwatch.end("reporting/tags/custom");

            ProcessingStopwatch.start("reporting/tags/custom-matrix");
            new LandscapeRepositoriesTagsMatrixReport(landscapeAnalysisResults, tagGroups, customTagsMap, "custom-matrix", false)
                    .saveRepositoriesReport(landscapeRepositoriesTagsMatrix, "Custom Tags / Expanded View");
            ProcessingStopwatch.end("reporting/tags/custom-matrix");

            ProcessingStopwatch.start("reporting/tags/extensions");
            new LandscapeRepositoriesTagsReport(landscapeAnalysisResults, extensionTagGroups, extensionsTagsMap, "extension", "repositories-extensions-matrix.html", true)
                    .saveRepositoriesReport(landscapeRepositoriesExtensionTags, reportsFolder);
            ProcessingStopwatch.end("reporting/tags/extensions");

            ProcessingStopwatch.start("reporting/tags/extensions-matrix");
            new LandscapeRepositoriesTagsMatrixReport(landscapeAnalysisResults, extensionTagGroups, extensionsTagsMap, "extension-matrix", true)
                    .saveRepositoriesReport(landscapeRepositoriesExtensionTagsMatrix, "Extensions Tags / Expanded View");
            ProcessingStopwatch.end("reporting/tags/extensions-matrix");
            ProcessingStopwatch.end("reporting/repositories/tags");
        }

        landscapeReport.addLineBreak();
        landscapeReport.addHtmlContent("<iframe src='repositories-tags.html' frameborder=0 style='height: 600px; width: 100%; margin-bottom: 0px; padding: 0;'></iframe>");

        landscapeReport.endSection();
    }

    private List<TagGroup> getExtensionTagGroups() {
        List<TagGroup> groups = new ArrayList<>();
        TagGroup mainProgrammingLanguages = new TagGroup("main file extensions", "#ffefd5");
        mainProgrammingLanguages.setDescription("file extensions with most lines of code in a repository");
        LandscapeGeneratorUtils.getLinesOfCodePerExtension(this.landscapeAnalysisResults, this.landscapeAnalysisResults.getMainLinesOfCodePerExtension()).forEach(extension -> {
            String lang = extension.getName().replaceAll(".*[.]", "").trim();
            RepositoryTag langTag = new RepositoryTag();
            langTag.setTag(lang);
            langTag.setMainExtensions(Arrays.asList(lang));
            langTag.setGroup(mainProgrammingLanguages);
            mainProgrammingLanguages.getRepositoryTags().add(langTag);
        });
        TagGroup programmingLanguages = new TagGroup("all file extensions", "#f0f0f0");
        programmingLanguages.setDescription("file extensions with at least one file in a repository");
        LandscapeGeneratorUtils.getLinesOfCodePerExtension(this.landscapeAnalysisResults, this.landscapeAnalysisResults.getMainLinesOfCodePerExtension()).forEach(extension -> {
            String lang = extension.getName().replaceAll(".*[.]", "").trim();
            RepositoryTag langTag = new RepositoryTag();
            langTag.setTag(lang);
            langTag.setAnyExtensions(Arrays.asList(lang));
            langTag.setGroup(programmingLanguages);
            programmingLanguages.getRepositoryTags().add(langTag);
        });

        groups.add(mainProgrammingLanguages);
        groups.add(programmingLanguages);

        return groups;
    }

    private void addFileAgeAndFreshnessSection() {
        landscapeReport.startSubSection("File Age and Freshness", "Lines of code in files first/last updated more than a year ago | 6 to 12 months ago | 3 to 6 months ago | 1 to 3 months ago | month or less ago");

        landscapeReport.startTable();
        landscapeReport.startTableRow();
        landscapeReport.addTableCell("old", "border: none");
        landscapeReport.startTableCell("border: none");
        landscapeReport.startDivWithLabel("file age:\n" + overallFileFirstModifiedDistribution.getDescription(), "");
        landscapeReport.addHtmlContent(getRiskProfileVisual(overallFileFirstModifiedDistribution, Palette.getAgePalette()));
        landscapeReport.endDiv();
        landscapeReport.endTableCell();
        landscapeReport.addTableCell("new", "border: none");
        landscapeReport.endTableRow();

        landscapeReport.startTableRow();
        landscapeReport.addTableCell("stale", "border: none");
        landscapeReport.startTableCell("border: none");
        landscapeReport.startDivWithLabel("file freshness:\n" + overallFileLastModifiedDistribution.getDescription(), "");
        landscapeReport.addHtmlContent(getRiskProfileVisual(overallFileLastModifiedDistribution, Palette.getFreshnessPalette()));
        landscapeReport.endDiv();
        landscapeReport.endTableCell();
        landscapeReport.addTableCell("fresh", "border: none");
        landscapeReport.endTableRow();

        addNoHistoryRow();

        landscapeReport.endTable();

        landscapeReport.endSection();
    }

    public void addZooSection() {
        AnimalIcons icons = new AnimalIcons(64);
        List<String> animals = icons.getAnimals();
        List<String> animalsLocInfo = icons.getAnimalsLOCInfo();

        int totalLoc = landscapeAnalysisResults.getMainLoc();

        Map<String, List<RepositoryAnalysisResults>> animalCounts = new HashMap<>();
        List<RepositoryAnalysisResults> repositories = landscapeAnalysisResults.getRepositoryAnalysisResults();
        repositories.forEach(repositoryAnalysis -> {
            String animal = icons.getAnimalForMainLoc(repositoryAnalysis.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode());
            if (!animalCounts.containsKey(animal)) {
                animalCounts.put(animal, new ArrayList<>());
            }
            animalCounts.get(animal).add(repositoryAnalysis);
        });
        int maxCount[] = {0};
        animals.forEach(animal -> {
            int count = animalCounts.containsKey(animal) ? animalCounts.get(animal).size() : 0;
            maxCount[0] = Math.max(count, maxCount[0]);
        });

        landscapeReport.startSubSection("Repositories Size Distribution", "Size of repositories (main lines of code)");

        // A single colour-coded bar where each segment's width is the lines of code in a size
        // category (<1K .. >1M), using the same size palette as the per-category bars below.
        List<Integer> sizeLocValues = animals.stream()
                .map(animal -> animalCounts.containsKey(animal)
                        ? animalCounts.get(animal).stream()
                        .mapToInt(a -> a.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode()).sum()
                        : 0)
                .collect(Collectors.toList());
        SimpleOneBarChart sizeBar = new SimpleOneBarChart();
        sizeBar.setWidth(BAR_WIDTH + 170);
        sizeBar.setBarHeight(BAR_HEIGHT);
        sizeBar.setMaxBarWidth(BAR_WIDTH + 150);
        sizeBar.setBarStartXOffset(0);
        landscapeReport.startDivWithLabel("lines of code per repository size category (" +
                String.join(" | ", animalsLocInfo).replace("&lt;", "<").replace("&gt;", ">") + ")", "margin-bottom: 12px;");
        landscapeReport.addHtmlContent(sizeBar.getStackedBarSvg(sizeLocValues, Palette.getSizePalette(), "", ""));
        landscapeReport.endDiv();

        landscapeReport.startTable("font-size: 100%; margin-bottom: 6px;");

        List<String> sizeColors = Palette.getSizePalette().getColors();
        landscapeReport.startTableRow();
        for (int i = 0; i < animals.size(); i++) {
            String animal = animals.get(i);
            String barColor = sizeColors.get(i % sizeColors.size());
            int count = animalCounts.containsKey(animal) ? animalCounts.get(animal).size() : 0;
            landscapeReport.startTableCell("vertical-align: bottom; text-align: center; border: none;" + (count > 0 ? "" : "color: grey; opacity: 0.4"));
            int loc = 0;
            if (count > 0) {
                loc += animalCounts.get(animal).stream()
                        .mapToInt(a -> a.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode())
                        .sum();
            }
            double percentage = totalLoc > 0 ? 100.0 * loc / totalLoc : 0;
            int height = totalLoc > 0 ? (int) (1 * percentage) : 0;
            if (count > 0 && height == 0) {
                height = 1;
            }
            landscapeReport.addContentInDiv(FormattingUtils.getFormattedPercentage(percentage) + "%", "font-size: 13px; ");
            landscapeReport.addContentInDiv(FormattingUtils.getSmallTextForNumber(loc) + "LOC", "font-size: 11px;");
            landscapeReport.startDiv("border: 1px solid #d0d0d0; width: 64px; margin-bottom: 4px; ");
            landscapeReport.addContentInDiv("", "background-color: " + barColor + "; width: 100%; height: " + height + "px");
            landscapeReport.endDiv();
            landscapeReport.endTableCell();
        }
        landscapeReport.endTableRow();


        landscapeReport.startTableRow();
        animals.forEach(animal -> {
            int count = animalCounts.containsKey(animal) ? animalCounts.get(animal).size() : 0;
            landscapeReport.startTableCell("vertical-align: top; border: none;" + (count > 0 ? "" : "color: grey; opacity: 0.2"));
            int height = maxCount[0] > 0 ? (int) Math.round(64.0 * count / maxCount[0]) + 1 : 1;
            // landscapeReport.addContentInDiv("", "background-color: lightgrey; width: 100%; height: " + height + "px");
            String info = "";
            if (count > 0) {
                info += animalCounts.get(animal).stream()
                        .map(a -> HtmlEscapeUtils.escape(a.getAnalysisResults().getMetadata().getName()) + " " + a.getAnalysisResults().getMainAspectAnalysisResults().getLinesOfCode())
                        .collect(Collectors.joining("\n"));
            }

            String perc = "";

            if (repositories.size() > 0) {
                long percValue = Math.round(100.0 * count / repositories.size());
                if (percValue == 0 && count > 0) {
                    perc = "<1%<br>";
                } else {
                    perc = percValue + "%<br>";
                }
            }

            landscapeReport.addContentInDivWithTooltip(perc + count + (count == 1 ? " repo" : " repos"), info, "font-size: 80%; width: 100%; text-align: center");
            landscapeReport.endTableCell();
        });
        landscapeReport.endTableRow();


        landscapeReport.startTableRow();
        int index[] = {0};
        animalsLocInfo.forEach(animalInfo -> {
            int count = animalCounts.containsKey(animals.get(index[0])) ? animalCounts.get(animals.get(index[0])).size() : 0;
            landscapeReport.startTableCell("text-align: center; border: none; color: var(--sk-text, black);" + ((count > 0 ? "" : "color: grey; opacity: 0.5")));
            landscapeReport.addContentInDiv(animalInfo);
            landscapeReport.endTableCell();
            index[0] += 1;
        });
        landscapeReport.endTableRow();


        landscapeReport.endTable();

        landscapeReport.endSection();
    }

    private void addNoHistoryRow() {
        int mainLoc = landscapeAnalysisResults.getMainLoc();
        int mainFilesCount = landscapeAnalysisResults.getMainFilesCount();
        int values = getSumOfValues(overallFileLastModifiedDistribution);
        int counts = getSumOfCounts(overallFileLastModifiedDistribution);
        int filesWithoutHistoryCount = mainFilesCount - counts;
        int locWithoutHistory = mainLoc - values;
        if (filesWithoutHistoryCount > 0 && locWithoutHistory > 0) {
            landscapeReport.startTableRow();
            landscapeReport.addTableCell("no<br>history", "border: none");
            landscapeReport.startTableCell("border: none; padding-top: 3px;");
            landscapeReport.startDivWithLabel(FormattingUtils.formatCount(filesWithoutHistoryCount) + " files without commit history, " + FormattingUtils.formatCount(locWithoutHistory) + " lines of code (" + FormattingUtils.getFormattedPercentage(100.0 * locWithoutHistory / mainLoc) + "%)", "");
            landscapeReport.addHtmlContent(addFilesWithoutHistoryBar(locWithoutHistory, mainLoc));
            landscapeReport.endDiv();
            landscapeReport.endTableCell();
            landscapeReport.addTableCell("", "border: none");
            landscapeReport.endTableRow();
        }
    }

    private int getSumOfValues(SourceFileAgeDistribution distribution) {
        return distribution.getNegligibleRiskValue() + distribution.getLowRiskValue() + distribution.getMediumRiskValue() + distribution.getHighRiskValue() + distribution.getVeryHighRiskValue();
    }

    private int getSumOfCounts(SourceFileAgeDistribution distribution) {
        return distribution.getNegligibleRiskCount() + distribution.getLowRiskCount() + distribution.getMediumRiskCount() + distribution.getHighRiskCount() + distribution.getVeryHighRiskCount();
    }

    private String addFilesWithoutHistoryBar(int value, int total) {
        int width = (int) (BAR_WIDTH * (double) value / total);
        return "<svg width='" + (width + 2) + "' height='" + (BAR_HEIGHT) + "'>" +
                "<rect width='" + width + "' height='" + (BAR_HEIGHT - 2) + "' style='fill:rgb(200,200,200);stroke-width:1;stroke:rgb(150,150,150)'/>\n" +
                "</svg>";
    }

    private void addInfoBlock(String mainValue, String subtitle, String description, String tooltip, String color, String icon) {
        if (StringUtils.isNotBlank(description)) {
            subtitle += "<br/><span style='color: grey; font-size: 80%'>" + description + "</span>";
        }
        addInfoBlockWithColor(mainValue, subtitle, color + "; opacity: 0.8", tooltip, icon);
    }

    private void addFreshInfoBlock(String mainValue, String subtitle, String description, String tooltip, String color, String icon) {
        if (StringUtils.isNotBlank(description)) {
            subtitle += "<br/><span style='color: grey; font-size: 80%'>" + description + "</span>";
        }
        addInfoBlockWithColor(mainValue, subtitle, color, tooltip, icon);
    }

    private String getExtraPeopleInfo(List<ContributorRepositories> contributors, long contributorsCount) {
        String info = "";

        int recentContributorsCount6Months = landscapeAnalysisResults.getRecentContributorsCount6Months(contributors);
        int recentContributorsCount3Months = landscapeAnalysisResults.getRecentContributorsCount3Months(contributors);
        info += FormattingUtils.getPlainTextForNumber(landscapeAnalysisResults.getRecentContributorsCount(landscapeAnalysisResults.getContributors())) + " contributors (30 days)\n";
        info += FormattingUtils.getPlainTextForNumber(recentContributorsCount3Months) + " contributors (3 months)\n";
        info += FormattingUtils.getPlainTextForNumber(recentContributorsCount6Months) + " contributors (6 months)\n";

        LandscapeConfiguration configuration = landscapeAnalysisResults.getConfiguration();
        int thresholdCommits = configuration.getContributorThresholdCommits();
        info += FormattingUtils.getPlainTextForNumber((int) contributorsCount) + " contributors (all time)\n";
        info += "\nOnly the contributors with " + (thresholdCommits > 1 ? "(" + thresholdCommits + "+&nbsp;commits)" : "") + " included";

        return info;
    }

    private void addPeopleInfoBlock(String mainValue, String subtitle, String description, String tooltip) {
        addPeopleInfoBlockWithColor(mainValue, subtitle, description, tooltip, PEOPLE_COLOR);
    }

    private void addPeopleInfoBlockWithColor(String mainValue, String subtitle, String description, String tooltip, String color) {
        if (StringUtils.isNotBlank(description)) {
            subtitle += "<br/><span style='color: #707070; font-size: 80%'>" + description + "</span>";
        }
        addInfoBlockWithColor(mainValue, subtitle, color, tooltip, "contributors");
    }

    private void addWorkloadInfoBlockWithColor(String mainValue, String subtitle, String description, String tooltip, String color) {
        if (StringUtils.isNotBlank(description)) {
            subtitle += "<br/><span style='color: grey; font-size: 80%'>" + description + "</span>";
        }
        addInfoBlockWithColor(mainValue, subtitle, color, tooltip, "workload");
    }

    private void addRepositoriesInfoBlockWithColor(String mainValue, String subtitle, String description, String tooltip, String color) {
        if (StringUtils.isNotBlank(description)) {
            subtitle += "<br/><span style='color: grey; font-size: 80%'>" + description + "</span>";
        }
        addInfoBlockWithColor(mainValue, subtitle, color, tooltip, "repository");
    }

    private void addInfoBlockWithColor(String mainValue, String subtitle, String color, String tooltip, String icon) {
        InfoBlocks.addInfoBlockWithColor(landscapeReport, mainValue, subtitle, color, tooltip, icon);
    }

    private String getRiskProfileVisual(RiskDistributionStats distributionStats, Palette palette) {
        SimpleOneBarChart chart = new SimpleOneBarChart();
        chart.setWidth(BAR_WIDTH + 20);
        chart.setBarHeight(BAR_HEIGHT);
        chart.setMaxBarWidth(BAR_WIDTH);
        chart.setBarStartXOffset(0);

        List<Integer> values = Arrays.asList(
                distributionStats.getVeryHighRiskValue(),
                distributionStats.getHighRiskValue(),
                distributionStats.getMediumRiskValue(),
                distributionStats.getLowRiskValue(),
                distributionStats.getNegligibleRiskValue());

        return chart.getStackedBarSvg(values, palette, "", "");
    }


    private void addLangInfoBlockExtra(String value, String lang, String description, String extra) {
        InfoBlocks.addLangInfoBlockExtra(landscapeReport, value, lang, description, extra, contributorsByLangLink(lang));
    }

    // Opens the repositories report pre-filtered to repositories that contain code in the given
    // language (includesLang:), carried in the URL fragment so the embedded-data page stays cached.
    // When scope is given (main/test/build/generated/other), the filter only counts that scope, so
    // the opened list matches a section that displays a single scope.
    private static String repositoriesByLangLink(String lang, String scope) {
        if (StringUtils.isBlank(lang)) {
            return null;
        }
        String value = StringUtils.isNotBlank(scope) ? scope.trim().toLowerCase() + ":" + lang.trim().toLowerCase()
                : lang.trim().toLowerCase();
        return "repositories.html#includesLang:" + value;
    }

    // Opens the contributors report (recent tab) pre-filtered to contributors who have committed to
    // the given language (includesLang:), carried in the URL fragment so the page stays cached.
    private static String contributorsByLangLink(String lang) {
        if (StringUtils.isBlank(lang)) {
            return null;
        }
        return "contributors-report.html?tab=recent#includesLang:" + lang.trim().toLowerCase();
    }

    private void addSmallInfoBlock(String value, String subtitle, String color, String link) {
        InfoBlocks.addSmallInfoBlock(landscapeReport, value, subtitle, color, link);
    }

    private void addActivityTrendCard(String value, String subtitle, String icon) {
        InfoBlocks.addActivityTrendCard(landscapeReport, value, subtitle, icon);
    }

    // Per-year line-churn row for the activity chart, drawn as a diverging chart: additions grow UP
    // (green) from a centred zero baseline with the +added count just above the bar, deletions grow
    // DOWN (red) below the baseline with the -deleted count just under it. Additions and deletions
    // share one scale (the largest single-side value) so equal magnitudes draw equal lengths. Mirrors
    // the per-repository churn chart (ContributorsReportUtils.addChurnRow). Only rendered when there is
    // churn data (older analyses have none).
    private static final String CHURN_ADDED_COLOR = "#2e7d32";
    private static final String CHURN_DELETED_COLOR = "#c62828";
    private static final int CHURN_HALF_HEIGHT = 48;
    private static final int CHURN_LABEL_HEIGHT = 14;

    private void addChurnPerYearRow(List<ContributionTimeSlot> contributorsPerYear, String style, int thisYear) {
        int maxChurn = contributorsPerYear.stream()
                .mapToInt(y -> Math.max(y.getLinesAdded(), y.getLinesDeleted())).max().orElse(0);
        if (maxChurn <= 0) {
            return;
        }
        // Diverging layout needs the bars centred on the baseline, so this row is middle-aligned
        // (the commits/contributors rows below stay bottom-aligned via their own style).
        String churnStyle = style.replace("vertical-align: bottom", "vertical-align: middle");
        landscapeReport.startTableRow();
        landscapeReport.startTableCell("border: none; height: 130px; vertical-align: middle;");
        int totalAdded = contributorsPerYear.stream().mapToInt(ContributionTimeSlot::getLinesAdded).sum();
        int totalDeleted = contributorsPerYear.stream().mapToInt(ContributionTimeSlot::getLinesDeleted).sum();
        addActivityTrendCard("<span style='font-size: 22px;'>"
                        + "<div style='margin-top: 5px; color: " + CHURN_ADDED_COLOR + ";'>+" + FormattingUtils.getSmallTextForNumber(totalAdded) + "</div>"
                        + "<div style='margin-bottom: 5px; color: " + CHURN_DELETED_COLOR + ";'>-" + FormattingUtils.getSmallTextForNumber(totalDeleted) + "</div></span>",
                "line churn", "lines_churn");
        landscapeReport.endTableCell();
        contributorsPerYear.forEach(year -> {
            landscapeReport.startTableCell(churnStyle);
            int added = year.getLinesAdded();
            int deleted = year.getLinesDeleted();
            int heightAdded = added > 0 ? 1 + (int) ((CHURN_HALF_HEIGHT - 1) * added / (double) maxChurn) : 0;
            int heightDeleted = deleted > 0 ? 1 + (int) ((CHURN_HALF_HEIGHT - 1) * deleted / (double) maxChurn) : 0;
            String addedLabel = added > 0 ? "+" + FormattingUtils.getSmallTextForNumber(added) : "&nbsp;";
            String deletedLabel = deleted > 0 ? "-" + FormattingUtils.getSmallTextForNumber(deleted) : "&nbsp;";
            String title = year.getTimeSlot() + ": +" + added + " / -" + deleted + " lines";

            // Top half: fixed-height, bottom-anchored [label][bar] so +added sits just above its bar
            // and the bar's foot rests on the baseline.
            landscapeReport.addHtmlContent("<div title='" + title + "' style='height: " + (CHURN_HALF_HEIGHT + CHURN_LABEL_HEIGHT)
                    + "px; display: flex; flex-direction: column; justify-content: flex-end; align-items: center'>");
            landscapeReport.addHtmlContent("<div style='height: " + CHURN_LABEL_HEIGHT + "px; font-size: 70%; line-height: " + CHURN_LABEL_HEIGHT + "px; white-space: nowrap; color: " + CHURN_ADDED_COLOR + "'>" + addedLabel + "</div>");
            landscapeReport.addHtmlContent("<div style='width: 100%; background-color: " + CHURN_ADDED_COLOR + "; opacity: 0.7; height:" + heightAdded + "px'></div>");
            landscapeReport.addHtmlContent("</div>");
            // Zero baseline.
            landscapeReport.addHtmlContent("<div style='width: 100%; height: 1px; background-color: #999999'></div>");
            // Bottom half: fixed-height, top-anchored [bar][label] so the bar's head touches the
            // baseline and -deleted sits just under it.
            landscapeReport.addHtmlContent("<div title='" + title + "' style='height: " + (CHURN_HALF_HEIGHT + CHURN_LABEL_HEIGHT)
                    + "px; display: flex; flex-direction: column; justify-content: flex-start; align-items: center'>");
            landscapeReport.addHtmlContent("<div style='width: 100%; background-color: " + CHURN_DELETED_COLOR + "; opacity: 0.7; height:" + heightDeleted + "px'></div>");
            landscapeReport.addHtmlContent("<div style='height: " + CHURN_LABEL_HEIGHT + "px; font-size: 70%; line-height: " + CHURN_LABEL_HEIGHT + "px; white-space: nowrap; color: " + CHURN_DELETED_COLOR + "'>" + deletedLabel + "</div>");
            landscapeReport.addHtmlContent("</div>");
            landscapeReport.endTableCell();
        });
        landscapeReport.endTableRow();
    }

    public List<RichTextReport> report() {
        List<RichTextReport> reports = new ArrayList<>();

        reports.add(this.landscapeReport);
        reports.add(this.landscapeRepositoriesTags);
        reports.add(this.landscapeRepositoriesExtensionTags);
        reports.add(this.landscapeRepositoriesTagsMatrix);
        reports.add(this.landscapeRepositoriesExtensionTagsMatrix);
        // The old per-tab server-rendered contributor/bot/team HTML tables (contributors.html,
        // contributors-recent.html, bots.html, teams.html, teams-recent.html) are no longer
        // written — the searchable client-rendered contributors-report.html / teams-report.html
        // (produced by LandscapeReportContributorsTab.saveContributorsReportPage) replace them and
        // are what the Overview iframes.

        return reports;
    }

    private void addContributorsPerYear(boolean showContributorsCount) {
        List<ContributionTimeSlot> contributorsPerYear = scopedSummaryYear();
        if (contributorsPerYear.size() > 0) {
            int limit = landscapeAnalysisResults.getConfiguration().getCommitsMaxYears();
            if (contributorsPerYear.size() > limit) {
                contributorsPerYear = contributorsPerYear.subList(0, limit);
            }

            int maxCommits = contributorsPerYear.stream().mapToInt(c -> c.getCommitsCount()).max().orElse(1);

            landscapeReport.startDiv("overflow-y: auto;");
            landscapeReport.startTable();

            String style = "border: none; text-align: center; vertical-align: bottom; font-size: 80%; height: 100px";
            int thisYear = Calendar.getInstance().get(Calendar.YEAR);

            // Churn row first, above commits.
            addChurnPerYearRow(contributorsPerYear, style, thisYear);

            landscapeReport.startTableRow();
            landscapeReport.startTableCell("border: none; height: 100px; vertical-align: bottom;");
            int commitsCount = scopedSummaryTotalCommits();
            if (commitsCount > 0) {
                addActivityTrendCard(FormattingUtils.getSmallTextForNumber(commitsCount), "commits", "commits");
            }
            landscapeReport.endTableCell();
            contributorsPerYear.forEach(year -> {
                landscapeReport.startTableCell(style);
                int count = year.getCommitsCount();
                String color = year.getTimeSlot().equals(thisYear + "") ? "var(--sk-text, #343434)" : "#989898";
                landscapeReport.addParagraph(count + "", "margin: 2px; color: " + color);
                int height = 1 + (int) (64.0 * count / maxCommits);
                String bgColor = year.getTimeSlot().equals(thisYear + "") ? "var(--sk-text, #343434)" : "var(--sk-border-strong, lightgrey)";
                landscapeReport.addHtmlContent("<div style='width: 100%; background-color: " + bgColor + "; height:" + height + "px'></div>");
                landscapeReport.endTableCell();
            });
            landscapeReport.endTableRow();

            if (showContributorsCount) {
                int maxContributors[] = {1};
                contributorsPerYear.forEach(year -> {
                    int count = getContributorsCountPerYear(year.getTimeSlot());
                    maxContributors[0] = Math.max(maxContributors[0], count);
                });
                landscapeReport.startTableRow();
                landscapeReport.startTableCell("border: none; height: 110px; vertical-align: bottom;");
                int contributorsCount = scopedSummaryTotalContributors();
                if (contributorsCount > 0) {
                    addActivityTrendCard(FormattingUtils.getSmallTextForNumber(contributorsCount), "contributors", "contributors");
                }
                landscapeReport.endTableCell();
                contributorsPerYear.forEach(year -> {
                    landscapeReport.startTableCell(style);
                    int count = getContributorsCountPerYear(year.getTimeSlot());
                    String color = year.getTimeSlot().equals(thisYear + "") ? "var(--sk-text, #343434)" : "#989898";
                    landscapeReport.addParagraph(count + "", "margin: 2px; color: " + color + ";");
                    int height = 1 + (int) (64.0 * count / maxContributors[0]);
                    landscapeReport.addHtmlContent("<div style='width: 100%; background-color: skyblue; height:" + height + "px'></div>");
                    landscapeReport.endTableCell();
                });
                landscapeReport.endTableRow();
            }

            landscapeReport.startTableRow();
            landscapeReport.addTableCell("", "border: none; ");
            var ref = new Object() {
                String latestCommitDate = landscapeAnalysisResults.getLatestCommitDate();
            };
            if (ref.latestCommitDate.length() > 5) {
                ref.latestCommitDate = ref.latestCommitDate.substring(5);
            }
            contributorsPerYear.forEach(year -> {
                String color = year.getTimeSlot().equals(thisYear + "") ? "var(--sk-text, #343434)" : "#989898";
                landscapeReport.startTableCell("vertical-align: top; border: none; text-align: center; font-size: 90%; color: " + color);
                landscapeReport.addHtmlContent(year.getTimeSlot());
                if (landscapeAnalysisResults.getLatestCommitDate().startsWith(year.getTimeSlot() + "-")) {
                    landscapeReport.addContentInDiv(ref.latestCommitDate, "text-align: center; color: grey; font-size: 9px");
                }
                landscapeReport.endTableCell();
            });
            landscapeReport.endTableRow();

            landscapeReport.endTable();
            landscapeReport.endDiv();

            landscapeReport.addLineBreak();
        }
    }

    private int getContributorsCountPerYear(String year) {
        Map<String, List<String>> map = ContributorTimeSlots.ALL_SCOPE.equals(currentSummaryScope)
                ? contributorsPerYearMap
                : contributorsPerYearMapByScope.getOrDefault(currentSummaryScope, Collections.emptyMap());
        return map.containsKey(year) ? map.get(year).size() : 0;
    }

    // Total commits/contributors for the current summary scope, driving the per-year chart's trend
    // cards so they track the selected scope (all-scope totals for ALL_SCOPE; otherwise summed from the
    // scope's per-year commit counts / the union of emails in the scope's year map).
    private int scopedSummaryTotalCommits() {
        if (ContributorTimeSlots.ALL_SCOPE.equals(currentSummaryScope)) {
            return landscapeAnalysisResults.getCommitsCount();
        }
        return scopedSummaryYear().stream().mapToInt(ContributionTimeSlot::getCommitsCount).sum();
    }

    private int scopedSummaryTotalContributors() {
        if (ContributorTimeSlots.ALL_SCOPE.equals(currentSummaryScope)) {
            return landscapeAnalysisResults.getContributors().size();
        }
        Set<String> emails = new HashSet<>();
        contributorsPerYearMapByScope.getOrDefault(currentSummaryScope, Collections.emptyMap())
                .values().forEach(emails::addAll);
        return emails.size();
    }

    private void populateTimeSlotMaps() {
        landscapeAnalysisResults.getContributors().forEach(contributorRepositories -> {
            List<String> commitDates = contributorRepositories.getContributor().getCommitDates();
            commitDates.forEach(day -> {
                String week = DateUtils.getWeekMonday(day);
                String month = DateUtils.getMonth(day);
                String year = DateUtils.getYear(day);

                updateTimeSlotMap(contributorRepositories, contributorsPerDayMap, rookiesPerDayMap, day, day);
                updateTimeSlotMap(contributorRepositories, contributorsPerWeekMap, rookiesPerWeekMap, week, week);
                updateTimeSlotMap(contributorRepositories, contributorsPerMonthMap, rookiesPerMonthMap, month, month + "-01");
                updateTimeSlotMap(contributorRepositories, contributorsPerYearMap, rookiesPerYearMap, year, year + "-01-01");
            });

            // Per-scope year map for the Overview summary scope toggle (year only — the summary shows a
            // single per-year chart). Built from each contributor's per-scope commit dates.
            Map<String, List<String>> byScope = contributorRepositories.getContributor().getCommitDatesByScope();
            if (byScope != null) {
                byScope.forEach((scope, dates) -> {
                    Map<String, List<String>> scopeYearMap = contributorsPerYearMapByScope.computeIfAbsent(scope, k -> new HashMap<>());
                    String email = contributorRepositories.getContributor().getEmail();
                    dates.forEach(day -> {
                        String year = DateUtils.getYear(day);
                        List<String> emails = scopeYearMap.computeIfAbsent(year, k -> new ArrayList<>());
                        if (!emails.contains(email)) {
                            emails.add(email);
                        }
                    });
                });
            }
        });

    }

    // Scope keys (besides all-scope) that any contributor carries year data for, in SCOPE_LABELS order.
    private java.util.List<String> getAvailableSummaryScopes() {
        java.util.List<String> ordered = new ArrayList<>();
        nl.obren.sokrates.reports.generators.statichtml.ContributorsReportUtils.SCOPE_LABELS.keySet().forEach(scope -> {
            if (contributorsPerYearMapByScope.containsKey(scope)) {
                ordered.add(scope);
            }
        });
        return ordered;
    }

    // The per-year ContributionTimeSlot list for the current summary scope (all-scope aggregate or the
    // per-scope landscape aggregate).
    private List<ContributionTimeSlot> scopedSummaryYear() {
        if (ContributorTimeSlots.ALL_SCOPE.equals(currentSummaryScope)) {
            return landscapeAnalysisResults.getContributorsPerYear();
        }
        return landscapeAnalysisResults.getContributorsPerYearByScope().getOrDefault(currentSummaryScope, new ArrayList<>());
    }

    private void updateTimeSlotMap(ContributorRepositories contributorRepositories,
                                   Map<String, List<String>> map, Map<String, List<String>> rookiesMap, String key, String rookieDate) {
        boolean rookie = contributorRepositories.getContributor().isRookieAtDate(rookieDate);

        String email = contributorRepositories.getContributor().getEmail();
        if (map.containsKey(key)) {
            if (!map.get(key).contains(email)) {
                map.get(key).add(email);
            }
        } else {
            map.put(key, new ArrayList<>(Arrays.asList(email)));
        }
        if (rookie) {
            if (rookiesMap.containsKey(key)) {
                if (!rookiesMap.get(key).contains(email)) {
                    rookiesMap.get(key).add(email);
                }
            } else {
                rookiesMap.put(key, new ArrayList<>(Arrays.asList(email)));
            }
        }
    }

    private void addDownloadLinks(String graphId) {
        landscapeReport.startDiv("");
        landscapeReport.addHtmlContent("Download: ");
        landscapeReport.addHtmlContent("<a href=\"#\" onclick=\"return downloadMermaid('" + graphId + "');\">Mermaid (.mmd)</a>");
        landscapeReport.addHtmlContent(" ");
        landscapeReport.addNewTabLink("(open online Mermaid editor)", "https://obren.io/tools/mermaid/");
        landscapeReport.endDiv();
    }

    abstract class ZommableCircleCountExtractors {
        public abstract int getCount(RepositoryAnalysisResults repositoryAnalysisResults);
    }

    public List<RichTextReport> getIndividualContributorReports() {
        return landscapeReportContributorsTab.getIndividualReports();
    }

    public List<RichTextReport> getIndividualTeamReports() {
        return landscapeReportTeamsTab.getIndividualReports();
    }

    public List<RichTextReport> getIndividualBotReports() {
        return landscapeReportContributorsTab.getBotReports();
    }
}