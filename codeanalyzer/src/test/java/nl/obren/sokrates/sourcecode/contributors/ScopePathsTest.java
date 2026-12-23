package nl.obren.sokrates.sourcecode.contributors;

import nl.obren.sokrates.sourcecode.SourceFile;
import nl.obren.sokrates.sourcecode.analysis.results.FilesHistoryAnalysisResults;
import nl.obren.sokrates.sourcecode.analysis.results.HistoryPerExtension;
import nl.obren.sokrates.sourcecode.core.CodeConfiguration;
import nl.obren.sokrates.sourcecode.filehistory.CommitInfo;
import nl.obren.sokrates.sourcecode.filehistory.FileModificationHistory;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ScopePathsTest {

    private static SourceFile file(String path) {
        SourceFile file = new SourceFile();
        file.setRelativePath(path);
        return file;
    }

    @Test
    void lowercasedPathsPerScopeAlsoWithoutTheFirstFolder() {
        CodeConfiguration configuration = new CodeConfiguration();
        configuration.getMain().getSourceFiles().add(file("src/Main/App.java"));
        configuration.getTest().getSourceFiles().add(file("test/AppTest.java"));

        Map<String, Set<String>> paths = ScopePaths.byScope(configuration);

        assertEquals(Arrays.asList("main", "test"), Arrays.asList(paths.keySet().toArray()));
        assertTrue(paths.get("main").contains("src/main/app.java"));
        assertTrue(paths.get("main").contains("main/app.java"), "also without the first folder");
        assertNull(ScopePaths.byScope(new CodeConfiguration()), "no scope has files");
    }

    private static FileModificationHistory history(String path, String date, String email) {
        FileModificationHistory history = new FileModificationHistory(path);
        CommitInfo commit = new CommitInfo("c-" + path, date);
        commit.setEmail(email);
        history.setCommits(Collections.singletonList(commit));
        return history;
    }

    private static CommitInfo commit(String id, String date, String email, int added, int deleted) {
        CommitInfo commit = new CommitInfo(id, date);
        commit.setEmail(email);
        commit.setLinesAdded(added);
        commit.setLinesDeleted(deleted);
        return commit;
    }

    @Test
    void perExtensionHistoryGroupsPerMonthAndWeek() {
        FilesHistoryAnalysisResults results = new FilesHistoryAnalysisResults();
        FileModificationHistory java = new FileModificationHistory("src/App.java");
        // 2026-01-12 is a Monday: the two January commits share one week, the February one another.
        java.setCommits(Arrays.asList(
                commit("c1", "2026-01-12", "a@x", 5, 1),
                commit("c2", "2026-01-13", "b@x", 7, 2),
                commit("c3", "2026-02-02", "a@x", 3, 0)));
        results.setHistory(Collections.singletonList(java));

        List<HistoryPerExtension> perMonth = results.getHistoryPerExtensionPerMonth(path -> true);
        assertEquals(2, perMonth.size(), "two distinct months");
        HistoryPerExtension january = perMonth.stream().filter(h -> h.getYear().equals("2026-01")).findFirst().get();
        assertEquals(2, january.getCommitsCount());
        assertEquals(12, january.getLinesAdded());
        assertEquals(3, january.getLinesDeleted());

        List<HistoryPerExtension> perWeek = results.getHistoryPerExtensionPerWeek(path -> true);
        assertEquals(2, perWeek.size(), "two distinct weeks");
        assertTrue(perWeek.stream().allMatch(h -> h.getYear().matches("\\d{4}-\\d{2}-\\d{2}")), "week key is a Monday date");
        HistoryPerExtension januaryWeek = perWeek.stream().filter(h -> h.getYear().equals("2026-01-12")).findFirst().get();
        assertEquals(2, januaryWeek.getCommitsCount());
        assertEquals(12, januaryWeek.getLinesAdded());
        assertEquals(3, januaryWeek.getLinesDeleted());
    }

    @Test
    void perExtensionHistoryGroupsPerDay() {
        FilesHistoryAnalysisResults results = new FilesHistoryAnalysisResults();
        FileModificationHistory java = new FileModificationHistory("src/App.java");
        java.setCommits(Arrays.asList(
                commit("c1", "2026-01-12", "a@x", 5, 1),
                commit("c2", "2026-01-12", "b@x", 7, 2),
                commit("c3", "2026-01-13", "a@x", 3, 0)));
        results.setHistory(Collections.singletonList(java));

        List<HistoryPerExtension> perDay = results.getHistoryPerExtensionPerDay(path -> true);

        assertEquals(2, perDay.size(), "two distinct days");
        HistoryPerExtension firstDay = perDay.stream().filter(h -> h.getYear().equals("2026-01-12")).findFirst().get();
        assertEquals(2, firstDay.getCommitsCount());
        assertEquals(12, firstDay.getLinesAdded());
        assertEquals(3, firstDay.getLinesDeleted());
    }

    @Test
    void perExtensionHistoryCountsACommitOverSeveralFilesOnce() {
        FilesHistoryAnalysisResults results = new FilesHistoryAnalysisResults();
        FileModificationHistory first = new FileModificationHistory("src/A.java");
        first.setCommits(Arrays.asList(commit("c1", "2026-01-12", "a@x", 5, 1), commit("c2", "2026-01-13", "b@x", 1, 0)));
        FileModificationHistory second = new FileModificationHistory("src/B.java");
        second.setCommits(Collections.singletonList(commit("c1", "2026-01-12", "a@x", 7, 2)));
        FileModificationHistory other = new FileModificationHistory("README.md");
        other.setCommits(Collections.singletonList(commit("c1", "2026-01-12", "a@x", 3, 0)));
        results.setHistory(Arrays.asList(first, second, other));

        List<HistoryPerExtension> perYear = results.getHistoryPerExtensionPerYear();

        assertEquals(2, perYear.size(), "java and md");
        HistoryPerExtension java = perYear.stream().filter(h -> h.getExtension().equals("java")).findFirst().get();
        assertEquals(2, java.getCommitsCount(), "c1 touches two java files but is one commit");
        assertEquals(new java.util.HashSet<>(Arrays.asList("a@x", "b@x")), java.getContributors());
        assertEquals(13, java.getLinesAdded());
        assertEquals(3, java.getLinesDeleted());
    }

    @Test
    void perExtensionHistoryAccumulatesChurn() {
        FilesHistoryAnalysisResults results = new FilesHistoryAnalysisResults();
        FileModificationHistory java = new FileModificationHistory("src/App.java");
        CommitInfo commit1 = new CommitInfo("c1", "2026-01-10");
        commit1.setEmail("a@x");
        commit1.setLinesAdded(10);
        commit1.setLinesDeleted(2);
        CommitInfo commit2 = new CommitInfo("c2", "2026-02-10");
        commit2.setEmail("b@x");
        commit2.setLinesAdded(30);
        commit2.setLinesDeleted(5);
        java.setCommits(Arrays.asList(commit1, commit2));
        results.setHistory(Collections.singletonList(java));

        List<HistoryPerExtension> history = results.getHistoryPerExtensionPerYear();

        assertEquals(1, history.size());
        HistoryPerExtension javaHistory = history.get(0);
        assertEquals("java", javaHistory.getExtension());
        assertEquals("2026", javaHistory.getYear());
        assertEquals(2, javaHistory.getCommitsCount());
        assertEquals(40, javaHistory.getLinesAdded());
        assertEquals(7, javaHistory.getLinesDeleted());
        assertEquals(47, javaHistory.getChurn());
    }

    @Test
    void perExtensionHistoryCanBeLimitedToTheFilesOfAScope() {
        FilesHistoryAnalysisResults results = new FilesHistoryAnalysisResults();
        results.setHistory(Arrays.asList(
                history("src/App.java", "2026-01-10", "a@x"),
                history("test/AppTest.java", "2026-02-10", "b@x"),
                history("README.md", "2025-03-10", "a@x")));

        List<HistoryPerExtension> all = results.getHistoryPerExtensionPerYear();
        List<HistoryPerExtension> main = results.getHistoryPerExtensionPerYear(path -> path.equals("src/app.java"));

        assertEquals(2, all.size(), "java 2026 (both files) and md 2025");
        assertEquals(2, all.stream().filter(h -> h.getExtension().equals("java")).findFirst().get().getCommitsCount());
        assertEquals(1, main.size());
        assertEquals("java", main.get(0).getExtension());
        assertEquals("2026", main.get(0).getYear());
        assertEquals(1, main.get(0).getCommitsCount());
        assertEquals(Collections.singleton("a@x"), main.get(0).getContributors());
    }
}
