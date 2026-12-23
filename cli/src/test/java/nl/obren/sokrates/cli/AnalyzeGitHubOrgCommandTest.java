package nl.obren.sokrates.cli;

import com.fasterxml.jackson.core.type.TypeReference;
import nl.obren.sokrates.cli.git.CodeHostOrg;
import nl.obren.sokrates.cli.git.GitHubOrgClient;
import nl.obren.sokrates.cli.git.CodeHostRepo;
import nl.obren.sokrates.common.io.JsonMapper;
import nl.obren.sokrates.sourcecode.landscape.LandscapeConfiguration;
import org.apache.commons.io.FileUtils;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.transport.URIish;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

/**
 * analyzeGitHubOrg against a fake GitHub API whose repositories are local bare repositories:
 * selection (forks/archived dropped), the per-organization folder + landscape with metadata from
 * the profile, repos.txt, -listOnly, -prune, user edits surviving re-runs, and the parent landscape
 * once there are two organizations. Offline.
 */
class AnalyzeGitHubOrgCommandTest {

    /** A canned GitHub: login -> profile, login -> repositories. */
    private static class FakeGitHub extends GitHubOrgClient {
        final Map<String, CodeHostOrg> orgs = new LinkedHashMap<>();
        final Map<String, List<CodeHostRepo>> repos = new LinkedHashMap<>();

        @Override
        public CodeHostOrg fetchOrg(String login) throws IOException {
            if (!orgs.containsKey(login)) throw new IOException("GitHub API returned 404 for " + login);
            return orgs.get(login);
        }

        @Override
        public List<CodeHostRepo> listRepos(String login) {
            return new ArrayList<>(repos.getOrDefault(login, List.of()));
        }
    }

    private static CodeHostRepo repo(String org, String name, File bare, int daysAgo, boolean fork, boolean archived) {
        CodeHostRepo repo = new CodeHostRepo(name, bare.toURI().toString());
        repo.setFullName(org + "/" + name);
        repo.setHtmlUrl("https://github.com/" + org + "/" + name);
        repo.setPushedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS).toString());
        repo.setFork(fork);
        repo.setArchived(archived);
        repo.setDescription("The " + name + " service");
        repo.setAvatarUrl("https://avatars.example.com/" + org + ".png");
        return repo;
    }

    private static nl.obren.sokrates.sourcecode.core.CodeConfiguration repoConfig(File folder) throws IOException {
        return new JsonMapper().getObject(FileUtils.readFileToString(new File(folder, "config.json"), UTF_8),
                new TypeReference<nl.obren.sokrates.sourcecode.core.CodeConfiguration>() {
                });
    }

    private static LandscapeConfiguration landscapeConfig(File orgRoot) throws IOException {
        return new JsonMapper().getObject(FileUtils.readFileToString(new File(orgRoot, "_sokrates_landscape/config.json"), UTF_8),
                new TypeReference<LandscapeConfiguration>() {
                });
    }

    @Test
    void oneLandscapePerOrganizationWithMetadataFromGitHub(@TempDir Path tmp) throws Exception {
        File alpha = bareRepoWithHistory(tmp, "alpha", "ada@example.com");
        File beta = bareRepoWithHistory(tmp, "beta", "bob@example.com");
        File gamma = bareRepoWithHistory(tmp, "gamma", "cy@example.com");
        File delta = bareRepoWithHistory(tmp, "delta", "dee@example.com");
        File root = tmp.resolve("landscapes").toFile();

        FakeGitHub gitHub = new FakeGitHub();
        gitHub.orgs.put("acme", new CodeHostOrg("acme", "Acme Corp", "We make things", "https://github.com/acme", "https://avatars.example.com/acme.png"));
        gitHub.repos.put("acme", List.of(
                repo("acme", "alpha", alpha, 1, false, false),
                repo("acme", "beta", beta, 2, true, false),      // fork -> skipped
                repo("acme", "gamma", gamma, 3, false, true)));  // archived -> skipped

        CommandLineInterface cli = new CommandLineInterface();
        cli.setGitHubOrgClient(gitHub);
        cli.run(new String[]{"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath()});

        File acme = new File(root, "acme");
        assertTrue(new File(acme, "alpha/config.json").exists(), "the selected repository is analyzed into <root>/<org>/<repository>");
        assertTrue(new File(acme, "alpha/reports/index.html").exists());
        assertFalse(new File(acme, "beta").exists(), "forks are skipped");
        assertFalse(new File(acme, "gamma").exists(), "archived repositories are skipped");
        assertFalse(new File(acme, "alpha/src").exists(), "no source is kept");
        nl.obren.sokrates.sourcecode.core.CodeConfiguration alphaConfig = repoConfig(new File(acme, "alpha"));
        assertEquals("The alpha service", alphaConfig.getMetadata().getDescription(), "the listing's description, no API call");
        assertEquals("https://avatars.example.com/acme.png", alphaConfig.getMetadata().getLogoLink(), "the listing's avatar as logo");

        List<String> reposTxt = FileUtils.readLines(new File(acme, "repos.txt"), UTF_8);
        assertTrue(reposTxt.get(0).startsWith("# Acme Corp (https://github.com/acme): 1 of 3 repositories selected on "), reposTxt.get(0));
        assertEquals(List.of(alpha.toURI().toString()), reposTxt.stream().filter(l -> !l.startsWith("#")).toList());

        assertTrue(new File(acme, "_sokrates_landscape/index.html").exists(), "a landscape per organization");
        LandscapeConfiguration config = landscapeConfig(acme);
        assertEquals("Acme Corp", config.getMetadata().getName());
        assertEquals("We make things", config.getMetadata().getDescription());
        assertEquals("https://avatars.example.com/acme.png", config.getMetadata().getLogoLink());
        assertEquals(1, config.getMetadata().getLinks().size());
        assertEquals("https://github.com/acme", config.getMetadata().getLinks().get(0).getHref());
        assertFalse(new File(root, "_sokrates_landscape").exists(), "no parent landscape for a single organization");

        // Re-run with a second organization: the user's name edit survives, a repository that is no
        // longer selected is pruned, and a parent landscape appears over the two organizations.
        config.getMetadata().setName("My Acme");
        FileUtils.write(new File(acme, "_sokrates_landscape/config.json"), new nl.obren.sokrates.common.io.JsonGenerator().generate(config), UTF_8);
        gitHub.repos.put("acme", List.of(repo("acme", "delta", delta, 1, false, false)));
        gitHub.orgs.put("globex", new CodeHostOrg("globex", "", "", "https://github.com/globex", ""));
        gitHub.repos.put("globex", List.of(repo("globex", "beta", beta, 1, false, false)));

        cli.run(new String[]{"analyzeGitHubOrg", "-org", "acme", "-org", "globex", "-org", "missing", "-analysisRoot", root.getPath(), "-prune",
                "-setName", "All orgs"});

        assertTrue(new File(acme, "delta/config.json").exists());
        assertFalse(new File(acme, "alpha").exists(), "-prune deletes the analysis of a repository no longer selected");
        assertEquals("My Acme", landscapeConfig(acme).getMetadata().getName(), "a user-set name is kept");
        File globex = new File(root, "globex");
        assertTrue(new File(globex, "beta/config.json").exists());
        assertEquals("globex", landscapeConfig(globex).getMetadata().getName(), "the login names an organization without a display name");
        assertFalse(new File(root, "missing").exists(), "an organization the API does not know is skipped");

        File parentIndex = new File(root, "_sokrates_landscape/index.html");
        assertTrue(parentIndex.exists(), "two organizations -> a parent landscape");
        String parent = FileUtils.readFileToString(parentIndex, UTF_8);
        // Folder sub-landscapes are labelled by their folder (the login), as everywhere else.
        assertTrue(parent.contains("acme/_sokrates_landscape/index.html") && parent.contains("globex/_sokrates_landscape/index.html"),
                "the parent links both organization landscapes");
        assertEquals("All orgs", landscapeConfig(root).getMetadata().getName(), "-setName names the parent");
    }

    @Test
    void listOnlyWritesTheSelectionWithoutAnalyzing(@TempDir Path tmp) throws Exception {
        File root = tmp.resolve("landscapes").toFile();
        FakeGitHub gitHub = new FakeGitHub();
        gitHub.orgs.put("acme", new CodeHostOrg("acme", "Acme", "", "https://github.com/acme", ""));
        gitHub.repos.put("acme", List.of(
                repo("acme", "fresh", new File(tmp.toFile(), "fresh.git"), 2, false, false),
                repo("acme", "fresher", new File(tmp.toFile(), "fresher.git"), 1, false, false),
                repo("acme", "stale", new File(tmp.toFile(), "stale.git"), 400, false, false)));

        CommandLineInterface cli = new CommandLineInterface();
        cli.setGitHubOrgClient(gitHub);
        cli.run(new String[]{"analyzeGitHubOrg", "-org", "https://github.com/acme/", "-analysisRoot", root.getPath(), "-listOnly",
                "-pushedWithinDays", "30", "-maxRepos", "1"});

        File acme = new File(root, "acme");
        String[] names = acme.list() == null ? new String[0] : acme.list();
        java.util.Arrays.sort(names);
        assertEquals("[repos.txt]", java.util.Arrays.toString(names), "nothing but the list is written");
        List<String> lines = FileUtils.readLines(new File(acme, "repos.txt"), UTF_8);
        assertTrue(lines.get(1).contains("pushed within 30 days") && lines.get(1).contains("at most 1 repositories"), lines.get(1));
        assertEquals(List.of(new File(tmp.toFile(), "fresher.git").toURI().toString()), lines.stream().filter(l -> !l.startsWith("#")).toList(),
                "the most recently pushed repository within the window");
    }

    @Test
    void relativeAnalysisRootFindsTheRepositories(@TempDir Path tmp) throws Exception {
        // The default -analysisRoot is "." so the organization root is a relative "./<org>"; the
        // landscape must still find its repositories (its stored analysisRoot is normalized to ".").
        File alpha = bareRepoWithHistory(tmp, "alpha", "ada@example.com");
        File root = new File("target/analyze-github-org-relative-" + System.nanoTime());
        try {
            FakeGitHub gitHub = new FakeGitHub();
            gitHub.orgs.put("acme", new CodeHostOrg("acme", "Acme", "", "https://github.com/acme", ""));
            gitHub.repos.put("acme", List.of(repo("acme", "alpha", alpha, 1, false, false)));
            CommandLineInterface cli = new CommandLineInterface();
            cli.setGitHubOrgClient(gitHub);

            cli.run(new String[]{"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath(), "-dataOnly"});
            cli.run(new String[]{"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath(), "-dataOnly"}); // re-run: the landscape's own data.zip exists now

            File acme = new File(root, "acme");
            assertEquals(".", landscapeConfig(acme).getAnalysisRoot());
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(new File(acme, "_sokrates_landscape/data/data.zip"))) {
                String repositories = new String(zip.getInputStream(zip.getEntry("repositories.json")).readAllBytes(), UTF_8);
                assertTrue(repositories.contains("\"name\" : \"alpha\""), "the landscape lists the repository (local origin -> plain name): " + repositories);
            }
            String info = FileUtils.readFileToString(new File(acme, "_sokrates_landscape/info.json"), UTF_8);
            assertFalse(info.contains("_sokrates_landscape/data"), "the landscape's own data.zip is not registered as a repository");
        } finally {
            FileUtils.deleteDirectory(root);
        }
    }

    @Test
    void aRepositoryOverTheTimeLimitIsStoppedAndListed(@TempDir Path tmp) throws Exception {
        File alpha = bareRepoWithHistory(tmp, "alpha", "ada@example.com");
        File beta = bareRepoWithHistory(tmp, "beta", "bob@example.com");
        File root = tmp.resolve("landscapes").toFile();
        File pid = tmp.resolve("pid").toFile();
        File clone = tmp.resolve("clone").toFile();
        FakeGitHub gitHub = new FakeGitHub();
        gitHub.orgs.put("acme", new CodeHostOrg("acme", "Acme", "", "https://github.com/acme", ""));
        // beta is the most recently pushed one, so it runs first: the batch has to go on after its timeout.
        gitHub.repos.put("acme", List.of(repo("acme", "beta", beta, 1, false, false), repo("acme", "alpha", alpha, 2, false, false)));
        CommandLineInterface cli = new CommandLineInterface();
        cli.setGitHubOrgClient(gitHub);
        File acme = new File(root, "acme");
        File errors = new File(acme, "errors.txt");

        String hang = "case \"$SOKRATES_REPO_URL\" in *beta*) echo $$ > '" + pid + "'; echo \"$SOKRATES_SRC_ROOT\" > '" + clone + "'; sleep 300; true;; esac";
        cli.run(new String[]{"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath(), "-dataOnly", "-repoTimeout", "25", "-postAnalysis", hang});

        List<String> lines = FileUtils.readLines(errors, UTF_8);
        assertTrue(lines.get(0).startsWith("# 1 repositories timed out (-repoTimeout 25 seconds) on "), lines.get(0));
        assertEquals(List.of(beta.toURI().toString()), lines.subList(1, lines.size()));
        assertFalse(new File(acme, "beta/config.json").exists(), "the stopped analysis is not kept");
        assertTrue(new File(acme, "alpha/reports/data/data.zip").exists(), "the next repository is analyzed");
        assertTrue(new File(acme, "_sokrates_landscape/data/data.zip").exists(), "the landscape is built from the others");
        long hookPid = Long.parseLong(FileUtils.readFileToString(pid, UTF_8).trim());
        assertFalse(ProcessHandle.of(hookPid).map(ProcessHandle::isAlive).orElse(false), "what the analysis started is stopped too");
        assertFalse(new File(FileUtils.readFileToString(clone, UTF_8).trim()).exists(), "the clone is deleted");

        // The next run, without a limit, analyzes it and clears the list.
        cli.run(new String[]{"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath(), "-dataOnly", "-repoTimeout", "0"});
        assertTrue(new File(acme, "beta/reports/data/data.zip").exists());
        assertFalse(errors.exists(), "errors.txt tells about the last run only");
    }

    @Test
    void aRepositoryProcessThatRunsOutOfMemoryReportsAFailure(@TempDir Path tmp) throws Exception {
        String alpha = bareRepoWithHistory(tmp, "alpha", "ada@example.com").toURI().toString();
        CommandLineInterface outOfMemory = new CommandLineInterface() {
            @Override
            File analyze(org.apache.commons.cli.CommandLine cmd, File folder, boolean skipGitHistory, String repoUrl, File keptFolder, CodeHostRepo listed) {
                throw new OutOfMemoryError("Java heap space");
            }
        };
        RepositoryProcess.Request request = new RepositoryProcess.Request();
        request.command = "analyzeGitHubOrg";
        request.args = List.of("-org", "acme", "-dataOnly");
        request.url = alpha;
        request.output = tmp.resolve("acme/alpha").toString();
        request.postAnalysisRuns = 2;

        RepositoryProcess.Result result = RepositoryProcess.run(request, outOfMemory);

        assertEquals(GitRepoCommands.CloneOutcome.FAILED, result.outcome);
        assertEquals(2, result.postAnalysisRuns, "the state shared between the repositories still travels back");
        String message = LandscapeCommands.outOfMemoryMessage(alpha, new OutOfMemoryError("Java heap space"));
        assertTrue(message.contains(alpha) && message.contains("-Xmx"), message);
    }

    @Test
    void skipExistingAnalyzesOnlyRepositoriesWithoutResults(@TempDir Path tmp) throws Exception {
        File alpha = bareRepoWithHistory(tmp, "alpha", "ada@example.com");
        File beta = bareRepoWithHistory(tmp, "beta", "bob@example.com");
        File root = tmp.resolve("landscapes").toFile();
        FakeGitHub gitHub = new FakeGitHub();
        gitHub.orgs.put("acme", new CodeHostOrg("acme", "Acme", "", "https://github.com/acme", ""));
        gitHub.repos.put("acme", List.of(repo("acme", "alpha", alpha, 1, false, false)));
        CommandLineInterface cli = new CommandLineInterface();
        cli.setGitHubOrgClient(gitHub);
        cli.run(new String[]{"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath(), "-dataOnly", "-repoTimeout", "0"});
        File alphaData = new File(root, "acme/alpha/reports/data/data.zip");
        File betaData = new File(root, "acme/beta/reports/data/data.zip");
        File landscapeData = new File(root, "acme/_sokrates_landscape/data/data.zip");
        assertTrue(alphaData.setLastModified(1_000_000_000_000L));

        // beta has only a (kept) configuration, no results: it is analyzed.
        gitHub.repos.put("acme", List.of(repo("acme", "alpha", alpha, 1, false, false), repo("acme", "beta", beta, 2, false, false)));
        FileUtils.copyFile(new File(root, "acme/alpha/config.json"), new File(root, "acme/beta/config.json"));
        String[] skipping = {"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath(), "-dataOnly", "-repoTimeout", "0", "-skipExisting"};
        cli.run(skipping);
        assertEquals(1_000_000_000_000L, alphaData.lastModified(), "alpha is left as it is");
        assertTrue(betaData.exists(), "a folder without results is analyzed");

        // With everything skipped the landscape is still updated, over the existing analyses.
        FileUtils.delete(landscapeData);
        cli.run(skipping);
        assertTrue(landscapeData.exists());

        cli.run(new String[]{"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath(), "-dataOnly", "-repoTimeout", "0"});
        assertNotEquals(1_000_000_000_000L, alphaData.lastModified(), "by default it is analyzed again");
    }

    @Test
    void anonymizedContributorsKeepDistinctNamesAcrossRepositories(@TempDir Path tmp) throws Exception {
        File alpha = bareRepoWithHistory(tmp, "alpha", "ada@example.com");
        File beta = bareRepoWithHistory(tmp, "beta", "bob@example.com");
        File root = tmp.resolve("landscapes").toFile();
        FakeGitHub gitHub = new FakeGitHub();
        gitHub.orgs.put("acme", new CodeHostOrg("acme", "Acme", "", "https://github.com/acme", ""));
        gitHub.repos.put("acme", List.of(repo("acme", "alpha", alpha, 1, false, false), repo("acme", "beta", beta, 2, false, false)));
        CommandLineInterface cli = new CommandLineInterface();
        cli.setGitHubOrgClient(gitHub);
        String[] args = {"analyzeGitHubOrg", "-org", "acme", "-analysisRoot", root.getPath(), "-dataOnly"};
        cli.run(args);
        for (String name : List.of("alpha", "beta")) {
            File folder = new File(root, "acme/" + name);
            nl.obren.sokrates.sourcecode.core.CodeConfiguration config = repoConfig(folder);
            config.getFileHistoryAnalysis().setAnonymizeContributors(true);
            FileUtils.write(new File(folder, "config.json"), new nl.obren.sokrates.common.io.JsonGenerator().generate(config), UTF_8);
        }

        cli.run(args);

        String first = anonymizedContributor(new File(root, "acme/alpha"));
        String second = anonymizedContributor(new File(root, "acme/beta"));
        assertNotEquals(first, second, "two people are not merged into one, although each repository runs in its own process");
    }

    private static String anonymizedContributor(File folder) throws IOException {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(new File(folder, "reports/data/data.zip"))) {
            String results = new String(zip.getInputStream(zip.getEntry("analysisResults.json")).readAllBytes(), UTF_8);
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"(Contributor \\d+)\"").matcher(results);
            assertTrue(matcher.find(), "an anonymized contributor");
            return matcher.group(1);
        }
    }

    private static File bareRepoWithHistory(Path tmp, String name, String email) throws Exception {
        File work = tmp.resolve("work-" + name).toFile();
        File bare = tmp.resolve(name + ".git").toFile();
        Git.init().setBare(true).setDirectory(bare).call().close();
        File source = new File(work, "src/" + name + ".ts");
        FileUtils.write(source, "export function " + name + "(x: number): number { return x + 1; }\n", UTF_8);
        try (Git git = Git.init().setDirectory(work).call()) {
            git.add().addFilepattern(".").call();
            git.commit().setMessage("initial").setAuthor(name, email).setCommitter(name, email).call();
            FileUtils.write(source, "export function " + name + "(x: number): number { return x + 2; }\n", UTF_8);
            git.add().addFilepattern(".").call();
            git.commit().setMessage("tweak").setAuthor(name, email).setCommitter(name, email).call();
            git.remoteAdd().setName("origin").setUri(new URIish(bare.toURI().toString())).call();
            git.push().setRemote("origin").setPushAll().call();
        }
        return bare;
    }
}
