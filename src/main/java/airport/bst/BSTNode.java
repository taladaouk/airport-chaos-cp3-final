package airport.bst;

import airport.model.Flight;

public class BSTNode {
    long start;            // KEY part 1
    String id;             // KEY part 2 (tie-breaker)
    long end;              // data
    Flight flight;         // data
    BSTNode left, right, parent;

    BSTNode(Flight f) {
        this.start = f.start; this.id = f.id; this.end = f.end; this.flight = f;
    }

    // Read-only access for other packages (e.g. P3's CrisisEngine uses predecessor(...).flight()).
    // The fields stay package-private so only the BST itself can change the tree.
    public Flight flight() { return flight; }
    public long start()    { return start; }
    public long end()      { return end; }
    public String id()     { return id; }

    /** Key order: start time first, then flight id. */
    static int cmp(long s1, String id1, long s2, String id2) {
        if (s1 != s2) return Long.compare(s1, s2);
        return id1.compareTo(id2);
    }
}
