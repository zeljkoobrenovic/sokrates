package nl.obren.sokrates.reports.core;

import nl.obren.sokrates.common.renderingutils.charts.Palette;

/**
 * The CSS classes of the activity charts (ContributorsReportUtils.addContributorsPerTimeSlot, HistoryPerLanguageGenerator),
 * included in {@link ReportConstants#REPORTS_HTML_HEADER}. A report draws tens of thousands of these cells and bars, so
 * their markup has only what differs per cell inline (bar heights): as inline styles they were most of the index page.
 */
public class ReportChartStyles {
    /** The file-updates bar segments, one class per risk band in the order of {@link Palette#getRiskPaletteCss()}. */
    public static final String RISK_BAR_CLASS_PREFIX = "sk-bar-risk";

    public static final String CSS = "" +
            // The cells of a time slot chart; the chart's div sets --sk-chart-padding.
            "td.sk-slot, td.sk-slot-mid, td.sk-slot-top {border: none; padding: var(--sk-chart-padding, 1px); width: 10px; text-align: center; vertical-align: bottom; font-size: 80%;}\n" +
            "td.sk-slot-mid {vertical-align: middle;}\n" +
            "td.sk-slot-top {vertical-align: top;}\n" +
            "td.sk-slot-head {padding-bottom: 0;}\n" +
            "td.sk-slot-off {color: #c0c0c0;}\n" +
            ".sk-slot p {margin: 0; font-size: 90%;}\n" +
            ".sk-slot p.sk-zero {color: #d0d0d0;}\n" +
            // Bars; 1px high unless the bar has an inline height.
            ".sk-bar {width: 100%; height: 1px;}\n" +
            ".sk-bar-base {background-color: #999999;}\n" +
            ".sk-bar-gap {background-color: #d0d0d0;}\n" +
            ".sk-bar-commits {background-color: darkgrey;}\n" +
            ".sk-bar-ai {background-color: #b39ddb;}\n" +
            ".sk-bar-contributors {background-color: skyblue;}\n" +
            ".sk-bar-added {background-color: #2e7d32;}\n" +
            ".sk-bar-deleted {background-color: #c62828;}\n" +
            riskBars() +
            // The halves of a churn cell: bars up from and down to the baseline between them, with their count label.
            ".sk-churn-up, .sk-churn-down {height: 44px; display: flex; flex-direction: column; justify-content: flex-end; align-items: center;}\n" +
            ".sk-churn-down {justify-content: flex-start;}\n" +
            ".sk-churn-up > .sk-added, .sk-churn-down > .sk-deleted {height: 12px; font-size: 70%; line-height: 12px;}\n" +
            // The per-extension (or per-component) chart.
            "td.sk-ext, td.sk-ext-mid {border: none; padding: 1px; text-align: center; vertical-align: bottom;}\n" +
            "td.sk-ext-mid {vertical-align: middle;}\n" +
            ".sk-ext-value {margin: auto; color: grey; font-size: 60%;}\n" +
            ".sk-ext-bar {cursor: help; margin: auto; width: 32px; height: 1px; background-color: lightgrey;}\n" +
            ".sk-ext-commits {background-color: var(--sk-text, #343434);}\n" +
            ".sk-ext-contributors {background-color: skyblue;}\n" +
            ".sk-ext-old {opacity: 0.5;}\n" +
            ".sk-ext-up, .sk-ext-down {height: 30px; display: flex; flex-direction: column; justify-content: flex-end; align-items: center;}\n" +
            ".sk-ext-down {justify-content: flex-start;}\n" +
            ".sk-ext-label {height: 10px; font-size: 70%; line-height: 10px; white-space: nowrap; color: #2e7d32;}\n" +
            ".sk-ext-down > .sk-ext-label {color: #c62828;}\n";

    private ReportChartStyles() {
    }

    private static String riskBars() {
        StringBuilder css = new StringBuilder();
        Palette palette = Palette.getRiskPaletteCss();
        for (int band = 1; band <= 5; band++) {
            css.append(".").append(RISK_BAR_CLASS_PREFIX).append(band).append(" {background-color: ").append(palette.nextColor()).append(";}\n");
        }
        return css.toString();
    }

    /** The inline style of a bar, empty for the height of 1px that the bar classes have. */
    public static String barHeight(int height) {
        return height == 1 ? "" : " style='height:" + height + "px'";
    }
}
