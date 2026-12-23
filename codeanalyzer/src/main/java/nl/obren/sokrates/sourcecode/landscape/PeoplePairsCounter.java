package nl.obren.sokrates.sourcecode.landscape;

import nl.obren.sokrates.sourcecode.dependencies.ComponentDependency;

import java.util.*;

/**
 * Counts for every pair of people how many items (files or repositories) they share. Goes person by person,
 * counting the shared items with each other person in arrays that are reused, so the memory needed grows with
 * the number of people and not with the number of pairs, which can be millions.
 */
class PeoplePairsCounter {
    private final List<String> items = new ArrayList<>();
    // The people of each item, as indices into emails.
    private final List<int[]> peoplePerItem = new ArrayList<>();
    private final List<String> emails = new ArrayList<>();
    // Emails that differ only in case are one person: these get the same number.
    private int[] personOfEmail;
    // Per email its items (ascending) and its position among the people of each of them.
    private int[][] itemsPerEmail;
    private int[][] positionsPerEmail;

    private PeoplePairsCounter(Map<String, ? extends Collection<String>> emailsPerItem) {
        indexItems(emailsPerItem);
        indexEmails();
    }

    /** The items are taken in the map's order, which decides about the order of equally strong pairs. */
    static PeopleDependencies count(Map<String, ? extends Collection<String>> emailsPerItem) {
        return new PeoplePairsCounter(emailsPerItem).count();
    }

    private void indexItems(Map<String, ? extends Collection<String>> emailsPerItem) {
        Map<String, Integer> indices = new HashMap<>();
        emailsPerItem.forEach((item, itemEmails) -> {
            int[] people = new LinkedHashSet<>(itemEmails).stream().mapToInt(email -> {
                Integer index = indices.putIfAbsent(email, emails.size());
                if (index != null) {
                    return index;
                }
                emails.add(email);
                return emails.size() - 1;
            }).toArray();
            if (people.length > 1) {
                items.add(item);
                peoplePerItem.add(people);
            }
        });
    }

    private void indexEmails() {
        Map<String, Integer> persons = new HashMap<>();
        personOfEmail = emails.stream().mapToInt(email -> persons.computeIfAbsent(email.toLowerCase(Locale.ROOT), key -> persons.size())).toArray();

        int[] sizes = new int[emails.size()];
        peoplePerItem.forEach(people -> Arrays.stream(people).forEach(email -> sizes[email]++));
        itemsPerEmail = Arrays.stream(sizes).mapToObj(int[]::new).toArray(int[][]::new);
        positionsPerEmail = Arrays.stream(sizes).mapToObj(int[]::new).toArray(int[][]::new);
        int[] filled = new int[emails.size()];
        for (int item = 0; item < peoplePerItem.size(); item++) {
            int[] people = peoplePerItem.get(item);
            for (int position = 0; position < people.length; position++) {
                int email = people[position];
                itemsPerEmail[email][filled[email]] = item;
                positionsPerEmail[email][filled[email]] = position;
                filled[email]++;
            }
        }
    }

    private PeopleDependencies count() {
        PriorityQueue<Pair> strongest = new PriorityQueue<>(Pair.STRONGEST_FIRST.reversed());
        int[] connections = new int[emails.size()];
        int pairsCount = 0;
        // What the current email shares with each other one; the entries used are reset after each email.
        int[] shared = new int[emails.size()];
        Pair[] firstShared = new Pair[emails.size()];
        int[] others = new int[emails.size()];

        for (int email = 0; email < emails.size(); email++) {
            int othersCount = countShared(email, shared, firstShared, others);
            for (int i = 0; i < othersCount; i++) {
                int other = others[i];
                connections[email]++;
                connections[other]++;
                addIfStrong(strongest, firstShared[other].withCount(shared[other]));
                shared[other] = 0;
                firstShared[other] = null;
            }
            pairsCount += othersCount;
        }

        return new PeopleDependencies(toDependencies(strongest), connectionsPerPerson(connections), pairsCount);
    }

    /** Fills shared, firstShared and others for the emails after this one (each pair is counted once); returns their number. */
    private int countShared(int email, int[] shared, Pair[] firstShared, int[] others) {
        int othersCount = 0;
        for (int i = 0; i < itemsPerEmail[email].length; i++) {
            int item = itemsPerEmail[email][i];
            int[] people = peoplePerItem.get(item);
            for (int position = 0; position < people.length; position++) {
                int other = people[position];
                if (other <= email || personOfEmail[other] == personOfEmail[email]) {
                    continue;
                }
                if (shared[other]++ == 0) {
                    others[othersCount++] = other;
                    firstShared[other] = Pair.of(email, positionsPerEmail[email][i], other, position, item);
                }
            }
        }
        return othersCount;
    }

    private static void addIfStrong(PriorityQueue<Pair> strongest, Pair pair) {
        if (strongest.size() < PeopleDependencies.MAX_DEPENDENCIES) {
            strongest.add(pair);
        } else if (Pair.STRONGEST_FIRST.compare(pair, strongest.peek()) < 0) {
            strongest.remove();
            strongest.add(pair);
        }
    }

    private List<ComponentDependency> toDependencies(Collection<Pair> pairs) {
        List<Pair> sorted = new ArrayList<>(pairs);
        sorted.sort(Pair.STRONGEST_FIRST);
        List<ComponentDependency> dependencies = new ArrayList<>(sorted.size());
        sorted.forEach(pair -> {
            ComponentDependency dependency = new ComponentDependency(emails.get(pair.from), emails.get(pair.to));
            dependency.setCount(pair.count);
            dependencies.add(dependency);
        });
        addItems(dependencies, sorted.subList(0, Math.min(sorted.size(), PeopleDependencies.MAX_DEPENDENCIES_WITH_ITEMS)));
        return dependencies;
    }

    /** Lists the first shared items of the given pairs in the data of their dependencies. */
    private void addItems(List<ComponentDependency> dependencies, List<Pair> pairs) {
        BitSet present = new BitSet(emails.size());
        for (int item = 0; item < items.size(); item++) {
            present.clear();
            Arrays.stream(peoplePerItem.get(item)).forEach(present::set);
            for (int i = 0; i < pairs.size(); i++) {
                List<String> data = dependencies.get(i).getData();
                if (data.size() < PeopleDependencies.MAX_ITEMS_PER_DEPENDENCY
                        && present.get(pairs.get(i).from) && present.get(pairs.get(i).to)) {
                    data.add(items.get(item));
                }
            }
        }
    }

    private Map<String, Integer> connectionsPerPerson(int[] connections) {
        Map<String, Integer> map = new HashMap<>();
        for (int email = 0; email < connections.length; email++) {
            if (connections[email] > 0) {
                map.put(emails.get(email), connections[email]);
            }
        }
        return map;
    }

    /** Two people, in the order they have in the first item they share. */
    private record Pair(int from, int to, int count, int firstItem, int fromPosition, int toPosition) {
        // Equally strong pairs come in the order in which they are found going through the items.
        private static final Comparator<Pair> STRONGEST_FIRST = Comparator.comparingInt(Pair::count).reversed()
                .thenComparingInt(Pair::firstItem)
                .thenComparingInt(Pair::fromPosition)
                .thenComparingInt(Pair::toPosition);

        private static Pair of(int email, int position, int other, int otherPosition, int item) {
            return position < otherPosition
                    ? new Pair(email, other, 0, item, position, otherPosition)
                    : new Pair(other, email, 0, item, otherPosition, position);
        }

        private Pair withCount(int newCount) {
            return new Pair(from, to, newCount, firstItem, fromPosition, toPosition);
        }
    }
}
