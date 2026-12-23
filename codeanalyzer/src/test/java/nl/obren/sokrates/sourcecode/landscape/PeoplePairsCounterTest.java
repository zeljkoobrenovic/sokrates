package nl.obren.sokrates.sourcecode.landscape;

import nl.obren.sokrates.sourcecode.dependencies.ComponentDependency;
import nl.obren.sokrates.sourcecode.landscape.analysis.ContributorConnections;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PeoplePairsCounterTest {

    @Test
    void countsTheItemsEachPairSharesTheStrongestPairsFirst() {
        Map<String, List<String>> emailsPerItem = new LinkedHashMap<>();
        emailsPerItem.put("a.java", List.of("ann", "bob"));
        emailsPerItem.put("b.java", List.of("cid", "bob", "ann"));
        emailsPerItem.put("c.java", List.of("cid", "ann"));
        emailsPerItem.put("d.java", List.of("cid", "ann"));
        emailsPerItem.put("e.java", List.of("dan"));

        PeopleDependencies dependencies = PeoplePairsCounter.count(emailsPerItem);

        assertEquals(List.of("cid-ann 3 [b.java, c.java, d.java]", "ann-bob 2 [a.java, b.java]", "cid-bob 1 [b.java]"),
                dependencies.getStrongest().stream().map(PeoplePairsCounterTest::describe).collect(Collectors.toList()));
        assertEquals(3, dependencies.getPairsCount());
        assertEquals(2, dependencies.getConnectionsCount("ann"));
        assertEquals(0, dependencies.getConnectionsCount("dan"));
    }

    @Test
    void emailsThatDifferOnlyInCaseAreNotConnected() {
        PeopleDependencies dependencies = PeoplePairsCounter.count(Map.of("a.java", List.of("Ann@x.com", "ann@x.com")));

        assertEquals(0, dependencies.getPairsCount());
        assertTrue(dependencies.getStrongest().isEmpty());
        assertTrue(dependencies.getConnections().isEmpty());
    }

    @Test
    void givesTheSameCountsAsComparingAllPairs() {
        Random random = new Random(7);
        Map<String, Set<String>> emailsPerItem = new LinkedHashMap<>();
        for (int item = 0; item < 300; item++) {
            Set<String> emails = new LinkedHashSet<>();
            random.ints(random.nextInt(12), 0, 60).forEach(person -> emails.add("p" + person));
            emailsPerItem.put("file" + item, emails);
        }
        Map<Set<String>, Integer> expected = new HashMap<>();
        emailsPerItem.values().forEach(emails -> emails.forEach(email1 -> emails.stream()
                .filter(email2 -> email1.compareTo(email2) < 0)
                .forEach(email2 -> expected.merge(Set.of(email1, email2), 1, Integer::sum))));

        PeopleDependencies dependencies = PeoplePairsCounter.count(emailsPerItem);

        Map<Set<String>, Integer> actual = dependencies.getStrongest().stream()
                .collect(Collectors.toMap(d -> Set.of(d.getFromComponent(), d.getToComponent()), ComponentDependency::getCount));
        assertEquals(expected, actual);
        assertEquals(expected.size(), dependencies.getPairsCount());
    }

    @Test
    void keepsTheStrongestPairsButCountsTheConnectionsOfAll() {
        Map<String, List<String>> emailsPerItem = new LinkedHashMap<>();
        int people = 200;
        emailsPerItem.put("everyone", IntStream.range(0, people).mapToObj(i -> "p" + i).collect(Collectors.toList()));
        // The strongest pair comes last.
        IntStream.range(0, 150).forEach(i -> emailsPerItem.put("shared" + i, List.of("p198", "p199")));

        PeopleDependencies dependencies = PeoplePairsCounter.count(emailsPerItem);

        assertEquals(people * (people - 1) / 2, dependencies.getPairsCount());
        assertEquals(PeopleDependencies.MAX_DEPENDENCIES, dependencies.getStrongest().size());
        ComponentDependency strongest = dependencies.getStrongest().get(0);
        assertEquals("p198", strongest.getFromComponent());
        assertEquals(151, strongest.getCount());
        assertEquals(PeopleDependencies.MAX_ITEMS_PER_DEPENDENCY, strongest.getData().size());
        assertEquals(1, dependencies.getStrongest().get(PeopleDependencies.MAX_DEPENDENCIES_WITH_ITEMS - 1).getData().size());
        assertTrue(dependencies.getStrongest().get(PeopleDependencies.MAX_DEPENDENCIES_WITH_ITEMS).getData().isEmpty());

        List<ContributorConnections> connections = dependencies.getConnections();
        assertEquals(people, connections.size());
        assertTrue(connections.stream().allMatch(c -> c.getConnectionsCount() == people - 1));
        assertEquals(people - 1, ContributorConnectionUtils.getCMedian(connections));
    }

    private static String describe(ComponentDependency dependency) {
        return dependency.getFromComponent() + "-" + dependency.getToComponent() + " " + dependency.getCount() + " " + dependency.getData();
    }
}
