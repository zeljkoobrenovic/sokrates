package nl.obren.sokrates.sourcecode.landscape;

import nl.obren.sokrates.sourcecode.dependencies.ComponentDependency;
import nl.obren.sokrates.sourcecode.landscape.analysis.ContributorConnections;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Who is connected to whom in a time window, via the items (files or repositories) both changed. All pairs of
 * people are counted, but only the strongest ones are kept as dependencies, as a big repository has too many
 * to draw. Created by {@link PeoplePairsCounter}.
 */
public class PeopleDependencies {
    public static final int MAX_DEPENDENCIES = 10000;
    /** Only the strongest dependencies list (in their data) the items the two people share, and not all of them. */
    public static final int MAX_DEPENDENCIES_WITH_ITEMS = 100;
    public static final int MAX_ITEMS_PER_DEPENDENCY = 100;

    private final List<ComponentDependency> strongest;
    private final Map<String, Integer> connectionsPerPerson;
    private final int pairsCount;

    public PeopleDependencies() {
        this(new ArrayList<>(), new HashMap<>(), 0);
    }

    PeopleDependencies(List<ComponentDependency> strongest, Map<String, Integer> connectionsPerPerson, int pairsCount) {
        this.strongest = strongest;
        this.connectionsPerPerson = connectionsPerPerson;
        this.pairsCount = pairsCount;
    }

    /** At most {@link #MAX_DEPENDENCIES}, the ones with most shared items first; the count is the number of shared items. */
    public List<ComponentDependency> getStrongest() {
        return strongest;
    }

    /** The number of all connected pairs, also of those not among the strongest. */
    public int getPairsCount() {
        return pairsCount;
    }

    /** With how many others the person shares an item, over all pairs. */
    public int getConnectionsCount(String email) {
        return connectionsPerPerson.getOrDefault(email, 0);
    }

    /** Everyone with at least one connection, the most connected first (without the number of repositories). */
    public List<ContributorConnections> getConnections() {
        List<ContributorConnections> connections = new ArrayList<>();
        connectionsPerPerson.forEach((email, count) -> {
            ContributorConnections contributorConnections = new ContributorConnections();
            contributorConnections.setEmail(email);
            contributorConnections.setConnectionsCount(count);
            connections.add(contributorConnections);
        });
        connections.sort((a, b) -> b.getConnectionsCount() - a.getConnectionsCount());
        return connections;
    }
}
