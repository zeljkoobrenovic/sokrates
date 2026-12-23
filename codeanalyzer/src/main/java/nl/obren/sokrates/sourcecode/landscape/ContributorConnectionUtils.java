package nl.obren.sokrates.sourcecode.landscape;

import nl.obren.sokrates.common.utils.ProcessingStopwatch;
import nl.obren.sokrates.sourcecode.analysis.results.CodeAnalysisResults;
import nl.obren.sokrates.sourcecode.contributors.Contributor;
import nl.obren.sokrates.sourcecode.dependencies.ComponentDependency;
import nl.obren.sokrates.sourcecode.filehistory.DateUtils;
import nl.obren.sokrates.sourcecode.landscape.analysis.ContributorConnections;
import nl.obren.sokrates.sourcecode.landscape.analysis.ContributorRepositories;
import nl.obren.sokrates.sourcecode.landscape.analysis.ContributorRepositoryInfo;

import java.util.*;
import java.util.stream.Collectors;

public class ContributorConnectionUtils {

    public static final int MAX_HISTORY_LENGTH = 500000;
    public static final int MAX_PEOPLE_DEPENDENCIES_SIZE = 10000;

    public static List<ContributorConnection> getContributorConnections(PeopleDependencies peopleDependencies,
                                                                        List<Contributor> contributors, ContributionCounter contributionCounter) {
        List<ContributorConnection> contributorConnections = new ArrayList<>();
        contributors.forEach(contributor -> contributorConnections.add(new ContributorConnection(contributor.getEmail(), contributor.getUserName(),
                peopleDependencies.getConnectionsCount(contributor.getEmail()), contributionCounter.count(contributor))));
        contributorConnections.sort((a, b) -> b.getCount() - a.getCount());
        return contributorConnections;
    }

    public static PeopleDependencies getPeopleDependencies(CodeAnalysisResults codeAnalysisResults, int daysAgo) {
        String processingName = "analysis/contributors/get people dependencies/" + daysAgo + " days";
        ProcessingStopwatch.start(processingName);
        Map<String, Set<String>> emailsPerPath = new HashMap<>();
        Map<String, Boolean> dateInWindow = new HashMap<>();

        codeAnalysisResults.getFilesHistoryAnalysisResults().getHistory(Integer.MAX_VALUE).forEach(fileModificationHistory ->
                fileModificationHistory.getCommits().stream()
                        .filter(commit -> dateInWindow.computeIfAbsent(commit.getDate(), date -> DateUtils.isCommittedBetween(date, 0, daysAgo)))
                        .forEach(commit -> addDistinct(emailsPerPath, fileModificationHistory.getPath(), commit.getEmail())));

        PeopleDependencies dependencies = PeoplePairsCounter.count(emailsPerPath);
        ProcessingStopwatch.end(processingName);
        return dependencies;
    }

    /**
     * Adds the value to the key's set, created on first use. Not with computeIfAbsent, as that gives a HashMap
     * another iteration order, which decides about the order of equally strong dependencies in the reports.
     */
    private static void addDistinct(Map<String, Set<String>> map, String key, String value) {
        Set<String> values = map.get(key);
        if (values == null) {
            values = new LinkedHashSet<>();
            map.put(key, values);
        }
        values.add(value);
    }

    public static List<ComponentDependency> getPeopleFileDependencies(CodeAnalysisResults codeAnalysisResults, int daysAgo) {
        String processingName = "analysis/contributors/get people file dependencies/" + daysAgo + " days";
        ProcessingStopwatch.start(processingName);
        List<ComponentDependency> dependencies = new ArrayList<>();
        Map<String, ComponentDependency> dependenciesMap = new HashMap<>();

        codeAnalysisResults.getFilesHistoryAnalysisResults().getHistory(Integer.MAX_VALUE).forEach(fileModificationHistory -> {
            fileModificationHistory.getCommits().stream()
                    .filter(commit -> DateUtils.isCommittedBetween(commit.getDate(), 0, daysAgo))
                    .forEach(commit -> {
                        if (dependencies.size() > MAX_PEOPLE_DEPENDENCIES_SIZE) {
                            return;
                        }
                        String path = "[" + fileModificationHistory.getPath() + "]";
                        String email = commit.getEmail();
                        String key1 = email + "::" + path;
                        String key2 = path + "::" + email;

                        ComponentDependency dependency;
                        if (dependenciesMap.containsKey(key1)) {
                            dependency = dependenciesMap.get(key1);
                        } else if (dependenciesMap.containsKey(key2)) {
                            dependency = dependenciesMap.get(key2);
                        } else {
                            dependency = new ComponentDependency(email, path);
                            dependenciesMap.put(key1, dependency);
                            dependencies.add(dependency);
                        }

                        dependency.setCount(dependency.getCount() + 1);
                    });
        });
        dependencies.sort((a, b) -> b.getCount() - a.getCount());
        ProcessingStopwatch.end(processingName);
        return dependencies;
    }

    public static PeopleDependencies getPeopleDependencies(List<ContributorRepositories> contributors, int daysAgo1, int daysAgo2) {
        Map<String, Set<String>> emailsPerRepository = new HashMap<>();

        contributors.forEach(contributorRepositories -> contributorRepositories.getRepositories().stream()
                .filter(repository -> DateUtils.isAnyDateCommittedBetween(repository.getCommitDates(), daysAgo1, daysAgo2))
                .forEach(repository -> {
                    String repositoryName = "[" + repository.getRepositoryAnalysisResults().getAnalysisResults().getMetadata().getName() + "]";
                    addDistinct(emailsPerRepository, repositoryName, contributorRepositories.getContributor().getEmail());
                }));

        return PeoplePairsCounter.count(emailsPerRepository);
    }

    public static List<ComponentDependency> getPeopleRepositoryDependencies(List<ContributorRepositories> contributors, int daysAgo1, int daysAgo2) {
        List<ComponentDependency> dependencies = new ArrayList<>();
        Map<String, ComponentDependency> dependenciesMap = new HashMap<>();
        Map<String, List<String>> repositoryNamesMap = new HashMap<>();

        contributors.stream()
                .forEach(contributorRepositories -> {
                    contributorRepositories.getRepositories().stream()
                            .filter(repository -> DateUtils.isAnyDateCommittedBetween(repository.getCommitDates(), daysAgo1, daysAgo2))
                            .forEach(repository -> {
                                if (dependencies.size() > MAX_PEOPLE_DEPENDENCIES_SIZE) {
                                    return;
                                }
                                String email = contributorRepositories.getContributor().getEmail();
                                String repositoryName = "[" + repository.getRepositoryAnalysisResults().getAnalysisResults().getMetadata().getName() + "]";
                                String key1 = email + "::" + repositoryName;
                                String key2 = repositoryName + "::" + email;

                                if (dependenciesMap.containsKey(key1)) {
                                    if (!repositoryNamesMap.get(key1).contains(repositoryName)) {
                                        dependenciesMap.get(key1).increment(1);
                                        repositoryNamesMap.get(key1).add(repositoryName);
                                    }
                                } else if (dependenciesMap.containsKey(key2)) {
                                    if (!repositoryNamesMap.get(key2).contains(repositoryName)) {
                                        dependenciesMap.get(key2).increment(1);
                                        repositoryNamesMap.get(key2).add(repositoryName);
                                    }
                                } else {
                                    ComponentDependency dependency = new ComponentDependency(email, repositoryName);
                                    dependenciesMap.put(key1, dependency);
                                    dependencies.add(dependency);
                                    repositoryNamesMap.put(key1, new ArrayList<>(Arrays.asList(repositoryName)));
                                }
                            });
                });

        return dependencies;
    }

    public static int getRepositoryCount(List<ContributorRepositories> contributors, String email, int daysAgo1, int daysAgo2) {
        Set<String> repositoryNames = new HashSet<>();
        contributors.stream().filter(c -> c.getContributor().getEmail().equalsIgnoreCase(email)).forEach(contributorRepositories -> {
            List<ContributorRepositoryInfo> repositories = contributorRepositories.getRepositories();
            repositories.stream().filter(p -> DateUtils.isAnyDateCommittedBetween(p.getCommitDates(), daysAgo1, daysAgo2)).forEach(repository -> {
                repositoryNames.add(repository.getRepositoryAnalysisResults().getAnalysisResults().getMetadata().getName());
            });
        });

        return repositoryNames.size();
    }

    public static List<ContributorConnections> getConnectionsViaRepositories(List<ContributorRepositories> contributors, PeopleDependencies peopleDependencies, int daysAgo1, int daysAgo2) {
        Map<String, Set<String>> repositoriesPerPerson = new HashMap<>();
        contributors.forEach(contributorRepositories -> contributorRepositories.getRepositories().stream()
                .filter(repository -> DateUtils.isAnyDateCommittedBetween(repository.getCommitDates(), daysAgo1, daysAgo2))
                .forEach(repository -> repositoriesPerPerson
                        .computeIfAbsent(contributorRepositories.getContributor().getEmail().toLowerCase(Locale.ROOT), email -> new HashSet<>())
                        .add(repository.getRepositoryAnalysisResults().getAnalysisResults().getMetadata().getName())));

        List<ContributorConnections> connections = peopleDependencies.getConnections();
        connections.forEach(connection -> connection.setRepositoriesCount(
                repositoriesPerPerson.getOrDefault(connection.getEmail().toLowerCase(Locale.ROOT), Collections.emptySet()).size()));
        return connections;
    }

    public static List<ComponentDependency> getRepositoryDependenciesViaPeople(List<ContributorRepositories> contributors, int daysAgo1, int daysAgo2) {
        Map<String, ComponentDependency> map = new HashMap<>();

        contributors.forEach(contributorRepositories -> {
            List<ContributorRepositoryInfo> repositories = contributorRepositories.getRepositories().stream()
                    .filter(p -> DateUtils.isAnyDateCommittedBetween(p.getCommitDates(), daysAgo1, daysAgo2)).collect(Collectors.toList());
            repositories.forEach(repository1 -> {
                repositories.forEach(repository2 -> {
                    if (repository1 == repository2) return;

                    String name1 = "[" + repository1.getRepositoryAnalysisResults().getAnalysisResults().getMetadata().getName() + "]";
                    String name2 = "[" + repository2.getRepositoryAnalysisResults().getAnalysisResults().getMetadata().getName() + "]";

                    String key1 = name1 + "::" + name2;
                    String key2 = name2 + "::" + name1;

                    if (map.containsKey(key1)) {
                        map.get(key1).increment(1);
                    } else if (map.containsKey(key2)) {
                        map.get(key2).increment(1);
                    } else {
                        ComponentDependency dependency = new ComponentDependency(name1, name2);
                        map.put(key1, dependency);
                    }
                });
            });
        });

        // The nested repositories loop visits each unordered repo pair twice (r1,r2) and (r2,r1):
        // the first visit creates the dependency (count starts at 1), the reverse visit increments
        // it, so every per-contributor co-occurrence is counted as 2. Halve to recover the real
        // number of people connecting the pair (mirrors DependenciesCreator.getIndirectDependencies).
        List<ComponentDependency> repositoryDependencies = new ArrayList<>(map.values());
        repositoryDependencies.forEach(dependency -> dependency.setCount(dependency.getCount() / 2));
        repositoryDependencies.sort((a, b) -> b.getCount() - a.getCount());

        return repositoryDependencies;
    }

    public static double getCIndex(List<ContributorConnections> contributorConnections) {
        List<ContributorConnections> list = new ArrayList<>(contributorConnections);
        list.sort((a, b) -> b.getConnectionsCount() - a.getConnectionsCount());
        for (int factor = 0; factor < list.size(); factor++) {
            if (factor == list.get(factor).getConnectionsCount()) {
                return factor;
            } else if (factor > list.get(factor).getConnectionsCount()) {
                return factor - 1;
            }
        }
        return 0;
    }

    public static double getCMedian(List<ContributorConnections> contributorConnections) {
        List<ContributorConnections> list = new ArrayList<>(contributorConnections);
        list.sort((a, b) -> b.getConnectionsCount() - a.getConnectionsCount());
        int n = list.size();
        if (n > 0) {
            int middle = n / 2;
            if (n % 2 == 1) {
                return list.get(middle).getConnectionsCount();
            } else {
                return (list.get(middle - 1).getConnectionsCount() + list.get(middle).getConnectionsCount()) / 2.0;
            }
        }
        return 0;
    }

    public static double getCMean(List<ContributorConnections> contributorConnections) {
        List<ContributorConnections> list = new ArrayList<>(contributorConnections);
        list.sort((a, b) -> b.getConnectionsCount() - a.getConnectionsCount());
        if (list.size() > 0) {
            int total[] = {0};
            list.forEach(connections -> total[0] += connections.getConnectionsCount());
            return (double) total[0] / list.size();
        }
        return 0;
    }

    public static double getPMedian(List<ContributorConnections> contributorConnections) {
        List<ContributorConnections> list = new ArrayList<>(contributorConnections);
        ;
        list.sort((a, b) -> b.getRepositoriesCount() - a.getRepositoriesCount());
        int n = list.size();
        if (n > 0) {
            int middle = n / 2;
            if (n % 2 == 1) {
                return list.get(middle).getRepositoriesCount();
            } else {
                return (list.get(middle - 1).getRepositoriesCount() + list.get(middle).getRepositoriesCount()) / 2.0;
            }
        }
        return 0;
    }

    public static double getPMean(List<ContributorConnections> contributorConnections) {
        List<ContributorConnections> list = new ArrayList<>(contributorConnections);
        ;
        if (list.size() > 0) {
            int total[] = {0};
            list.forEach(connections -> total[0] += connections.getRepositoriesCount());
            return (double) total[0] / list.size();
        }
        return 0;
    }

    public static double getPIndex(List<ContributorConnections> contributorConnections) {
        List<ContributorConnections> list = new ArrayList<>(contributorConnections);
        list.sort((a, b) -> b.getRepositoriesCount() - a.getRepositoriesCount());
        for (int factor = 0; factor < list.size(); factor++) {
            if (factor == list.get(factor).getRepositoriesCount()) {
                return factor;
            } else if (factor > list.get(factor).getRepositoriesCount()) {
                return factor - 1;
            }
        }
        return 0;
    }

    public static long getContributorsActiveInPeriodCount(List<ContributorRepositories> contributors, int daysAgo1, int daysAgo2) {
        int count[] = {0};

        contributors.forEach(contributorRepoistories -> {
            boolean active[] = {false};
            contributorRepoistories.getRepositories().forEach(contributorRepository -> {
                if (DateUtils.isAnyDateCommittedBetween(contributorRepository.getCommitDates(), daysAgo1, daysAgo2)) {
                    active[0] = true;
                    return;
                }
            });

            if (active[0]) {
                count[0] += 1;
            }
        });

        return count[0];
    }
}
