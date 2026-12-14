package nl.obren.sokrates.reports.generators.statichtml;

import nl.obren.sokrates.common.utils.FormattingUtils;
import nl.obren.sokrates.reports.core.RichTextReport;
import nl.obren.sokrates.reports.utils.DataImageUtils;
import nl.obren.sokrates.sourcecode.analysis.results.HistoryPerExtension;
import nl.obren.sokrates.sourcecode.filehistory.DateUtils;
import nl.obren.sokrates.sourcecode.landscape.MergeExtension;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class HistoryPerLanguageGenerator {
    public static final int MAX_HISTORY_WINDOW_SIZE = 20;
    public static final int MAX_NUMBER_OF_EXTENSIONS = 100;
    private Mode mode = Mode.COMMITS;
    private List<String> extensions = null;

    private int currentYear = DateUtils.getAnalysisYear();
    private int max = 1;
    private int firstYear = 0;
    private List<HistoryPerExtension> history = new ArrayList<>();
    private RichTextReport report;

    private List<MergeExtension> mergeExtensions = new ArrayList<>();

    private HistoryPerLanguageGenerator(Mode mode, List<HistoryPerExtension> history) {
        this.mode = mode;
        this.history = history;
    }

    public static HistoryPerLanguageGenerator getInstanceCommits(List<HistoryPerExtension> history) {
        return new HistoryPerLanguageGenerator(Mode.COMMITS, history);
    }

    public static HistoryPerLanguageGenerator getInstanceCommits(List<HistoryPerExtension> history, List<String> extensions) {
        HistoryPerLanguageGenerator historyPerLanguageGenerator = new HistoryPerLanguageGenerator(Mode.COMMITS, history);
        historyPerLanguageGenerator.setExtensions(extensions);
        return historyPerLanguageGenerator;
    }

    public static HistoryPerLanguageGenerator getInstanceContributors(List<HistoryPerExtension> history) {
        return new HistoryPerLanguageGenerator(Mode.CONTRIBUTORS, history);
    }

    public static HistoryPerLanguageGenerator getInstanceContributors(List<HistoryPerExtension> history, List<String> extensions) {
        HistoryPerLanguageGenerator historyPerLanguageGenerator = new HistoryPerLanguageGenerator(Mode.CONTRIBUTORS, history);
        historyPerLanguageGenerator.setExtensions(extensions);
        return historyPerLanguageGenerator;
    }

    public static HistoryPerLanguageGenerator getInstanceChurn(List<HistoryPerExtension> history) {
        return new HistoryPerLanguageGenerator(Mode.CHURN, history);
    }

    public static HistoryPerLanguageGenerator getInstanceChurn(List<HistoryPerExtension> history, List<String> extensions) {
        HistoryPerLanguageGenerator historyPerLanguageGenerator = new HistoryPerLanguageGenerator(Mode.CHURN, history);
        historyPerLanguageGenerator.setExtensions(extensions);
        return historyPerLanguageGenerator;
    }

    public void addHistoryPerLanguage(RichTextReport report) {
        this.report = report;
        computeMaxAndFirstYear();

        report.startTable();
        addHeader();
        getExtensions().stream().limit(MAX_NUMBER_OF_EXTENSIONS).forEach(extension -> {
            addExtensionRow(extension);
        });
        report.endTable();
    }

    public void addHistoryPerComponent(RichTextReport report) {
        this.report = report;
        computeMaxAndFirstYear();

        report.startTable();
        addHeader();
        getExtensions().stream().limit(MAX_NUMBER_OF_EXTENSIONS).forEach(extension -> {
            addComponentRow(extension);
        });
        report.endTable();
    }

    // Merge the per-extension history by (mergedExtension, year) and derive the value scale (max) and
    // earliest year used by the rendering. Cell values are re-derived from the raw history in
    // getCommitsCount, so the merged list is used only for these two aggregate bounds.
    private void computeMaxAndFirstYear() {
        List<HistoryPerExtension> mergedHistory = new ArrayList<>();
        Map<String, HistoryPerExtension> mergedHistoryMap = new HashMap<>();

        this.history.forEach(languageHistory -> {
            String mergedExtension = this.getMergedExtension(languageHistory.getExtension());
            String key = mergedExtension + "::" + languageHistory.getYear();

            if (mergedHistoryMap.containsKey(key)) {
                HistoryPerExtension existing = mergedHistoryMap.get(key);
                existing.setCommitsCount(existing.getCommitsCount() + languageHistory.getCommitsCount());
                existing.getContributors().addAll(languageHistory.getContributors());
                existing.setLinesAdded(existing.getLinesAdded() + languageHistory.getLinesAdded());
                existing.setLinesDeleted(existing.getLinesDeleted() + languageHistory.getLinesDeleted());
            } else {
                HistoryPerExtension newItem = new HistoryPerExtension(languageHistory.getExtension(),
                        languageHistory.getYear(),
                        languageHistory.getCommitsCount());
                newItem.getContributors().addAll(languageHistory.getContributors());
                newItem.setLinesAdded(languageHistory.getLinesAdded());
                newItem.setLinesDeleted(languageHistory.getLinesDeleted());
                mergedHistoryMap.put(key, newItem);
                mergedHistory.add(newItem);
            }
        });

        if (mode == Mode.CHURN) {
            // The diverging churn chart scales both sides against the largest single-side value, so
            // equal additions and deletions draw equal lengths.
            this.max = Math.max(1, mergedHistory.stream()
                    .mapToInt(value -> Math.max(value.getLinesAdded(), value.getLinesDeleted()))
                    .max().orElse(0));
        } else {
            this.max = Math.max(1, mergedHistory.stream().mapToInt(value -> getValue(value)).max().orElse(0));
        }
        this.firstYear = mergedHistory.stream().mapToInt(value -> getYearInteger(value)).min().orElse(0);
    }

    public int getYearInteger(HistoryPerExtension value) {
        try {
            return Integer.parseInt(value.getYear());
        } catch (NumberFormatException e) {
            e.printStackTrace();
        }
        return 0;
    }

    private List<String> getExtensions() {
        List<String> list;

        if (this.extensions != null && this.extensions.size() > 0) {
            list = this.extensions;
        } else {
            Set<String> extensions = new HashSet<>();

            this.history.forEach(h -> extensions.add(h.getExtension()));

            list = new ArrayList(extensions);
        }

        Collections.sort(list, (a, b) -> getSortValue(b) - getSortValue(a));

        return list;
    }

    public void setExtensions(List<String> extensions) {
        this.extensions = extensions;
    }

    private int getSortValue(String extension) {
        int thisYear = getCommitsCount(extension, currentYear) != null ? getCommitsCount(extension, currentYear) : 0;
        int prevYear = getCommitsCount(extension, currentYear - 1) != null ? getCommitsCount(extension, currentYear - 1) : 0;
        return thisYear + prevYear;
    }

    public int getValue(HistoryPerExtension value) {
        switch (mode) {
            case COMMITS:
                return value.getCommitsCount();
            case CONTRIBUTORS:
                return value.getContributors().size();
            case CHURN:
                return value.getChurn();
            default:
                return value.getCommitsCount();
        }
    }

    private void addComponentRow(String extension) {
        report.startTableRow();
        // The row label is an extension or a logical component name (a folder name): repository-controlled.
        report.addTableCellText(extension, "text-align: right; color: grey; font-size: 80%; vertical-align: middle; border: none;");
        for (int year = endYear(); year >= startYear(); year--) {
            addCell(extension, year);
        }
        report.endTableRow();
    }

    private void addExtensionRow(String extension) {
        report.startTableRow();
        // The churn chart's diverging bars are centred on their baseline, so the row is tall and its
        // content sits in the middle: align the icon with the (middle-aligned) extension label on the
        // right, not with the bottom, where it would hang far below the text. The commit/contributor
        // charts grow their bars up from the bottom, so there the icon stays bottom-aligned.
        String iconVAlign = mode == Mode.CHURN ? "middle" : "bottom";
        report.addTableCell(DataImageUtils.getLangDataImageDiv30(extension), "text-align: center; color: grey; font-size: 80%; vertical-align: " + iconVAlign + "; border: none;");
        for (int year = endYear(); year >= startYear(); year--) {
            addCell(extension, year);
        }
        report.addTableCellText(extension, "text-align: left; color: grey; font-size: 80%; vertical-align: middle; border: none;");
        report.endTableRow();
    }

    private void addCell(String name, int year) {
        if (mode == Mode.CHURN) {
            addChurnCell(name, year);
            return;
        }
        Integer value = getCommitsCount(name, year);
        boolean recent = year >= currentYear - 1;
        if (value != null) {
            int height = 1 + (int) (64.0 * value.intValue() / max);
            report.startTableCell("border: none; padding: 1px; text-align: center; vertical-align: bottom");
            report.addContentInDiv("" + value.intValue(),
                    "margin: auto; color: grey; font-size: 60%");
            report.addContentInDivWithTooltip("", name + " " + year + ": " + value.intValue(),
                    "margin: auto; width: 32px; " +
                            "background-color: " + getBackgroundColor() + "; " +
                            "opacity: " + (recent ? "1.0" : "0.5") + "; " +
                            "height:" + height + "px");
            report.endTableCell();
        } else {
            report.startTableCell("border: none; padding: 1px; text-align: center; vertical-align: bottom");
            report.addContentInDivWithTooltip("", "",
                    "margin: auto; width: 32px; background-color: lightgrey; height: 1px");
            report.endTableCell();
        }
    }

    // The churn cell is a diverging bar like the per-year/per-month churn charts: additions grow UP
    // (green) from a centred zero baseline with the +added count above the bar, deletions grow DOWN
    // (red) below it with the -deleted count under. Both sides share one scale (the largest
    // single-side value) so equal magnitudes draw equal lengths.
    private static final String CHURN_ADDED_COLOR = "#2e7d32";
    private static final String CHURN_DELETED_COLOR = "#c62828";
    // Kept small: the per-extension chart has many rows, so a tall fixed cell (a full bar height on
    // each side of the centred baseline) would leave large empty gaps between rows. 20px per side plus
    // a compact label keeps the diverging bars readable without bloating the table.
    private static final int CHURN_HALF_HEIGHT = 20;
    private static final int CHURN_LABEL_HEIGHT = 10;

    private void addChurnCell(String name, int year) {
        if (getCommitsCount(name, year) == null) {
            report.startTableCell("border: none; padding: 1px; text-align: center; vertical-align: middle");
            report.addContentInDivWithTooltip("", "",
                    "margin: auto; width: 32px; background-color: lightgrey; height: 1px");
            report.endTableCell();
            return;
        }
        boolean recent = year >= currentYear - 1;
        int added = sumLines(name, year, true);
        int deleted = sumLines(name, year, false);
        int heightAdded = added > 0 ? 1 + (int) ((CHURN_HALF_HEIGHT - 1) * added / (double) max) : 0;
        int heightDeleted = deleted > 0 ? 1 + (int) ((CHURN_HALF_HEIGHT - 1) * deleted / (double) max) : 0;
        String title = name + " " + year + ": +" + added + " / -" + deleted + " lines";
        String addedLabel = added > 0 ? "+" + FormattingUtils.getSmallTextForNumber(added) : "&nbsp;";
        String deletedLabel = deleted > 0 ? "-" + FormattingUtils.getSmallTextForNumber(deleted) : "&nbsp;";
        String opacity = recent ? "1.0" : "0.5";

        report.startTableCell("border: none; padding: 1px; text-align: center; vertical-align: middle");
        report.addHtmlContent("<div title='" + title + "' style='height: " + (CHURN_HALF_HEIGHT + CHURN_LABEL_HEIGHT)
                + "px; display: flex; flex-direction: column; justify-content: flex-end; align-items: center'>");
        report.addHtmlContent("<div style='height: " + CHURN_LABEL_HEIGHT + "px; font-size: 70%; line-height: " + CHURN_LABEL_HEIGHT
                + "px; white-space: nowrap; color: " + CHURN_ADDED_COLOR + "'>" + addedLabel + "</div>");
        report.addHtmlContent("<div style='width: 100%; background-color: " + CHURN_ADDED_COLOR + "; opacity: " + opacity + "; height: " + heightAdded + "px'></div>");
        report.addHtmlContent("</div>");
        report.addHtmlContent("<div style='width: 100%; height: 1px; background-color: #999999'></div>");
        report.addHtmlContent("<div title='" + title + "' style='height: " + (CHURN_HALF_HEIGHT + CHURN_LABEL_HEIGHT)
                + "px; display: flex; flex-direction: column; justify-content: flex-start; align-items: center'>");
        report.addHtmlContent("<div style='width: 100%; background-color: " + CHURN_DELETED_COLOR + "; opacity: " + opacity + "; height: " + heightDeleted + "px'></div>");
        report.addHtmlContent("<div style='height: " + CHURN_LABEL_HEIGHT + "px; font-size: 70%; line-height: " + CHURN_LABEL_HEIGHT
                + "px; white-space: nowrap; color: " + CHURN_DELETED_COLOR + "'>" + deletedLabel + "</div>");
        report.addHtmlContent("</div>");
        report.endTableCell();
    }

    private int sumLines(String name, int year, boolean added) {
        return this.history.stream()
                .filter(h -> h.getExtension().equalsIgnoreCase(name) && h.getYear().equalsIgnoreCase(year + ""))
                .mapToInt(h -> added ? h.getLinesAdded() : h.getLinesDeleted())
                .sum();
    }

    private String getBackgroundColor() {
        return mode == Mode.COMMITS ? "var(--sk-text, #343434)" : "skyblue";
    }

    private Integer getCommitsCount(String name, int year) {
        Stream<HistoryPerExtension> historyPerExtensionFiltered = this.history.stream().filter(h -> h.getExtension().equalsIgnoreCase(name) && h.getYear().equalsIgnoreCase(year + ""));
        List<HistoryPerExtension> list = historyPerExtensionFiltered.collect(Collectors.toList());
        return list.size() > 0 ? list.stream().mapToInt(item -> getValue(item)).sum() : null;
    }

    private void addHeader() {
        report.startTableRow();
        report.addTableCell("", "border: none; text-align: center");
        for (int year = endYear(); year >= startYear(); year--) {
            report.addTableCell("" + year, "border: none; padding: 0; font-size: 60%; text-align: center");
        }
        report.addTableCell("", "border: none; text-align: center");
        report.endTableRow();
    }

    private int endYear() {
        return this.currentYear;
    }

    private int startYear() {
        return Math.max(firstYear, this.endYear() - MAX_HISTORY_WINDOW_SIZE);
    }

    public List<MergeExtension> getMergeExtensions() {
        return mergeExtensions;
    }

    public void setMergeExtensions(List<MergeExtension> mergeExtensions) {
        this.mergeExtensions = mergeExtensions;
    }

    private String getMergedExtension(String extension) {
        for (MergeExtension mergeExtension : mergeExtensions) {
            if (mergeExtension.getSecondary().equalsIgnoreCase(extension)) {
                return mergeExtension.getPrimary().toLowerCase();
            }
        }
        return extension.toLowerCase();
    }

    public enum Mode {COMMITS, CONTRIBUTORS, CHURN}
}
