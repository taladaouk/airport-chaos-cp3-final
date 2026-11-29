package airport.bst;

import airport.cli.Trace;
import airport.model.Flight;
import airport.model.TimeUtil;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * One unbalanced BST per runway, keyed by (start, id).
 * RULE: every method uses loops, never recursion (sorted input makes depth = n,
 * and recursion would overflow the Java stack at around 10k-20k nodes).
 *
 * Invariant kept by the callers (RunwayScheduler / P3): the intervals [start, end)
 * stored in one tree never overlap.
 */
public class RunwayBST {
    BSTNode root;
    private int size;
    public long lastComparisons;   // comparisons made by the last insert/search/pred/succ (for P4's benchmark)

    public int size() { return size; }
    public boolean isEmpty() { return root == null; }

    // =====================================================================
    // Day 1 (Mon): insert, search, inorder, height
    // =====================================================================

    /** Insert f as a leaf. Returns false if the key (start, id) already exists. O(h). */
    public boolean insert(Flight f) {
        lastComparisons = 0;
        BSTNode parent = null;
        BSTNode cur = root;
        int c = 0;
        while (cur != null) {                       // walk down to an empty spot
            parent = cur;
            c = BSTNode.cmp(f.start, f.id, cur.start, cur.id);
            lastComparisons++;
            if (c == 0) return false;               // exact duplicate key: refuse
            cur = (c < 0) ? cur.left : cur.right;
        }
        BSTNode node = new BSTNode(f);
        node.parent = parent;
        if (parent == null) root = node;            // tree was empty
        else if (c < 0) parent.left = node;
        else parent.right = node;
        size++;
        return true;
    }

    /** Returns the node with this exact key, or null. Logs the path through Trace when TRACE is on. O(h). */
    public BSTNode search(long start, String id) {
        lastComparisons = 0;
        StringBuilder path = Trace.on ? new StringBuilder("[BST search] ") : null;
        BSTNode cur = root;
        String step = "root";
        while (cur != null) {
            int c = BSTNode.cmp(start, id, cur.start, cur.id);
            lastComparisons++;
            if (path != null) path.append(step).append(label(cur));
            if (c == 0) {
                if (path != null) Trace.log(path.append(" FOUND").toString());
                return cur;
            }
            if (c < 0) { cur = cur.left;  step = " -> L"; }
            else       { cur = cur.right; step = " -> R"; }
        }
        if (path != null) Trace.log(path.append(" NOT FOUND").toString());
        return null;
    }

    /** Same as search but never prints (used internally, e.g. by checkConsistency and delete). */
    BSTNode find(long start, String id) {
        BSTNode cur = root;
        while (cur != null) {
            int c = BSTNode.cmp(start, id, cur.start, cur.id);
            if (c == 0) return cur;
            cur = (c < 0) ? cur.left : cur.right;
        }
        return null;
    }

    /** All flights in key order (= time order). O(n). */
    public List<Flight> inorder() {
        List<Flight> out = new ArrayList<>();
        for (BSTNode n : inorderNodes()) out.add(n.flight);
        return out;
    }

    /** Inorder traversal with an explicit stack: go left as far as possible, pop, visit, go right. */
    List<BSTNode> inorderNodes() {
        List<BSTNode> out = new ArrayList<>();
        ArrayDeque<BSTNode> stack = new ArrayDeque<>();
        BSTNode cur = root;
        while (cur != null || !stack.isEmpty()) {
            while (cur != null) {                   // push the whole left spine
                stack.push(cur);
                cur = cur.left;
            }
            BSTNode n = stack.pop();                // smallest not-yet-visited node
            out.add(n);
            cur = n.right;                          // then everything bigger than it
        }
        return out;
    }

    /** Height in edges (empty tree = -1, one node = 0). Iterative BFS: count the levels. O(n). */
    public int height() {
        if (root == null) return -1;
        ArrayDeque<BSTNode> queue = new ArrayDeque<>();
        queue.add(root);
        int levels = 0;
        while (!queue.isEmpty()) {
            int levelSize = queue.size();           // all nodes currently queued are on one level
            for (int i = 0; i < levelSize; i++) {
                BSTNode n = queue.poll();
                if (n.left != null) queue.add(n.left);
                if (n.right != null) queue.add(n.right);
            }
            levels++;
        }
        return levels - 1;                          // levels counts nodes on the longest path; height counts edges
    }

    // =====================================================================
    // Day 2 (Tue): delete, predecessor, successor, rangeSearch
    // =====================================================================

    /** Delete the node with this key. Returns false if not found. Handles 0/1/2 children and the root. O(h). */
    public boolean delete(long start, String id) {
        BSTNode z = find(start, id);
        if (z == null) return false;

        // Case 3 (two children): copy the successor's data into z, then delete the successor node instead.
        // The successor = leftmost node of the right subtree. It has no left child, so it is case 1 or 2.
        if (z.left != null && z.right != null) {
            BSTNode s = z.right;
            while (s.left != null) s = s.left;
            if (Trace.on) Trace.log("[BST delete] " + label(z) + " has 2 children -> replaced by successor " + label(s));
            z.start = s.start;
            z.id = s.id;
            z.end = s.end;
            z.flight = s.flight;
            z = s;                                  // now remove the successor's old node
        }

        // Cases 1 and 2: z has at most one child. Connect that child (or null) to z's parent.
        BSTNode child = (z.left != null) ? z.left : z.right;
        if (child != null) child.parent = z.parent;
        if (z.parent == null) root = child;         // z was the root
        else if (z == z.parent.left) z.parent.left = child;
        else z.parent.right = child;

        size--;
        return true;
    }

    /** Largest node with key < (s, id). Works even if (s, id) is not in the tree. O(h). Prints the result when TRACE is on. */
    public BSTNode predecessor(long s, String id) {
        BSTNode p = pred(s, id);
        if (Trace.on) Trace.log("[BST pred] of (" + hhmm(s) + "," + id + ") = "
                + (p == null ? "none" : label(p)) + "  (" + lastComparisons + " comparisons)");
        return p;
    }

    /** Smallest node with key > (s, id). Works even if (s, id) is not in the tree. O(h). Prints the result when TRACE is on. */
    public BSTNode successor(long s, String id) {
        BSTNode q = succ(s, id);
        if (Trace.on) Trace.log("[BST succ] of (" + hhmm(s) + "," + id + ") = "
                + (q == null ? "none" : label(q)) + "  (" + lastComparisons + " comparisons)");
        return q;
    }

    /** Silent predecessor (no TRACE output), used inside conflicts(). */
    BSTNode pred(long s, String id) {
        lastComparisons = 0;
        BSTNode cur = root, best = null;
        while (cur != null) {
            lastComparisons++;
            if (BSTNode.cmp(cur.start, cur.id, s, id) < 0) {
                best = cur;                         // cur is smaller: a candidate; look for a bigger one on the right
                cur = cur.right;
            } else {
                cur = cur.left;                     // cur is too big: go smaller
            }
        }
        return best;
    }

    /** Silent successor (no TRACE output), used inside conflicts(). */
    BSTNode succ(long s, String id) {
        lastComparisons = 0;
        BSTNode cur = root, best = null;
        while (cur != null) {
            lastComparisons++;
            if (BSTNode.cmp(cur.start, cur.id, s, id) > 0) {
                best = cur;                         // cur is bigger: a candidate; look for a smaller one on the left
                cur = cur.left;
            } else {
                cur = cur.right;                    // cur is too small: go bigger
            }
        }
        return best;
    }

    /** Flights with from <= start < to, in time order. Skips subtrees that cannot match. O(h + k). */
    public List<Flight> rangeSearch(long from, long to) {
        List<Flight> out = new ArrayList<>();
        ArrayDeque<BSTNode> stack = new ArrayDeque<>();
        BSTNode cur = root;
        while (cur != null || !stack.isEmpty()) {
            while (cur != null) {
                if (cur.start >= from) {            // cur may match: keep it, then look left for earlier ones
                    stack.push(cur);
                    cur = cur.left;
                } else {
                    cur = cur.right;                // cur and its whole left subtree are before 'from': skip them
                }
            }
            if (stack.isEmpty()) break;             // everything left was before 'from': nothing more to find
            BSTNode n = stack.pop();
            if (n.start >= to) break;               // inorder is ascending: everything after this is too late
            out.add(n.flight);
            cur = n.right;
        }
        return out;
    }

    // =====================================================================
    // Day 3 (Wed): conflicts, earliestSlot
    // =====================================================================

    /**
     * Flights on this runway that overlap [s, e).
     * Because stored intervals never overlap, only two kinds of flight can clash:
     *   1. the last flight starting before s, if it is still running at s (end > s);
     *   2. flights starting inside [s, e).
     * "" is smaller than every real id, so the key (s, "") sits just before every flight starting at s.
     */
    public List<Flight> conflicts(long s, long e) {
        List<Flight> out = new ArrayList<>();
        BSTNode p = pred(s, "");                    // last flight with start < s
        if (Trace.on) Trace.log("[BST conflict] check " + hhmm(s) + "-" + hhmm(e)
                + "  pred=" + (p == null ? "none" : label(p) + " ends " + hhmm(p.end)
                + (p.end > s ? " -> CONFLICT" : " -> ok")));
        if (p != null && p.end > s) out.add(p.flight);

        BSTNode q = succ(s, "");                    // first flight with start >= s
        while (q != null && q.start < e) {
            if (Trace.on) Trace.log("[BST conflict]   succ=" + label(q) + " starts before " + hhmm(e) + " -> CONFLICT");
            out.add(q.flight);
            q = succ(q.start, q.id);
        }
        if (Trace.on) Trace.log("[BST conflict]   next succ=" + (q == null ? "none" : label(q))
                + " -> " + (out.isEmpty() ? "NO CONFLICT" : out.size() + " conflict(s)"));
        return out;
    }

    /** Earliest t in {from, from+5, ...} with t <= latestStart and no conflict for [t, t+dur). -1 if none. */
    public long earliestSlot(long from, long dur, long latestStart) {
        if (dur <= 0) throw new IllegalArgumentException("duration must be positive");
        for (long t = from; t <= latestStart; t += 5) {
            if (conflicts(t, t + dur).isEmpty()) return t;
        }
        return -1;
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    /** Name used in the team plan for P4's benchmark helper; same as buildFromKeys. */
    public static RunwayBST buildTree(long[] keys) { return buildFromKeys(keys); }

    /** Builds a tree from start times (in the given order) with fake 5-minute flights. For P4's benchmark. */
    public static RunwayBST buildFromKeys(long[] starts) {
        RunwayBST t = new RunwayBST();
        for (int i = 0; i < starts.length; i++)
            t.insert(new Flight("B" + i, "XX", "AAA", "BBB", "R1", starts[i], starts[i] + 5, 2));
        return t;
    }

    private static String hhmm(long minutes) { return TimeUtil.format(minutes).substring(11); }

    private static String label(BSTNode n) { return "(" + hhmm(n.start) + "," + n.id + ")"; }
}
