package nl.obren.sokrates.reports.core;

import nl.obren.sokrates.reports.utils.DataImageUtils;
import nl.obren.sokrates.reports.utils.HtmlEscapeUtils;
import org.apache.commons.lang3.StringUtils;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.PrintWriter;
import java.util.*;
import java.util.stream.Collectors;
import static nl.obren.sokrates.reports.landscape.statichtml.LandscapeReportGenerator.*;

/** Writes one RichTextReport as an HTML page (header, minimized body, the report's file name). Moved out of {@link ReportFileExporter}, which assembles the index page. */
public class ReportHtmlWriter {
    private ReportHtmlWriter() {
    }

    public static void exportHtml(File folder, String subFolder, RichTextReport report, String customHeaderFragment) {
        ReportFileExporter.htmlReportsSubFolder = subFolder;
        File htmlReportsFolder = ReportFileExporter.getHtmlReportsFolder(folder);
        String reportFileName = getReportFileName(report);
        export(htmlReportsFolder, report, reportFileName, customHeaderFragment);
    }

    static void export(File folder, RichTextReport report, String reportFileName, String customHeaderFragment) {
        File reportFile = new File(folder, reportFileName);
        try {
            PrintWriter out = new PrintWriter(reportFile);
            String pageTitle = ReportNavigation.pageTitle(report);
            String titleText = pageTitle != null
                    ? HtmlEscapeUtils.escape(pageTitle.equals(report.getNavigation().getTitle()) ? pageTitle
                            : pageTitle + " · " + report.getNavigation().getTitle())
                    : extractTitle(report.getDisplayName());
            String reportsHtmlHeader = ReportConstants.REPORTS_HTML_HEADER.replace(
                    "<title></title>",
                    "<title>" + titleText + "</title>"
            );
            reportsHtmlHeader = reportsHtmlHeader.replace("<!-- CUSTOM HEADER FRAGMENT -->", langIconsStyle(report) + customHeaderFragment);
            boolean shell = report.getNavigation() != null && !report.isEmbedded();
            if (report.isEmbedded() || shell) {
                reportsHtmlHeader = reportsHtmlHeader.replace(" ${margin-left}", "0");
                reportsHtmlHeader = reportsHtmlHeader.replace(" ${margin-right}", "0");
            } else {
                reportsHtmlHeader = reportsHtmlHeader.replace(" ${margin-left}", "5%");
                reportsHtmlHeader = reportsHtmlHeader.replace(" ${margin-right}", "5%");
            }
            reportsHtmlHeader = minimize(reportsHtmlHeader);
            if (shell) {
                out.println(reportsHtmlHeader + "\n<body class=\"sk-has-shell\">\n" + report.getNavigation().render(report.getNavigationActiveId()));
                out.println("<main class=\"sk-main\"><div id=\"report\">\n");
            } else {
                out.println(reportsHtmlHeader + "\n<body><div id=\"report\">\n" + "\n");
            }
            new ReportRenderer().render(report, getReportRenderingClient(out, folder));
            out.println(shell ? "</div></main>\n</body>\n</html>" : "</div>\n</body>\n</html>");
            out.flush();
            out.close();
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        }
    }

    private static String langIconsStyle(RichTextReport report) {
        return DataImageUtils.getLangIconsStyle(report.getRichTextFragments().stream().filter(RichTextFragment::isShow)
                .map(RichTextFragment::getFragment).filter(Objects::nonNull).collect(Collectors.toList()));
    }

    static String extractTitle(String displayName) {
        return displayName.replaceAll("<.*?>", " ").replaceAll("  ", " ").trim();
    }

    private static String minimize(String html) {
        html = StringUtils.replace(html, "  ", " ");
        html = StringUtils.replace(html, "\n\n", "\n");
        return html;
    }

    private static ReportRenderingClient getReportRenderingClient(PrintWriter out, File reportsFolder) {
        return new ReportRenderingClient() {
            @Override
            public void append(String text) {
                out.println(text);
            }

            @Override
            public File getVisualsExportFolder() {
                File visualsFolder = new File(reportsFolder, "visuals");
                visualsFolder.mkdirs();
                return visualsFolder;
            }
        };
    }

    private static String getReportFileName(RichTextReport report) {
        return report.getFileName();
    }
}
