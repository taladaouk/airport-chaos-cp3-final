package airport.bst;

import airport.model.Flight;
import airport.model.FlightStatus;
import airport.registry.FlightHashTable;
import java.util.ArrayList;
import java.util.List;

/**
 * Holds one RunwayBST per runway name. No HashMap: two parallel lists + linear search
 * (there are only a handful of runways). Runways are NOT hardcoded.
 */
public class RunwayScheduler {
    private final ArrayList<String> names = new ArrayList<>();
    private final ArrayList<RunwayBST> trees = new ArrayList<>();

    /** Returns the tree for this runway, creating it the first time. */
    public RunwayBST tree(String runway) {
        for (int i = 0; i < names.size(); i++)
            if (names.get(i).equals(runway)) return trees.get(i);
        names.add(runway);
        RunwayBST t = new RunwayBST();
        trees.add(t);
        return t;
    }

    /**
     * Returns the tree for this runway, or null if the runway has never had a flight.
     * Unlike tree(), it NEVER creates a tree, so read-only queries (conflicts, earliestSlot,
     * consistency checks) on a mistyped runway such as "R9" leave no trace behind.
     */
    RunwayBST lookup(String runway) {
        for (int i = 0; i < names.size(); i++)
            if (names.get(i).equals(runway)) return trees.get(i);
        return null;
    }

    /** True if this runway has been seen (used by P3 to report "unknown runway"). Never creates a tree. */
    public boolean hasRunway(String runway) {
        return lookup(runway) != null;
    }

    public List<String> runways() { return new ArrayList<>(names); }

    /** Inserts without a conflict check (used when loading flights already known to be valid). */
    public boolean add(Flight f)    { return tree(f.runway).insert(f); }

    /**
     * Inserts f only if [f.start, f.end) clashes with nothing on its runway.
     * Returns the clashing flights; an EMPTY list means f was inserted.
     * A non-empty list means the insert was REFUSED and the tree is unchanged.
     */
    public List<Flight> addIfFree(Flight f) {
        RunwayBST t = tree(f.runway);
        List<Flight> clashes = t.conflicts(f.start, f.end);
        if (clashes.isEmpty() && !t.insert(f)) clashes.add(f);   // duplicate key also counts as refused
        return clashes;
    }
    /** Removes f from its runway's tree. Must be called BEFORE f.start is changed. */
    public boolean remove(Flight f) {
        RunwayBST t = lookup(f.runway);
        return t != null && t.delete(f.start, f.id);
    }

    /** Flights overlapping [s, e) on this runway. Unknown runway = no flights = no conflicts (and no tree is created). */
    public List<Flight> conflicts(String runway, long s, long e) {
        RunwayBST t = lookup(runway);
        return t == null ? new ArrayList<>() : t.conflicts(s, e);
    }

    /** Earliest free start in {from, from+5, ...} up to latestStart, or -1. Unknown runway is empty, so 'from' is free. */
    public long earliestSlot(String runway, long from, long dur, long latestStart) {
        RunwayBST t = lookup(runway);
        if (t != null) return t.earliestSlot(from, dur, latestStart);
        if (dur <= 0) throw new IllegalArgumentException("duration must be positive");
        return from <= latestStart ? from : -1;
    }

    /**
     * Safely moves an ACTIVE flight to [newStart, newEnd) on its own runway (RESCHEDULE / crisis recovery).
     * The BST key contains the start time, so the order MUST be: remove -> change times -> insert.
     * Returns the clashing flights; an EMPTY list means the move happened.
     * If the new slot clashes, the flight is put back exactly where it was (rollback) and the
     * trees are unchanged. The registry holds the same Flight object, so it stays in sync.
     */
    public List<Flight> move(Flight f, long newStart, long newEnd) {
        if (newEnd <= newStart) throw new IllegalArgumentException("end must be after start");
        if (!remove(f)) throw new IllegalStateException(f.id + " is not in the " + f.runway + " tree");
        long oldStart = f.start, oldEnd = f.end;
        f.start = newStart;
        f.end = newEnd;
        List<Flight> clashes = addIfFree(f);
        if (!clashes.isEmpty()) {                 // refused: restore the old interval and re-insert
            f.start = oldStart;
            f.end = oldEnd;
            tree(f.runway).insert(f);             // its old slot is free: we just removed it from there
        }
        return clashes;
    }

    /**
     * The form the team plan asks for: checkConsistency(FlightHashTable reg).
     * Returns a list of problems (empty = OK). Tests call this after every mutation.
     */
    public List<String> checkConsistency(FlightHashTable reg) {
        return checkConsistency(reg.all());
    }

    /**
     * Checks registry and trees agree. Returns a list of problems (empty = OK).
     * Works on any collection of the registry's flights (the hash table's all()).
     */
    public List<String> checkConsistency(Iterable<Flight> registryFlights) {
        List<String> problems = new ArrayList<>();

        // Check 1: every active registry flight sits in its runway's tree, as the SAME object, with the same times.
        int active = 0;
        for (Flight f : registryFlights) {
            if (f.status == FlightStatus.CANCELLED) continue;      // cancelled flights must NOT be in a tree
            active++;
            RunwayBST t = lookup(f.runway);
            if (t == null) {
                problems.add(f.id + ": runway " + f.runway + " has no tree");
                continue;
            }
            BSTNode n = t.find(f.start, f.id);
            if (n == null)            problems.add(f.id + ": active in registry but missing from " + f.runway + " tree");
            else if (n.flight != f)   problems.add(f.id + ": tree holds a different Flight object than the registry");
            else if (n.end != f.end)  problems.add(f.id + ": end time differs (tree " + n.end + ", registry " + f.end + ")");
        }

        // Checks 2 and 3: walk every tree.
        int inTrees = 0;
        for (int i = 0; i < names.size(); i++) {
            String rw = names.get(i);
            List<BSTNode> nodes = trees.get(i).inorderNodes();
            if (nodes.size() != trees.get(i).size())
                problems.add(rw + ": size counter " + trees.get(i).size() + " but " + nodes.size() + " nodes");
            inTrees += nodes.size();
            BSTNode prev = null;
            for (BSTNode n : nodes) {
                Flight f = n.flight;
                if (f.status == FlightStatus.CANCELLED) problems.add(f.id + ": CANCELLED but still in " + rw + " tree");
                if (!f.runway.equals(rw))               problems.add(f.id + ": in " + rw + " tree but its runway is " + f.runway);
                if (n.start != f.start || n.end != f.end)
                    problems.add(f.id + ": node key/time out of date (was the flight changed before being removed?)");
                if (prev != null && prev.end > n.start)
                    problems.add(rw + ": " + prev.id + " overlaps " + n.id);
                prev = n;
            }
        }

        // Check 2: the counts must match (catches flights left in a tree after being removed from the registry).
        if (inTrees != active)
            problems.add("count mismatch: " + active + " active flights in registry, " + inTrees + " nodes in trees");

        return problems;
    }
}
