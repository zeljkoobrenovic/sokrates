package nl.obren.sokrates.cli.git;

import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.diff.Edit;
import org.eclipse.jgit.lib.ObjectId;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The added and deleted lines per pair of file versions. A merge commit, diffed against its first parent,
 * repeats the diffs of the commits it merges; those are looked up here instead of computed again. The two
 * blob ids identify the contents, so a reused result is exactly the one the diff would give.
 * <p>
 * Thread-safe. Holds the most recently used pairs only: a merge is close to its commits in the log, so a
 * larger cache finds hardly any more (50,000 pairs, about 10 MB, find 42.6% of the changes of
 * elastic/elasticsearch, an unlimited cache 43.0%).
 */
class LineChurnCache {
    static final int MAX_PAIRS = 50_000;

    private final Map<BlobPair, LineChurn> churnPerPair;

    LineChurnCache() {
        this(MAX_PAIRS);
    }

    LineChurnCache(int maxPairs) {
        churnPerPair = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<BlobPair, LineChurn> eldest) {
                return size() > maxPairs;
            }
        };
    }

    /** Diffs outside the lock: two threads may compute the same pair at the same time, with the same result. */
    LineChurn churnOf(DiffEntry entry, DiffFormatter diffFormatter) throws IOException {
        BlobPair pair = new BlobPair(entry.getOldId().toObjectId(), entry.getNewId().toObjectId());
        LineChurn churn = get(pair);
        if (churn == null) {
            churn = diff(entry, diffFormatter);
            put(pair, churn);
        }
        return churn;
    }

    synchronized int size() {
        return churnPerPair.size();
    }

    private synchronized LineChurn get(BlobPair pair) {
        return churnPerPair.get(pair);
    }

    private synchronized void put(BlobPair pair, LineChurn churn) {
        churnPerPair.put(pair, churn);
    }

    private static LineChurn diff(DiffEntry entry, DiffFormatter diffFormatter) throws IOException {
        int added = 0;
        int deleted = 0;
        for (Edit edit : diffFormatter.toFileHeader(entry).toEditList()) {
            added += edit.getEndB() - edit.getBeginB();
            deleted += edit.getEndA() - edit.getBeginA();
        }
        return new LineChurn(added, deleted);
    }

    record LineChurn(int added, int deleted) {
    }

    private record BlobPair(ObjectId oldId, ObjectId newId) {
    }
}
