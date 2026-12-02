package airport.bst;

import airport.model.Flight;
import airport.model.FlightStatus;
import airport.model.TimeUtil;
import java.util.ArrayList;
import java.util.List;

/**
 * P2's scratch runner — tests the BST without P1's CSV loader.
 * Every line prints what we GOT and what we EXPECT, so you can check at a glance.
 * Run:  java -cp target/classes:target/test-classes airport.bst.P2Playground
 * Lives in src/test so it is not part of the shipped program.
 */
public class P2Playground {

    /** Quick fake flight: f("A1", "R1", "2026-11-27 09:00", "09:05", 1) */
    static Flight f(String id, String runway, String start, String endHHmm, int prio) {
        long s = TimeUtil.parse(start);
        long e = TimeUtil.parse(start.substring(0, 11) + endHHmm);
        return new Flight(id, "XX", "JFK", "BOS", runway, s, e, prio);
    }

    static long t(String hhmm) { return TimeUtil.parse("2026-11-27 " + hhmm); }

    static int failures = 0;

    static void check(String what, Object got, Object expected) {
        boolean ok = String.valueOf(got).equals(String.valueOf(expected));
        if (!ok) failures++;
        System.out.printf("%-4s %-38s got %-28s expected %s%n", ok ? "OK" : "FAIL", what, got, expected);
    }

    public static void main(String[] args) {
        List<Flight> registry = new ArrayList<>();   // stands in for P1's hash table
        registry.add(f("A100", "R1", "2026-11-27 09:00", "09:05", 2));
        registry.add(f("A101", "R1", "2026-11-27 09:10", "09:15", 1));
        registry.add(f("A102", "R1", "2026-11-27 08:50", "08:55", 3));
        registry.add(f("A103", "R1", "2026-11-27 09:20", "09:25", 2));
        registry.add(f("A104", "R1", "2026-11-27 08:40", "08:45", 1));
        registry.add(f("B200", "R2", "2026-11-27 09:00", "09:05", 2));

        RunwayScheduler sch = new RunwayScheduler();
        for (Flight x : registry) sch.add(x);
        RunwayBST r1 = sch.tree("R1");

        // Tree shape after inserting A100, A101, A102, A103, A104:
        //               A100 (09:00)
        //              /            \
        //      A102 (08:50)      A101 (09:10)
        //        /                      \
        //  A104 (08:40)             A103 (09:20)

        System.out.println("=== Day 1: insert, search, inorder, height ===");
        check("R1 inorder", ids(r1.inorder()), "[A104, A102, A100, A101, A103]");
        check("R1 height", r1.height(), 2);
        check("R1 size", r1.size(), 5);
        check("duplicate insert refused", r1.insert(registry.get(0)), false);
        check("search A103 found", r1.search(t("09:20"), "A103") != null, true);
        check("search missing", r1.search(t("09:30"), "ZZZ") == null, true);

        System.out.println("\n=== Day 2: predecessor, successor, rangeSearch ===");
        check("pred of (09:00,A100) [present]", r1.predecessor(t("09:00"), "A100").id, "A102");
        check("succ of (09:00,A100) [present]", r1.successor(t("09:00"), "A100").id, "A101");
        check("pred of 09:07 [absent]", r1.predecessor(t("09:07"), "").id, "A100");
        check("succ of 09:07 [absent]", r1.successor(t("09:07"), "").id, "A101");
        check("pred below minimum", r1.predecessor(t("08:00"), ""), null);
        check("succ above maximum", r1.successor(t("10:00"), ""), null);
        check("range [08:50, 09:20)", ids(r1.rangeSearch(t("08:50"), t("09:20"))), "[A102, A100, A101]");
        check("range after all flights", ids(r1.rangeSearch(t("10:00"), t("11:00"))), "[]");
        check("range before all flights", ids(r1.rangeSearch(t("07:00"), t("08:00"))), "[]");

        System.out.println("\n=== Day 3: conflicts, earliestSlot ===");
        check("conflict R1 09:03-09:08", ids(sch.conflicts("R1", t("09:03"), t("09:08"))), "[A100]");
        check("boundary R1 09:15-09:20", ids(sch.conflicts("R1", t("09:15"), t("09:20"))), "[]");
        check("overlaps two R1 08:52-09:02", ids(sch.conflicts("R1", t("08:52"), t("09:02"))), "[A102, A100]");
        check("cross-runway R2 09:03-09:08", ids(sch.conflicts("R2", t("09:03"), t("09:08"))), "[B200]");
        check("earliest 5-min slot R1 from 09:00",
                hhmm(sch.earliestSlot("R1", t("09:00"), 5, t("11:00"))), "09:05");
        check("earliest 10-min slot R1 from 09:00",
                hhmm(sch.earliestSlot("R1", t("09:00"), 10, t("11:00"))), "09:25");
        check("no slot before cap", sch.earliestSlot("R1", t("09:00"), 10, t("09:20")), -1);

        System.out.println("\n=== Delete (root with 2 children) + consistency ===");
        Flight root = registry.get(0);               // A100 is the root
        sch.remove(root);
        registry.remove(root);
        check("inorder after deleting root", ids(r1.inorder()), "[A104, A102, A101, A103]");
        check("new root (successor A101)", r1.root.id, "A101");
        check("consistency after delete", sch.checkConsistency(registry), "[]");

        Flight a104 = registry.get(3);               // leaf
        sch.remove(a104);
        registry.remove(a104);
        check("delete leaf A104", ids(r1.inorder()), "[A102, A101, A103]");

        System.out.println("\n=== Consistency catches mistakes ===");
        Flight a103 = registry.get(2);
        a103.status = FlightStatus.CANCELLED;        // cancelled in registry but NOT removed from tree
        check("cancelled but still in tree", sch.checkConsistency(registry).size() > 0, true);
        sch.remove(a103);
        check("after removing it from tree", sch.checkConsistency(registry), "[]");

        System.out.println("\n=== TRACE demo ===");
        airport.cli.Trace.on = true;
        r1.search(t("09:10"), "A101");
        sch.conflicts("R1", t("09:12"), t("09:17"));
        airport.cli.Trace.on = false;

        System.out.println("\n=== Sorted insert (no stack overflow) ===");
        long[] keys = new long[20000];
        for (int i = 0; i < keys.length; i++) keys[i] = i * 5L;
        RunwayBST line = RunwayBST.buildFromKeys(keys);
        check("height of 20,000 sorted keys", line.height(), 19999);

        System.out.println("\n" + (failures == 0 ? "ALL CHECKS PASSED" : failures + " CHECK(S) FAILED"));
    }

    static String hhmm(long m) { return TimeUtil.format(m).substring(11); }

    static String ids(List<Flight> fs) {
        StringBuilder sb = new StringBuilder("[");
        for (Flight x : fs) sb.append(sb.length() > 1 ? ", " : "").append(x.id);
        return sb.append("]").toString();
    }
}
