package nl.obren.sokrates.reports.generators.statichtml;

import nl.obren.sokrates.common.utils.FormattingUtils;
import nl.obren.sokrates.reports.core.RichTextReport;
import nl.obren.sokrates.reports.utils.DataImageUtils;
import nl.obren.sokrates.reports.utils.HtmlEscapeUtils;
import nl.obren.sokrates.sourcecode.analysis.results.HistoryPerExtension;
import nl.obren.sokrates.sourcecode.filehistory.DateUtils;
import nl.obren.sokrates.sourcecode.landscape.MergeExtension;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;

public class HistoryPerLanguageGenerator {
    public static final int MAX_HISTORY_WINDOW_SIZE = 20;
    public static final int MAX_NUMBER_OF_EXTENSIONS = 100;
    private Mode mode = Mode.COMMITS;
    private Granularity granularity = Granularity.YEAR;
    private List<String> extensions = null;

    private int max = 1;
    private List<String> timeSlots = new ArrayList<>();
    private List<HistoryPerExtension> history = new ArrayList<>();
    // The history by extension and time slot (both ignoring case), so that a cell needs no scan of the history.
    private final Map<String, Map<String, CellValues>> cells = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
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

    /** The time axis of the chart: years by default, or months/weeks when the caller selects them. */
    public void setGranularity(Granularity granularity) {
        this.granularity = granularity;
    }

    public void addHistoryPerLanguage(RichTextReport report) {
        this.report = report;
        computeMaxAndTimeSlots();

        report.startTable();
        addHeader();
        getExtensions().stream().limit(MAX_NUMBER_OF_EXTENSIONS).forEach(extension -> {
            addExtensionRow(extension);
        });
        report.endTable();
    }

    public void addHistoryPerComponent(RichTextReport report) {
        this.report = report;
        computeMaxAndTimeSlots();

        report.startTable();
        addHeader();
        getExtensions().stream().limit(MAX_NUMBER_OF_EXTENSIONS).forEach(extension -> {
            addComponentRow(extension);
        });
        report.endTable();
    }

    // Merge the per-extension history by (mergedExtension, time slot) and derive the value scale (max)
    // and the ordered time slots used by the rendering. Cell values come from the raw history (indexCells),
    // so the merged list is used only for the scale.
    private void computeMaxAndTimeSlots() {
        indexCells();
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
        this.timeSlots = computeTimeSlots();
    }

    private void indexCells() {
        cells.clear();
        this.history.forEach(item -> {
            CellValues cell = cells.computeIfAbsent(item.getExtension(), extension -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER))
                    .computeIfAbsent(item.getYear(), slot -> new CellValues());
            cell.value += getValue(item);
            cell.linesAdded += item.getLinesAdded();
            cell.linesDeleted += item.getLinesDeleted();
        });
    }

    private CellValues getCell(String name, String slot) {
        Map<String, CellValues> slots = cells.get(name);
        return slots != null ? slots.get(slot) : null;
    }

    // The ordered (latest-first) time slots the chart renders: from the current slot (per the analysis
    // date) back to the earliest slot present in the data, capped at MAX_HISTORY_WINDOW_SIZE + 1 slots.
    private List<String> computeTimeSlots() {
        String current = currentSlot();
        String earliest = this.history.stream()
                .map(HistoryPerExtension::getYear)
                .filter(slot -> slot != null && !slot.isEmpty())
                .min(Comparator.naturalOrder())
                .orElse(current);
        List<String> slots = new ArrayList<>();
        String slot = current;
        while (slot != null && !slot.isEmpty() && slots.size() <= MAX_HISTORY_WINDOW_SIZE && slot.compareTo(earliest) >= 0) {
            slots.add(slot);
            slot = previousSlot(slot);
        }
        return slots;
    }

    private String currentSlot() {
        String analysisDate = DateUtils.getAnalysisDate();
        switch (granularity) {
            case MONTH:
                return DateUtils.getMonth(analysisDate);
            case WEEK:
                return DateUtils.getWeekMonday(analysisDate);
            case DAY:
                return analysisDate;
            default:
                return DateUtils.getYear(analysisDate);
        }
    }

    private String previousSlot(String slot) {
        switch (granularity) {
            case MONTH:
                return shiftDate(slot, "yyyy-MM", Calendar.MONTH, -1);
            case WEEK:
                return shiftDate(slot, "yyyy-MM-dd", Calendar.DATE, -7);
            case DAY:
                return shiftDate(slot, "yyyy-MM-dd", Calendar.DATE, -1);
            default:
                try {
                    return String.valueOf(Integer.parseInt(slot) - 1);
                } catch (NumberFormatException e) {
                    return "";
                }
        }
    }

    private String shiftDate(String slot, String format, int field, int amount) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat(format);
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(sdf.parse(slot));
            calendar.add(field, amount);
            return sdf.format(calendar.getTime());
        } catch (ParseException e) {
            return "";
        }
    }

    // The two latest slots are drawn at full opacity; older ones are faded.
    private boolean isRecent(String slot) {
        if (timeSlots.isEmpty()) {
            return false;
        }
        if (slot.equals(timeSlots.get(0))) {
            return true;
        }
        return timeSlots.size() > 1 && slot.equals(timeSlots.get(1));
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
        int sum = 0;
        for (int i = 0; i < Math.min(2, timeSlots.size()); i++) {
            Integer value = getCommitsCount(extension, timeSlots.get(i));
            if (value != null) {
                sum += value;
            }
        }
        return sum;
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
        for (String slot : timeSlots) {
            addCell(extension, slot);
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
        for (String slot : timeSlots) {
            addCell(extension, slot);
        }
        report.addTableCellText(extension, "text-align: left; color: grey; font-size: 80%; vertical-align: middle; border: none;");
        report.endTableRow();
    }

    private void addCell(String name, String slot) {
        if (mode == Mode.CHURN) {
            addChurnCell(name, slot);
            return;
        }
        Integer value = getCommitsCount(name, slot);
        boolean recent = isRecent(slot);
        if (value != null) {
            int height = 1 + (int) (64.0 * value.intValue() / max);
            report.startTableCell("border: none; padding: 1px; text-align: center; vertical-align: bottom");
            report.addContentInDiv("" + value.intValue(),
                    "margin: auto; color: grey; font-size: 60%");
            report.addContentInDivWithTooltip("", HtmlEscapeUtils.escape(name) + " " + slot + ": " + value.intValue(),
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

    private void addChurnCell(String name, String slot) {
        CellValues cell = getCell(name, slot);
        if (cell == null) {
            report.startTableCell("border: none; padding: 1px; text-align: center; vertical-align: middle");
            report.addContentInDivWithTooltip("", "",
                    "margin: auto; width: 32px; background-color: lightgrey; height: 1px");
            report.endTableCell();
            return;
        }
        boolean recent = isRecent(slot);
        int added = cell.linesAdded;
        int deleted = cell.linesDeleted;
        int heightAdded = added > 0 ? 1 + (int) ((CHURN_HALF_HEIGHT - 1) * added / (double) max) : 0;
        int heightDeleted = deleted > 0 ? 1 + (int) ((CHURN_HALF_HEIGHT - 1) * deleted / (double) max) : 0;
        String title = HtmlEscapeUtils.escape(name) + " " + slot + ": +" + added + " / -" + deleted + " lines";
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

    private String getBackgroundColor() {
        return mode == Mode.COMMITS ? "var(--sk-text, #343434)" : "skyblue";
    }

    private Integer getCommitsCount(String name, String slot) {
        CellValues cell = getCell(name, slot);
        return cell != null ? cell.value : null;
    }

    private void addHeader() {
        report.startTableRow();
        report.addTableCell("", "border: none; text-align: center");
        for (String slot : timeSlots) {
            // Stack the date parts vertically (year over month over day) so the narrow column fits
            // the "yyyy-MM-dd" week labels.
            report.addTableCell(slot.replace("-", "<br>"), "border: none; padding: 0; font-size: 60%; text-align: center");
        }
        report.addTableCell("", "border: none; text-align: center");
        report.endTableRow();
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

    private static class CellValues {
        private int value;
        private int linesAdded;
        private int linesDeleted;
    }

    public enum Mode {COMMITS, CONTRIBUTORS, CHURN}

    public enum Granularity {YEAR, MONTH, WEEK, DAY}
}
