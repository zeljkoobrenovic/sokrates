package nl.obren.sokrates.cli.git;

import nl.obren.sokrates.sourcecode.githistory.CommitTrailer;
import nl.obren.sokrates.sourcecode.githistory.GitHistoryUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.diff.DiffAlgorithm;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.diff.RawTextComparator;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;

import org.eclipse.jgit.util.io.DisabledOutputStream;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStreamWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Writes git-history.txt and its two sidecars. Diffing the files is nearly all of the work, so the commits
 * are diffed in chunks on several threads, while the calling thread walks the log and writes the results
 * in log order: the output does not depend on the number of threads.
 */
public class GitHistoryExtractor {
    private static final Log LOG = LogFactory.getLog(GitHistoryExtractor.class);

    private static final int COMMITS_PER_CHUNK = 32;
    // Bounds the results waiting to be written, and so the memory they take.
    private static final int MAX_PENDING_CHUNKS_PER_THREAD = 8;
    private static final int MAX_THREADS = 8;
    // Every thread holds the two versions of the file it diffs (JGit loads up to 50 MB each).
    private static final long HEAP_PER_THREAD = 256L * 1024 * 1024;

    private final int threads;

    public GitHistoryExtractor() {
        this(defaultThreads(Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory()));
    }

    GitHistoryExtractor(int threads) {
        this.threads = threads;
    }

    static int defaultThreads(int processors, long maxHeap) {
        return (int) Math.max(1, Math.min(Math.min(processors, MAX_THREADS), maxHeap / HEAP_PER_THREAD));
    }

    /**
     * Writes the commit's message trailers (Co-authored-by etc.), any "Message-Signature:" tool
     * signature lines from the body, plus a "Committer:" pseudo-trailer (only when the committer
     * differs from the author) to the trailers sidecar. See
     * GitHistoryUtils.GIT_COMMIT_TRAILERS_FILE_NAME for the format contract.
     */
    private void writeTrailers(Writer trailersWriter, RevCommit rev, String commitId, String authorEmail) throws IOException {
        for (CommitTrailer trailer : GitHistoryUtils.extractTrailers(rev.getFullMessage())) {
            String value = trailer.getValue().replaceAll("[\\r\\n]+", " ").trim();
            trailersWriter.write(commitId + " " + trailer.getKey() + ": " + value + "\n");
        }
        for (String signature : GitHistoryUtils.extractMessageSignatures(rev.getFullMessage())) {
            trailersWriter.write(commitId + " " + GitHistoryUtils.MESSAGE_SIGNATURE_TRAILER_KEY + ": " + signature + "\n");
        }
        PersonIdent committer = rev.getCommitterIdent();
        if (committer != null && !committer.getEmailAddress().equalsIgnoreCase(authorEmail)) {
            trailersWriter.write(commitId + " " + GitHistoryUtils.COMMITTER_TRAILER_KEY + ": "
                    + committer.getName() + " <" + committer.getEmailAddress() + ">\n");
        }
    }

    public void extractGitHistory(File root) {
        FileRepositoryBuilder builder = new FileRepositoryBuilder();
        File gitHistoryFile = new File(root, GitHistoryUtils.GIT_HISTORY_FILE_NAME);
        File gitCommitsFile = new File(root, GitHistoryUtils.GIT_COMMITS_FILE_NAME);
        File gitTrailersFile = new File(root, GitHistoryUtils.GIT_COMMIT_TRAILERS_FILE_NAME);
        long count;
        try {
            LOG.info("Extracting git history (" + threads + (threads == 1 ? " thread" : " threads") + ")...");
            Repository repo = builder.setGitDir(new File(root, ".git")).setMustExist(true).build();
            Git git = new Git(repo);
            Iterable<RevCommit> log = git.log().call();

            // Open the output file once and stream through a buffered writer. The previous code
            // re-opened/closed the file via FileUtils.writeStringToFile(append=true) for every
            // single file-change line, which is O(commits * files) syscalls and dominated runtime.
            try (Writer writer = new BufferedWriter(new OutputStreamWriter(
                    Files.newOutputStream(gitHistoryFile.toPath()), StandardCharsets.UTF_8), 1 << 16);
                 Writer commitsWriter = new BufferedWriter(new OutputStreamWriter(
                         Files.newOutputStream(gitCommitsFile.toPath()), StandardCharsets.UTF_8), 1 << 16);
                 Writer trailersWriter = new BufferedWriter(new OutputStreamWriter(
                         Files.newOutputStream(gitTrailersFile.toPath()), StandardCharsets.UTF_8), 1 << 16)) {
                count = writeCommits(repo, log, writer, commitsWriter, trailersWriter);
            }
            LOG.info("Extracted " + count + " file changes");
        } catch (IOException | GitAPIException e) {
            e.printStackTrace();
        }
    }

    private long writeCommits(Repository repo, Iterable<RevCommit> log, Writer writer, Writer commitsWriter, Writer trailersWriter) throws IOException {
        long count = 0;
        LineChurnCache churnCache = new LineChurnCache();
        // The oldest commits of a shallow clone look parentless too, but their real parents are just not
        // there: diffed against nothing they would claim the whole code base, so they are left out.
        Set<ObjectId> shallowCommits = repo.getObjectDatabase().getShallowCommits();
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            Queue<Future<ChunkResult>> pending = new ArrayDeque<>();
            List<RevCommit> chunk = new ArrayList<>(COMMITS_PER_CHUNK);
            for (RevCommit rev : log) {
                if (rev.getParentCount() == 0 && shallowCommits.contains(rev.getId())) {
                    continue;
                }
                chunk.add(rev);
                if (chunk.size() == COMMITS_PER_CHUNK) {
                    List<RevCommit> commits = chunk;
                    pending.add(executor.submit(() -> diffChunk(repo, commits, churnCache)));
                    chunk = new ArrayList<>(COMMITS_PER_CHUNK);
                    if (pending.size() >= threads * MAX_PENDING_CHUNKS_PER_THREAD) {
                        count += resultOf(pending.remove()).writeTo(writer, commitsWriter, trailersWriter);
                    }
                }
            }
            List<RevCommit> lastCommits = chunk;
            pending.add(executor.submit(() -> diffChunk(repo, lastCommits, churnCache)));
            while (!pending.isEmpty()) {
                count += resultOf(pending.remove()).writeTo(writer, commitsWriter, trailersWriter);
            }
        } finally {
            executor.shutdownNow();
        }
        return count;
    }

    /** The chunk's result; what went wrong in the worker (out of memory included) is thrown as is. */
    private static ChunkResult resultOf(Future<ChunkResult> future) throws IOException {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while extracting the git history");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof IOException) {
                throw (IOException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new IOException(cause);
        }
    }

    /** Runs on a worker thread. DiffFormatter and SimpleDateFormat are not thread-safe, so each chunk has its own. */
    private ChunkResult diffChunk(Repository repo, List<RevCommit> commits, LineChurnCache churnCache) throws IOException {
        ChunkResult result = new ChunkResult();
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
        try (DiffFormatter diffFormatter = new DiffFormatter(DisabledOutputStream.INSTANCE)) {
            // Use the histogram diff with whitespace-insensitive comparison; detecting renames is
            // expensive, so leave it off for speed (renamed files still show up under their new
            // path, just without rename linkage).
            diffFormatter.setRepository(repo);
            diffFormatter.setDiffAlgorithm(DiffAlgorithm.getAlgorithm(
                    DiffAlgorithm.SupportedAlgorithm.HISTOGRAM));
            diffFormatter.setDiffComparator(RawTextComparator.WS_IGNORE_ALL);
            diffFormatter.setDetectRenames(false);
            for (RevCommit rev : commits) {
                writeCommit(rev, diffFormatter, churnCache, format, result);
            }
        }
        return result;
    }

    /** The lines of one chunk of commits for the three files. */
    private static class ChunkResult {
        private final StringWriter history = new StringWriter();
        private final StringWriter commits = new StringWriter();
        private final StringWriter trailers = new StringWriter();
        private long count;

        private long writeTo(Writer writer, Writer commitsWriter, Writer trailersWriter) throws IOException {
            writer.append(history.getBuffer());
            commitsWriter.append(commits.getBuffer());
            trailersWriter.append(trailers.getBuffer());
            return count;
        }
    }

    /**
     * One history line per file the commit changed, plus the commit's message and trailer sidecar lines when
     * it produced at least one such line (the ones consumers can join on).
     */
    private void writeCommit(RevCommit rev, DiffFormatter diffFormatter, LineChurnCache churnCache, SimpleDateFormat format, ChunkResult result) throws IOException {
        // A root commit is diffed against the empty tree: all its files are added.
        RevCommit prev = rev.getParentCount() > 0 ? rev.getParent(0) : null;
        PersonIdent authorIdent = rev.getAuthorIdent();
        String date = format.format(authorIdent.getWhen());
        String email = authorIdent.getEmailAddress();
        String safeName = authorIdent.getName().replace(" ", "&nbsp;");
        String commitId = rev.getId().getName();
        long count = 0;

        for (DiffEntry entry : diffFormatter.scan(prev, rev)) {
            // For a deletion the new path is /dev/null; attribute the removed lines to
            // the old path so deleting a file still counts as churn under that file.
            String path = entry.getNewPath();
            if (path.equals("/dev/null")) {
                path = entry.getOldPath();
            }
            if (path.equals("/dev/null")) {
                continue;
            }
            LineChurnCache.LineChurn churn = churnCache.churnOf(entry, diffFormatter);
            String safePath = path.replace(" ", "&nbsp;");
            result.history.write(date + " " + email + " " + commitId + " "
                    + safePath + " " + safeName + " " + churn.added() + " " + churn.deleted() + "\n");
            count++;
        }
        // Sidecar with the commit message's first line, only for commits that
        // produced at least one file-change line (the ones consumers can join on).
        // See GitHistoryUtils.GIT_COMMITS_FILE_NAME for the format contract.
        if (count > 0) {
            String message = rev.getShortMessage().replaceAll("[\\r\\n]+", " ").trim();
            result.commits.write(commitId + " " + message + "\n");
            writeTrailers(result.trailers, rev, commitId, email);
        }
        result.count += count;
    }
}
