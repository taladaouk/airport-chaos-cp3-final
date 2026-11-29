package airport.bst;

import static org.junit.jupiter.api.Assertions.*;

import airport.model.Flight;
import airport.model.TimeUtil;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** P2's tests 4-8 from the spec. */
class RunwayBSTTest {

    static long t(String hhmm) { return TimeUtil.parse("2026-11-27 " + hhmm); }

    static Flight f(String id, String runway, String from, String to) {
        return new Flight(id, "XX", "JFK", "BOS", runway, t(from), t(to), 2);
    }

    static List<String> ids(List<Flight> fs) {
        List<String> out = new ArrayList<>();
        for (Flight x : fs) out.add(x.id);
        return out;
    }

    static void assertSorted(RunwayBST tree) {
        List<BSTNode> ns = tree.inorderNodes();
        for (int i = 1; i < ns.size(); i++) {
            BSTNode a = ns.get(i - 1), b = ns.get(i);
            assertTrue(BSTNode.cmp(a.start, a.id, b.start, b.id) < 0, "inorder not sorted at " + b.id);
        }
    }

    // ---------------------------------------------------------------
    // Test 4 — Root deletion (two children)
    // ---------------------------------------------------------------
    @Test
    void test4_rootDeletionTwoChildren() {
        // Insert order gives a perfect 7-node tree:
        //            09:30
        //         /         \
        //     09:10         09:50
        //     /   \         /   \
        //  09:00 09:20   09:40 10:00
        RunwayBST tree = new RunwayBST();
        String[][] data = {
            {"D", "09:30"}, {"B", "09:10"}, {"F", "09:50"},
            {"A", "09:00"}, {"C", "09:20"}, {"E", "09:40"}, {"G", "10:00"}
        };
        for (String[] d : data) {
            long s = t(d[1]);
            assertTrue(tree.insert(new Flight(d[0], "XX", "JFK", "BOS", "R1", s, s + 5, 2)));
        }
        assertEquals(7, tree.size());
        assertEquals(2, tree.height());

        // Each of the first 3 roots has two children -> case 3 every time.
        String[] expectedNewRoot = {"E", "F", "G"};
        for (int i = 0; i < 3; i++) {
            BSTNode root = tree.root;
            assertNotNull(root.left);
            assertNotNull(root.right);
            int before = tree.size();

            assertTrue(tree.delete(root.start, root.id));

            assertEquals(before - 1, tree.size(), "size must drop by 1");
            assertEquals(before - 1, tree.inorder().size());
            assertSorted(tree);
            assertEquals(expectedNewRoot[i], tree.root.id, "root replaced by its successor");
            assertNull(tree.root.parent);
        }
        assertEquals(List.of("A", "B", "C", "G"), ids(tree.inorder()));
    }

    // ---------------------------------------------------------------
    // Test 5 — Predecessor / successor
    // ---------------------------------------------------------------
    @Test
    void test5_predecessorSuccessor() {
        RunwayBST tree = new RunwayBST();
        tree.insert(f("A100", "R1", "09:00", "09:05"));
        tree.insert(f("A101", "R1", "09:10", "09:15"));
        tree.insert(f("A102", "R1", "08:50", "08:55"));
        tree.insert(f("A103", "R1", "09:20", "09:25"));
        tree.insert(f("A104", "R1", "08:40", "08:45"));

        // key that exists
        assertEquals("A102", tree.predecessor(t("09:00"), "A100").id);
        assertEquals("A101", tree.successor(t("09:00"), "A100").id);

        // key that does not exist (between 09:00 and 09:10)
        assertEquals("A100", tree.predecessor(t("09:07"), "").id);
        assertEquals("A101", tree.successor(t("09:07"), "").id);

        // below the minimum
        assertNull(tree.predecessor(t("08:00"), ""));
        assertEquals("A104", tree.successor(t("08:00"), "").id);

        // above the maximum
        assertEquals("A103", tree.predecessor(t("10:00"), "").id);
        assertNull(tree.successor(t("10:00"), ""));
    }

    // ---------------------------------------------------------------
    // Test 6 — Exact boundary
    // ---------------------------------------------------------------
    @Test
    void test6_exactBoundary() {
        RunwayScheduler sch = new RunwayScheduler();
        sch.add(f("A1", "R1", "09:15", "09:20"));

        assertTrue(sch.conflicts("R1", t("09:20"), t("09:25")).isEmpty(),
                "[09:15,09:20) and [09:20,09:25) touch but do not clash");
        assertEquals(List.of("A1"), ids(sch.conflicts("R1", t("09:19"), t("09:24"))),
                "[09:19,09:24) overlaps by one minute");

        // and the touching flight is actually accepted
        assertTrue(sch.addIfFree(f("A2", "R1", "09:20", "09:25")).isEmpty());
        assertEquals(2, sch.tree("R1").size());
    }

    // ---------------------------------------------------------------
    // Test 7 — Cross-runway
    // ---------------------------------------------------------------
    @Test
    void test7_crossRunway() {
        RunwayScheduler sch = new RunwayScheduler();
        sch.add(f("A1", "R1", "09:00", "09:10"));

        assertTrue(sch.conflicts("R2", t("09:00"), t("09:10")).isEmpty(),
                "same interval on another runway is not a conflict");
        assertTrue(sch.addIfFree(f("B1", "R2", "09:00", "09:10")).isEmpty());

        assertEquals(1, sch.tree("R1").size());
        assertEquals(1, sch.tree("R2").size());
        assertEquals(List.of("A1"), ids(sch.conflicts("R1", t("09:05"), t("09:06"))));
        assertEquals(List.of("B1"), ids(sch.conflicts("R2", t("09:05"), t("09:06"))));
    }

    // ---------------------------------------------------------------
    // Test 8 — Conflict insertion
    // ---------------------------------------------------------------
    @Test
    void test8_conflictInsertionRefused() {
        RunwayScheduler sch = new RunwayScheduler();
        sch.add(f("A1", "R1", "08:50", "09:00"));
        sch.add(f("A2", "R1", "09:00", "09:10"));
        sch.add(f("A3", "R1", "09:10", "09:20"));
        sch.add(f("A4", "R1", "09:30", "09:40"));
        List<Flight> before = sch.tree("R1").inorder();

        // [08:55, 09:15) clashes with A1 (still running), A2 and A3 (start inside) — not A4.
        Flight intruder = f("X9", "R1", "08:55", "09:15");
        assertEquals(List.of("A1", "A2", "A3"), ids(sch.conflicts("R1", intruder.start, intruder.end)));

        List<Flight> clashes = sch.addIfFree(intruder);
        assertEquals(List.of("A1", "A2", "A3"), ids(clashes), "exact clashing IDs");
        assertEquals(4, sch.tree("R1").size(), "insert refused: size unchanged");
        assertNull(sch.tree("R1").search(intruder.start, intruder.id), "intruder not in tree");
        assertEquals(before, sch.tree("R1").inorder(), "tree unchanged");
        assertTrue(sch.checkConsistency(before).isEmpty());
    }

    // ---------------------------------------------------------------
    // Extra: checkConsistency(FlightHashTable), the form the team plan uses
    // ---------------------------------------------------------------
    @Test
    void consistencyWithRegistryTable() {
        airport.registry.FlightHashTable reg = new airport.registry.FlightHashTable();
        RunwayScheduler sch = new RunwayScheduler();
        Flight a = f("A1", "R1", "09:00", "09:05");
        Flight b = f("B1", "R2", "09:00", "09:05");
        reg.insert(a); sch.add(a);
        reg.insert(b); sch.add(b);
        assertTrue(sch.checkConsistency(reg).isEmpty());

        a.status = airport.model.FlightStatus.CANCELLED;      // cancelled in registry, still in tree
        assertTrue(sch.checkConsistency(reg).size() > 0);
        sch.remove(a);
        assertTrue(sch.checkConsistency(reg).isEmpty());
    }

    // ---------------------------------------------------------------
    // Extra: read-only queries on an unknown runway never create a tree
    // ---------------------------------------------------------------
    @Test
    void unknownRunwayQueriesDoNotCreateTrees() {
        RunwayScheduler sch = new RunwayScheduler();
        sch.add(f("A1", "R1", "09:00", "09:05"));

        assertTrue(sch.conflicts("R9", t("09:00"), t("09:05")).isEmpty());
        assertEquals(t("09:00"), sch.earliestSlot("R9", t("09:00"), 5, t("11:00")));
        assertEquals(-1, sch.earliestSlot("R9", t("11:05"), 5, t("11:00")));
        assertFalse(sch.remove(f("Z1", "R9", "09:00", "09:05")));
        assertFalse(sch.hasRunway("R9"), "a typo like R9 must still be reported as unknown");
        assertEquals(List.of("R1"), sch.runways());
    }

    // ---------------------------------------------------------------
    // Extra: move() = remove -> change -> insert, with rollback on conflict
    // ---------------------------------------------------------------
    @Test
    void moveSucceedsOrRollsBack() {
        airport.registry.FlightHashTable reg = new airport.registry.FlightHashTable();
        RunwayScheduler sch = new RunwayScheduler();
        Flight a = f("A1", "R1", "09:00", "09:05");
        Flight b = f("B1", "R1", "09:10", "09:15");
        reg.insert(a); sch.add(a);
        reg.insert(b); sch.add(b);

        // free slot: moved, tree and registry agree
        assertTrue(sch.move(a, t("09:20"), t("09:25")).isEmpty());
        assertEquals(t("09:20"), a.start);
        assertEquals(List.of("B1", "A1"), ids(sch.tree("R1").inorder()));
        assertTrue(sch.checkConsistency(reg).isEmpty());

        // clashing slot: refused, flight back at 09:20, nothing else changed
        assertEquals(List.of("B1"), ids(sch.move(a, t("09:12"), t("09:17"))));
        assertEquals(t("09:20"), a.start);
        assertEquals(t("09:25"), a.end);
        assertEquals(List.of("B1", "A1"), ids(sch.tree("R1").inorder()));
        assertTrue(sch.checkConsistency(reg).isEmpty());

        // moving onto its own old slot's neighbourhood: overlapping only ITSELF is fine
        assertTrue(sch.move(a, t("09:22"), t("09:27")).isEmpty());
        assertTrue(sch.checkConsistency(reg).isEmpty());

        assertThrows(IllegalArgumentException.class, () -> sch.move(a, t("09:30"), t("09:30")));
        assertThrows(IllegalStateException.class, () -> sch.move(f("Q1", "R1", "10:00", "10:05"), t("10:00"), t("10:05")));
    }

    // ---------------------------------------------------------------
    // Extra: sorted insert must not overflow the stack (iterative code)
    // ---------------------------------------------------------------
    @Test
    void sortedInsertIsAStraightLineWithoutStackOverflow() {
        long[] keys = new long[20_000];
        for (int i = 0; i < keys.length; i++) keys[i] = i * 5L;
        RunwayBST line = RunwayBST.buildTree(keys);
        assertEquals(19_999, line.height());
        assertEquals(20_000, line.inorder().size());
        assertEquals(keys[keys.length - 1], line.predecessor(Long.MAX_VALUE, "").start);
    }
}
