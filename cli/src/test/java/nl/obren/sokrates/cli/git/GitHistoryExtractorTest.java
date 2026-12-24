package nl.obren.sokrates.cli.git;

import nl.obren.sokrates.sourcecode.githistory.GitHistoryUtils;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.MergeCommand;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.patch.FileHeader;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.util.io.DisabledOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GitHistoryExtractorTest {
    private static final long GB = 1024L * 1024 * 1024;
    // More than one chunk of commits, and not a multiple of the chunk size.
    private static final int COMMITS = 150;

    @TempDir
    File root;

    @Test
    void writesTheSameFilesInLogOrderForAnyNumberOfThreads() throws Exception {
        List<String> newestFirst = createRepository();

        new GitHistoryExtractor(1).extractGitHistory(root);
        List<String> history = read(GitHistoryUtils.GIT_HISTORY_FILE_NAME);
        List<String> commits = read(GitHistoryUtils.GIT_COMMITS_FILE_NAME);
        List<String> trailers = read(GitHistoryUtils.GIT_COMMIT_TRAILERS_FILE_NAME);

        assertEquals(newestFirst, shas(commits));
        assertEquals(newestFirst, shas(trailers));
        assertEquals(COMMITS + 2, history.size());
        assertTrue(history.get(0).endsWith(" a&nbsp;file.txt Ann&nbsp;Author 0 " + (COMMITS + 1)), history.get(0));
        assertTrue(history.get(1).endsWith(" a&nbsp;file.txt Ann&nbsp;Author 1 0"), history.get(1));
        assertTrue(history.get(COMMITS + 1).endsWith(" a&nbsp;file.txt Ann&nbsp;Author 1 0"), history.get(COMMITS + 1));

        new GitHistoryExtractor(8).extractGitHistory(root);
        assertEquals(history, read(GitHistoryUtils.GIT_HISTORY_FILE_NAME));
        assertEquals(commits, read(GitHistoryUtils.GIT_COMMITS_FILE_NAME));
        assertEquals(trailers, read(GitHistoryUtils.GIT_COMMIT_TRAILERS_FILE_NAME));
    }

    @Test
    void aMergeRepeatsTheChurnOfTheCommitsItMerges() throws Exception {
        try (Git git = Git.init().setDirectory(root).setInitialBranch("main").call()) {
            File file = new File(root, "a file.txt");
            write(file, "one\ntwo\nthree\n");
            commit(git, 0);
            git.checkout().setCreateBranch(true).setName("feature").call();
            write(file, "one\n2\nthree\nfour\n");
            RevCommit change = commit(git, 1);
            git.checkout().setName("main").call();
            git.merge().include(change).setFastForward(MergeCommand.FastForwardMode.NO_FF).setMessage("Merge feature").call();
        }

        new GitHistoryExtractor(2).extractGitHistory(root);

        List<String> history = read(GitHistoryUtils.GIT_HISTORY_FILE_NAME);
        assertEquals(3, history.size());
        assertTrue(history.subList(0, 2).stream().allMatch(line -> line.endsWith(" 2 1")), history.toString());
        assertTrue(history.get(2).endsWith(" 3 0"), history.toString());
    }

    @Test
    void theRootCommitAddsAllItsFiles() throws Exception {
        String sha;
        try (Git git = Git.init().setDirectory(root).call()) {
            write(new File(root, "a file.txt"), "one\ntwo\n");
            write(new File(root, "b.txt"), "one\n");
            git.add().addFilepattern("b.txt").call();
            sha = commit(git, 0).getName();
        }

        new GitHistoryExtractor(1).extractGitHistory(root);

        assertEquals(List.of("2023-11-14 ann@example.com " + sha + " a&nbsp;file.txt Ann&nbsp;Author 2 0",
                "2023-11-14 ann@example.com " + sha + " b.txt Ann&nbsp;Author 1 0"), read(GitHistoryUtils.GIT_HISTORY_FILE_NAME));
        assertEquals(List.of(sha + " Change 0"), read(GitHistoryUtils.GIT_COMMITS_FILE_NAME));
    }

    @Test
    void theOldestCommitOfAShallowCloneIsLeftOut(@TempDir File shallow) throws Exception {
        List<String> newestFirst = createRepository();
        Git.cloneRepository().setURI(root.toURI().toString()).setDirectory(shallow).setDepth(3).call().close();

        new GitHistoryExtractor(1).extractGitHistory(shallow);

        List<String> commits = Files.readAllLines(new File(shallow, GitHistoryUtils.GIT_COMMITS_FILE_NAME).toPath(), StandardCharsets.UTF_8);
        assertEquals(newestFirst.subList(0, 2), shas(commits));
    }

    @Test
    void aPairOfFileVersionsIsDiffedOnceWhileItIsInTheCache() throws Exception {
        createRepository();
        try (Git git = Git.open(root); CountingDiffFormatter formatter = new CountingDiffFormatter()) {
            formatter.setRepository(git.getRepository());
            DiffEntry last = formatter.scan(git.getRepository().resolve("HEAD~1"), git.getRepository().resolve("HEAD")).get(0);
            DiffEntry previous = formatter.scan(git.getRepository().resolve("HEAD~2"), git.getRepository().resolve("HEAD~1")).get(0);
            LineChurnCache cache = new LineChurnCache(1);

            assertEquals(new LineChurnCache.LineChurn(0, COMMITS + 1), cache.churnOf(last, formatter));
            assertEquals(new LineChurnCache.LineChurn(0, COMMITS + 1), cache.churnOf(last, formatter));
            assertEquals(1, formatter.diffs);

            assertEquals(new LineChurnCache.LineChurn(1, 0), cache.churnOf(previous, formatter));
            assertEquals(1, cache.size());
            cache.churnOf(last, formatter);
            assertEquals(3, formatter.diffs);
        }
    }

    private static class CountingDiffFormatter extends DiffFormatter {
        private int diffs;

        CountingDiffFormatter() {
            super(DisabledOutputStream.INSTANCE);
        }

        @Override
        public FileHeader toFileHeader(DiffEntry entry) throws IOException {
            diffs++;
            return super.toFileHeader(entry);
        }
    }

    @Test
    void theNumberOfThreadsFollowsTheProcessorsAndTheHeap() {
        assertEquals(1, GitHistoryExtractor.defaultThreads(1, 8 * GB));
        assertEquals(4, GitHistoryExtractor.defaultThreads(4, 8 * GB));
        assertEquals(8, GitHistoryExtractor.defaultThreads(64, 8 * GB));
        assertEquals(4, GitHistoryExtractor.defaultThreads(8, GB));
        assertEquals(1, GitHistoryExtractor.defaultThreads(8, GB / 8));
    }

    /** A root commit adding the file, COMMITS commits adding one line each and one deleting the file. */
    private List<String> createRepository() throws Exception {
        List<String> newestFirst = new ArrayList<>();
        File file = new File(root, "a file.txt");
        StringBuilder content = new StringBuilder("line 0\n");
        try (Git git = Git.init().setDirectory(root).call()) {
            write(file, content);
            newestFirst.add(commit(git, 0).getName());
            for (int i = 1; i <= COMMITS; i++) {
                content.append("line ").append(i).append("\n");
                write(file, content);
                newestFirst.add(0, commit(git, i).getName());
            }
            git.rm().addFilepattern(file.getName()).call();
            newestFirst.add(0, commit(git, COMMITS + 1).getName());
        }
        return newestFirst;
    }

    private static void write(File file, CharSequence content) throws IOException {
        Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
    }

    private static RevCommit commit(Git git, int index) throws Exception {
        PersonIdent author = new PersonIdent("Ann Author", "ann@example.com", 1700000000000L + index * 60000L, 0);
        git.add().addFilepattern("a file.txt").call();
        return git.commit().setSign(false).setAuthor(author).setCommitter(author)
                .setMessage("Change " + index + "\n\nCo-authored-by: Bob <bob@example.com>").call();
    }

    private static List<String> shas(List<String> lines) {
        List<String> shas = new ArrayList<>();
        lines.forEach(line -> shas.add(line.substring(0, line.indexOf(' '))));
        return shas;
    }

    private List<String> read(String name) throws IOException {
        return Files.readAllLines(new File(root, name).toPath(), StandardCharsets.UTF_8);
    }
}
