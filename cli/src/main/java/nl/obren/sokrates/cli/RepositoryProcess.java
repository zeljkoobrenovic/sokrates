package nl.obren.sokrates.cli;

import nl.obren.sokrates.cli.git.CodeHostRepo;
import nl.obren.sokrates.common.io.JsonGenerator;
import nl.obren.sokrates.common.io.JsonMapper;
import nl.obren.sokrates.common.utils.ProcessingStopwatch;
import nl.obren.sokrates.sourcecode.githistory.GitHistoryUtils;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Option;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;
import org.apache.commons.io.FileUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Runs the clone-and-analyze step of one repository in a JVM of its own, so that it can be stopped when it
 * exceeds its time limit (-repoTimeout). A thread would not do: Java cannot stop one that is busy (a runaway
 * regular expression ignores interrupts), and one left running would share the static per-analysis caches with
 * the next repository.
 * <p>
 * The two processes exchange {@link Request} and {@link Result} as JSON files in a private temporary folder,
 * which is also the child's java.io.tmpdir: the clone lives in it, so deleting the folder cleans up after a
 * killed process too. What one run shares between its repositories (the -aiMaxRepos count and the numbering
 * of anonymized contributors) travels along in both directions.
 */
class RepositoryProcess {
    private static final Log LOG = LogFactory.getLog(RepositoryProcess.class);
    private static final String REQUEST_FILE = "request.json";
    private static final String RESULT_FILE = "result.json";
    private static final int KILL_WAIT_SECONDS = 10;

    /** What the child process needs to run the step exactly as the parent would. */
    public static class Request {
        public String command = "";
        public List<String> args = new ArrayList<>();
        public String url = "";
        public String output = "";
        public int depth = 0;
        public CodeHostRepo listed = null;
        public int postAnalysisRuns = 0;
        public Map<String, String> anonymizedContributors = new HashMap<>();
    }

    /** What the child process reports back. */
    public static class Result {
        public GitRepoCommands.CloneOutcome outcome = GitRepoCommands.CloneOutcome.FAILED;
        public int postAnalysisRuns = 0;
        public Map<String, String> anonymizedContributors = new HashMap<>();
    }

    private final CommandLineInterface cli;

    RepositoryProcess(CommandLineInterface cli) {
        this.cli = cli;
    }

    /** The step for one repository, stopped (with everything it started) after {@code timeoutSeconds}: then TIMED_OUT, and an earlier analysis is kept. */
    GitRepoCommands.CloneOutcome analyze(CommandLine cmd, String command, String url, File output, int depth, CodeHostRepo listed, int timeoutSeconds) throws IOException {
        File folder = Files.createTempDirectory("sokrates-repository-").toFile();
        AtomicReference<Process> running = new AtomicReference<>();
        // Ctrl+C or the overall -timeout ends this JVM; the child must not outlive it.
        Thread shutdownHook = new Thread(() -> {
            kill(running.get());
            FileUtils.deleteQuietly(folder);
        });
        Runtime.getRuntime().addShutdownHook(shutdownHook);
        try {
            Request request = new Request();
            request.command = command;
            request.args = arguments(cmd);
            request.url = url;
            request.output = output.getPath();
            request.depth = depth;
            request.listed = listed;
            request.postAnalysisRuns = cli.getPostAnalysisRuns();
            request.anonymizedContributors = GitHistoryUtils.getAnonymizedEmails();
            new JsonGenerator().generateToFile(request, new File(folder, REQUEST_FILE));

            Process process = new ProcessBuilder(javaCommand(folder)).inheritIO().start();
            running.set(process);
            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                kill(process);
            }

            Result result = readResult(new File(folder, RESULT_FILE));
            if (result != null) {
                cli.setPostAnalysisRuns(result.postAnalysisRuns);
                GitHistoryUtils.addAnonymizedEmails(result.anonymizedContributors);
                return result.outcome;
            }
            if (!finished) {
                if (cli.postAnalysisCommand(cmd) != null) {
                    // It may have been the AI run that took so long: count it, so -aiMaxRepos stays a ceiling.
                    cli.setPostAnalysisRuns(cli.getPostAnalysisRuns() + 1);
                }
                LOG.error("Analysis of " + url + " stopped: it took longer than " + timeoutSeconds + " seconds (-" + Commands.ARG_REPO_TIMEOUT + ").");
                return GitRepoCommands.CloneOutcome.TIMED_OUT;
            }
            LOG.error("Analysis of " + url + " failed: its process ended with exit code " + process.exitValue() + ".");
            return GitRepoCommands.CloneOutcome.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        } finally {
            kill(running.get());
            FileUtils.deleteQuietly(folder);
            try {
                Runtime.getRuntime().removeShutdownHook(shutdownHook);
            } catch (IllegalStateException e) {
                LOG.debug("Already shutting down.");
            }
        }
    }

    /** The child process: the request folder is its only argument. */
    public static void main(String[] args) throws Exception {
        ProcessingStopwatch.startAsReference(ProcessingStopwatch.EVERYTHING);
        File folder = new File(args[0]);
        Request request = (Request) new JsonMapper().getObject(FileUtils.readFileToString(new File(folder, REQUEST_FILE), UTF_8), Request.class);
        new JsonGenerator().generateToFile(run(request, new CommandLineInterface()), new File(folder, RESULT_FILE));
        System.exit(0);
    }

    /** The step itself, in the child process; a repository that fails or is too big for the heap is reported as FAILED. */
    static Result run(Request request, CommandLineInterface cli) throws ParseException {
        Commands commands = new Commands();
        Options options = Commands.ANALYZE_GITLAB_GROUP.equals(request.command) ? commands.getAnalyzeGitLabGroupOptions() : commands.getAnalyzeGitHubOrgOptions();
        CommandLine cmd = new DefaultParser().parse(options, request.args.toArray(new String[0]));

        cli.setPostAnalysisRuns(request.postAnalysisRuns);
        GitHistoryUtils.addAnonymizedEmails(request.anonymizedContributors);

        Result result = new Result();
        try {
            result.outcome = cli.gitRepoCommands.analyzeGitRepoInto(cmd, request.url, new File(request.output), null, request.depth, request.command, request.listed);
        } catch (Exception e) {
            LOG.error("Analysis of " + request.url + " failed: " + e.getMessage());
        } catch (OutOfMemoryError e) {
            LOG.error(LandscapeCommands.outOfMemoryMessage(request.url, e));
        }
        result.postAnalysisRuns = cli.getPostAnalysisRuns();
        result.anonymizedContributors = GitHistoryUtils.getAnonymizedEmails();
        return result;
    }

    /** This JVM's java, options (memory settings, system properties) and class path, with the temporary folder as java.io.tmpdir. */
    private static List<String> javaCommand(File folder) {
        List<String> command = new ArrayList<>();
        command.add(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath());
        ManagementFactory.getRuntimeMXBean().getInputArguments().stream().filter(RepositoryProcess::isInheritable).forEach(command::add);
        command.add("-Djava.io.tmpdir=" + folder.getAbsolutePath());
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(RepositoryProcess.class.getName());
        command.add(folder.getAbsolutePath());
        return command;
    }

    /** Debuggers and agents belong to the parent (a second debugger on the same port would stop the child from starting). */
    private static boolean isInheritable(String jvmArgument) {
        return !jvmArgument.startsWith("-agent") && !jvmArgument.startsWith("-javaagent") && !jvmArgument.startsWith("-Xrunjdwp") && !jvmArgument.equals("-Xdebug");
    }

    /** The parsed options as arguments again. */
    private static List<String> arguments(CommandLine cmd) {
        List<String> arguments = new ArrayList<>();
        for (Option option : cmd.getOptions()) {
            arguments.add("-" + option.getOpt());
            arguments.addAll(option.getValuesList());
        }
        return arguments;
    }

    /** The child's report; null when it did not get to write (all of) it. */
    private static Result readResult(File file) {
        if (!file.exists()) {
            return null;
        }
        try {
            return (Result) new JsonMapper().getObject(FileUtils.readFileToString(file, UTF_8), Result.class);
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    /** Ends the process and everything it started (a post-analysis command), and waits until it is gone so its files can be deleted. */
    private static void kill(Process process) {
        if (process == null || !process.isAlive()) {
            return;
        }
        List<ProcessHandle> descendants = process.descendants().collect(Collectors.toList());
        process.destroyForcibly();
        descendants.forEach(ProcessHandle::destroyForcibly);
        try {
            process.waitFor(KILL_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
