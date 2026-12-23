/*
 * Copyright (c) 2021 Željko Obrenović. All rights reserved.
 */

package nl.obren.sokrates.sourcecode.analysis.results;

import com.fasterxml.jackson.annotation.JsonIgnore;
import nl.obren.sokrates.sourcecode.ExtensionGroupExtractor;
import nl.obren.sokrates.sourcecode.SourceFile;
import nl.obren.sokrates.sourcecode.filehistory.DateUtils;
import nl.obren.sokrates.sourcecode.filehistory.FileModificationHistory;
import nl.obren.sokrates.sourcecode.filehistory.FilePairChangedTogether;
import nl.obren.sokrates.sourcecode.stats.RiskDistributionStats;
import nl.obren.sokrates.sourcecode.stats.SourceFileAgeDistribution;
import nl.obren.sokrates.sourcecode.stats.SourceFileChangeDistribution;

import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

public class FilesHistoryAnalysisResults {
    private SourceFileAgeDistribution overallFileLastModifiedDistribution;
    private SourceFileAgeDistribution overallFileFirstModifiedDistribution;
    private SourceFileChangeDistribution overallFileChangeDistribution;
    private SourceFileChangeDistribution overallContributorsCountDistribution;

    private int filesWithoutCommitHistoryCount;
    private int filesWithoutCommitHistoryLinesOfCode;

    private List<RiskDistributionStats> changeDistributionPerExtension = new ArrayList<>();
    private List<RiskDistributionStats> lastModifiedDistributionPerExtension = new ArrayList<>();
    private List<RiskDistributionStats> firstModifiedDistributionPerExtension = new ArrayList<>();

    @JsonIgnore
    private List<FilePairChangedTogether> filePairsChangedTogether = new ArrayList<>();
    @JsonIgnore
    private List<FilePairChangedTogether> filePairsChangedTogether30Days = new ArrayList<>();
    @JsonIgnore
    private List<FilePairChangedTogether> filePairsChangedTogether90Days = new ArrayList<>();
    @JsonIgnore
    private List<FilePairChangedTogether> filePairsChangedTogether180Days = new ArrayList<>();

    private List<FileAgeDistributionPerLogicalDecomposition> changeDistributionPerLogicalDecomposition = new ArrayList<>();
    private List<FileAgeDistributionPerLogicalDecomposition> firstModifiedDistributionPerLogicalDecomposition = new ArrayList<>();
    private List<FileAgeDistributionPerLogicalDecomposition> lastModifiedDistributionPerLogicalDecomposition = new ArrayList<>();

    @JsonIgnore
    private List<SourceFile> allFiles = new ArrayList<>();
    @JsonIgnore
    private List<FileModificationHistory> history = new ArrayList<>();

    private List<SourceFile> oldestFiles = new ArrayList<>();
    private List<SourceFile> youngestFiles = new ArrayList<>();

    private List<SourceFile> mostRecentlyChangedFiles = new ArrayList<>();
    private List<SourceFile> mostPreviouslyChangedFiles = new ArrayList<>();
    private List<SourceFile> mostChangedFiles = new ArrayList<>();
    private List<SourceFile> filesWithMostChurn = new ArrayList<>();
    private List<SourceFile> filesWithMostContributors = new ArrayList<>();
    private List<SourceFile> filesWithLeastContributors = new ArrayList<>();
    private String firstDate = "";
    private String latestDate = "";
    private int daysBetweenFirstAndLastDate;
    private int weeks;
    private int estimatedWorkindDays;
    private int activeDays;
    private int ageInDays;

    private List<HistoryPerExtension> historyPerExtensionPerYear = null;

    @JsonIgnore
    public List<SourceFile> getAllFiles() {
        return allFiles;
    }

    @JsonIgnore
    public void setAllFiles(List<SourceFile> allFiles) {
        this.allFiles = allFiles;
    }

    public List<SourceFile> getOldestFiles() {
        return oldestFiles;
    }

    public void setOldestFiles(List<SourceFile> oldestFiles) {
        this.oldestFiles = oldestFiles;
    }

    public List<SourceFile> getYoungestFiles() {
        return youngestFiles;
    }

    public void setYoungestFiles(List<SourceFile> youngestFiles) {
        this.youngestFiles = youngestFiles;
    }

    public SourceFileAgeDistribution getOverallFileLastModifiedDistribution() {
        return overallFileLastModifiedDistribution;
    }

    public void setOverallFileLastModifiedDistribution(SourceFileAgeDistribution overallFileLastModifiedDistribution) {
        this.overallFileLastModifiedDistribution = overallFileLastModifiedDistribution;
    }

    public SourceFileAgeDistribution getOverallFileFirstModifiedDistribution() {
        return overallFileFirstModifiedDistribution;
    }

    public void setOverallFileFirstModifiedDistribution(SourceFileAgeDistribution overallFileFirstModifiedDistribution) {
        this.overallFileFirstModifiedDistribution = overallFileFirstModifiedDistribution;
    }

    public List<RiskDistributionStats> getLastModifiedDistributionPerExtension() {
        return lastModifiedDistributionPerExtension;
    }

    public void setLastModifiedDistributionPerExtension(List<RiskDistributionStats> lastModifiedDistributionPerExtension) {
        this.lastModifiedDistributionPerExtension = lastModifiedDistributionPerExtension;
    }


    public List<FileAgeDistributionPerLogicalDecomposition> getLastModifiedDistributionPerLogicalDecomposition() {
        return lastModifiedDistributionPerLogicalDecomposition;
    }

    public void setLastModifiedDistributionPerLogicalDecomposition(List<FileAgeDistributionPerLogicalDecomposition> lastModifiedDistributionPerLogicalDecomposition) {
        this.lastModifiedDistributionPerLogicalDecomposition = lastModifiedDistributionPerLogicalDecomposition;
    }

    public List<RiskDistributionStats> getFirstModifiedDistributionPerExtension() {
        return firstModifiedDistributionPerExtension;
    }

    public void setFirstModifiedDistributionPerExtension(List<RiskDistributionStats> firstModifiedDistributionPerExtension) {
        this.firstModifiedDistributionPerExtension = firstModifiedDistributionPerExtension;
    }

    public List<FileAgeDistributionPerLogicalDecomposition> getFirstModifiedDistributionPerLogicalDecomposition() {
        return firstModifiedDistributionPerLogicalDecomposition;
    }

    public void setFirstModifiedDistributionPerLogicalDecomposition(List<FileAgeDistributionPerLogicalDecomposition> firstModifiedDistributionPerLogicalDecomposition) {
        this.firstModifiedDistributionPerLogicalDecomposition = firstModifiedDistributionPerLogicalDecomposition;
    }

    public List<SourceFile> getMostRecentlyChangedFiles() {
        return mostRecentlyChangedFiles;
    }

    public void setMostRecentlyChangedFiles(List<SourceFile> mostRecentlyChangedFiles) {
        this.mostRecentlyChangedFiles = mostRecentlyChangedFiles;
    }

    public List<SourceFile> getMostPreviouslyChangedFiles() {
        return mostPreviouslyChangedFiles;
    }

    public void setMostPreviouslyChangedFiles(List<SourceFile> mostPreviouslyChangedFiles) {
        this.mostPreviouslyChangedFiles = mostPreviouslyChangedFiles;
    }

    public List<SourceFile> getMostChangedFiles() {
        return mostChangedFiles;
    }

    public void setMostChangedFiles(List<SourceFile> mostChangedFiles) {
        this.mostChangedFiles = mostChangedFiles;
    }

    public List<SourceFile> getFilesWithMostChurn() {
        return filesWithMostChurn;
    }

    public void setFilesWithMostChurn(List<SourceFile> filesWithMostChurn) {
        this.filesWithMostChurn = filesWithMostChurn;
    }

    public SourceFileChangeDistribution getOverallFileChangeDistribution() {
        return overallFileChangeDistribution;
    }

    public void setOverallFileChangeDistribution(SourceFileChangeDistribution overallFileChangeDistribution) {
        this.overallFileChangeDistribution = overallFileChangeDistribution;
    }

    public SourceFileChangeDistribution getOverallContributorsCountDistribution() {
        return overallContributorsCountDistribution;
    }

    public void setOverallContributorsCountDistribution(SourceFileChangeDistribution overallContributorsCountDistribution) {
        this.overallContributorsCountDistribution = overallContributorsCountDistribution;
    }


    public List<RiskDistributionStats> getChangeDistributionPerExtension() {
        return changeDistributionPerExtension;
    }

    public void setChangeDistributionPerExtension(List<RiskDistributionStats> changeDistributionPerExtension) {
        this.changeDistributionPerExtension = changeDistributionPerExtension;
    }

    public List<FileAgeDistributionPerLogicalDecomposition> getChangeDistributionPerLogicalDecomposition() {
        return changeDistributionPerLogicalDecomposition;
    }

    public void setChangeDistributionPerLogicalDecomposition(List<FileAgeDistributionPerLogicalDecomposition> changeDistributionPerLogicalDecomposition) {
        this.changeDistributionPerLogicalDecomposition = changeDistributionPerLogicalDecomposition;
    }

    @JsonIgnore
    public List<FilePairChangedTogether> getFilePairsChangedTogether() {
        return filePairsChangedTogether;
    }

    @JsonIgnore
    public void setFilePairsChangedTogether(List<FilePairChangedTogether> filePairsChangedTogether) {
        this.filePairsChangedTogether = filePairsChangedTogether;
    }

    @JsonIgnore
    public List<FilePairChangedTogether> getFilePairsChangedTogether30Days() {
        return filePairsChangedTogether30Days;
    }

    @JsonIgnore
    public void setFilePairsChangedTogether30Days(List<FilePairChangedTogether> filePairsChangedTogether30Days) {
        this.filePairsChangedTogether30Days = filePairsChangedTogether30Days;
    }

    @JsonIgnore
    public List<FilePairChangedTogether> getFilePairsChangedTogether90Days() {
        return filePairsChangedTogether90Days;
    }

    @JsonIgnore
    public void setFilePairsChangedTogether90Days(List<FilePairChangedTogether> filePairsChangedTogether30Days) {
        this.filePairsChangedTogether90Days = filePairsChangedTogether30Days;
    }

    @JsonIgnore
    public List<FilePairChangedTogether> getFilePairsChangedTogether180Days() {
        return filePairsChangedTogether180Days;
    }

    @JsonIgnore
    public void setFilePairsChangedTogether180Days(List<FilePairChangedTogether> filePairsChangedTogether180Days) {
        this.filePairsChangedTogether180Days = filePairsChangedTogether180Days;
    }

    @JsonIgnore
    public List<FilePairChangedTogether> getFilePairsChangedTogetherInDifferentFolders(List<FilePairChangedTogether> pairs) {
        return pairs.stream().filter(p -> {
            File folder1 = new File(p.getSourceFile1().getRelativePath()).getParentFile();
            File folder2 = new File(p.getSourceFile2().getRelativePath()).getParentFile();
            if (folder1 == null || folder2 == null) {
                return false;
            }
            return !folder1.equals(folder2);
        }).collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * True if any commit history was imported. When false, none of the co-change windows were
     * analyzed, so their (empty) results say nothing about the code.
     */
    @JsonIgnore
    public boolean hasHistory() {
        return history.size() > 0;
    }

    @JsonIgnore
    public List<FileModificationHistory> getHistory(int maxHistoryLength) {
        return history.stream().limit(maxHistoryLength).collect(Collectors.toList());
    }

    @JsonIgnore
    public void setHistory(List<FileModificationHistory> history) {
        this.history = history;
    }

    public List<HistoryPerExtension> getHistoryPerExtensionPerYear() {
        if (historyPerExtensionPerYear != null) {
            return historyPerExtensionPerYear;
        }
        return getHistoryPerExtensionPerYear(path -> true);
    }

    /**
     * Commits and contributors per extension and year over the history of the files whose lowercased
     * path passes the filter (e.g. one scope's paths, see ScopePaths). Needs the history of this run.
     */
    public List<HistoryPerExtension> getHistoryPerExtensionPerYear(java.util.function.Predicate<String> lowercasePathFilter) {
        return getHistoryPerExtensionPerTimeSlot(lowercasePathFilter, DateUtils::getYear);
    }

    /** As {@link #getHistoryPerExtensionPerYear}, but per calendar month ("yyyy-MM"). */
    public List<HistoryPerExtension> getHistoryPerExtensionPerMonth(java.util.function.Predicate<String> lowercasePathFilter) {
        return getHistoryPerExtensionPerTimeSlot(lowercasePathFilter, DateUtils::getMonth);
    }

    /** As {@link #getHistoryPerExtensionPerYear}, but per week (keyed by the week's Monday, "yyyy-MM-dd"). */
    public List<HistoryPerExtension> getHistoryPerExtensionPerWeek(java.util.function.Predicate<String> lowercasePathFilter) {
        return getHistoryPerExtensionPerTimeSlot(lowercasePathFilter, DateUtils::getWeekMonday);
    }

    /** As {@link #getHistoryPerExtensionPerYear}, but per day ("yyyy-MM-dd"). */
    public List<HistoryPerExtension> getHistoryPerExtensionPerDay(java.util.function.Predicate<String> lowercasePathFilter) {
        return getHistoryPerExtensionPerTimeSlot(lowercasePathFilter, date -> date.length() >= 10 ? date.substring(0, 10) : "");
    }

    private List<HistoryPerExtension> getHistoryPerExtensionPerTimeSlot(java.util.function.Predicate<String> lowercasePathFilter,
                                                                        java.util.function.Function<String, String> slotOf) {
        // The commit ids per (extension, slot) are kept apart, so that every file change costs one lookup:
        // this runs per scope and time resolution over the whole history.
        Map<String, Map<String, HistoryPerExtension>> slotsPerExtension = new HashMap<>();
        Map<HistoryPerExtension, Set<String>> commitIds = new LinkedHashMap<>();
        this.history.stream()
                .filter(item -> item.getPath() != null && lowercasePathFilter.test(item.getPath().toLowerCase()))
                .forEach(item -> {
            String extension = ExtensionGroupExtractor.getExtension(item.getPath());
            Map<String, HistoryPerExtension> slots = slotsPerExtension.computeIfAbsent(extension, key -> new HashMap<>());
            item.getCommits().forEach(commit -> {
                String slot = slotOf.apply(commit.getDate());
                if (slot.isEmpty()) {
                    return;
                }
                HistoryPerExtension slotHistory = slots.get(slot);
                if (slotHistory == null) {
                    slotHistory = new HistoryPerExtension(extension, slot, 0);
                    slots.put(slot, slotHistory);
                    commitIds.put(slotHistory, new HashSet<>());
                }
                commitIds.get(slotHistory).add(commit.getId());
                slotHistory.getContributors().add(commit.getEmail());
                slotHistory.setLinesAdded(slotHistory.getLinesAdded() + commit.getLinesAdded());
                slotHistory.setLinesDeleted(slotHistory.getLinesDeleted() + commit.getLinesDeleted());
            });
        });

        // The order of this map is the order of the exported data and of equal rows in the charts.
        Map<String, HistoryPerExtension> map = new HashMap<>();
        commitIds.forEach((slotHistory, ids) -> {
            slotHistory.setCommitsCount(ids.size());
            map.put(slotHistory.getExtension() + "::" + slotHistory.getYear(), slotHistory);
        });
        return new ArrayList<>(map.values());
    }

    public void setHistoryPerExtensionPerYear(List<HistoryPerExtension> historyPerExtensionPerYear) {
        this.historyPerExtensionPerYear = historyPerExtensionPerYear;
    }

    public String getFirstDate() {
        return firstDate;
    }

    public void setFirstDate(String firstDate) {
        this.firstDate = firstDate;
    }

    public String getLatestDate() {
        return latestDate;
    }

    public void setLatestDate(String latestDate) {
        this.latestDate = latestDate;
    }

    public int getDaysBetweenFirstAndLastDate() {
        return daysBetweenFirstAndLastDate;
    }

    public void setDaysBetweenFirstAndLastDate(int daysBetweenFirstAndLastDate) {
        this.daysBetweenFirstAndLastDate = daysBetweenFirstAndLastDate;
    }

    public int getWeeks() {
        return weeks;
    }

    public void setWeeks(int weeks) {
        this.weeks = weeks;
    }

    public int getEstimatedWorkindDays() {
        return estimatedWorkindDays;
    }

    public void setEstimatedWorkindDays(int estimatedWorkindDays) {
        this.estimatedWorkindDays = estimatedWorkindDays;
    }

    public int getActiveDays() {
        return activeDays;
    }

    public void setActiveDays(int activeDays) {
        this.activeDays = activeDays;
    }

    public int getAgeInDays() {
        return ageInDays;
    }

    public void setAgeInDays(int ageInDays) {
        this.ageInDays = ageInDays;
    }

    public List<SourceFile> getFilesWithMostContributors() {
        return filesWithMostContributors;
    }

    public void setFilesWithMostContributors(List<SourceFile> filesWithMostContributors) {
        this.filesWithMostContributors = filesWithMostContributors;
    }

    public List<SourceFile> getFilesWithLeastContributors() {
        return filesWithLeastContributors;
    }

    public void setFilesWithLeastContributors(List<SourceFile> filesWithLeastContributors) {
        this.filesWithLeastContributors = filesWithLeastContributors;
    }

    public int getFilesWithoutCommitHistoryCount() {
        return filesWithoutCommitHistoryCount;
    }

    public void setFilesWithoutCommitHistoryCount(int filesWithoutCommitHistoryCount) {
        this.filesWithoutCommitHistoryCount = filesWithoutCommitHistoryCount;
    }

    public int getFilesWithoutCommitHistoryLinesOfCode() {
        return filesWithoutCommitHistoryLinesOfCode;
    }

    public void setFilesWithoutCommitHistoryLinesOfCode(int filesWithoutCommitHistoryLinesOfCode) {
        this.filesWithoutCommitHistoryLinesOfCode = filesWithoutCommitHistoryLinesOfCode;
    }
}
