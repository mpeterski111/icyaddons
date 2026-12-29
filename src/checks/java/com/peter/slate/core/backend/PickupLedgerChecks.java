package com.peter.slate.core.backend;

import java.util.concurrent.atomic.AtomicLong;

public final class PickupLedgerChecks {
    public static void main(String[] args) {
        var clock = new AtomicLong(); var ledger = new PickupLedger(clock::get);
        Object blaze = new Object(), spider = new Object();
        check(ledger.pickup(blaze, "DERELICT_ASHE", 149), "confirmed pickup appears early");
        check(amount(ledger, blaze, "DERELICT_ASHE") == 149, "exact pickup amount");
        clock.set(5_000_000_000L);
        ledger.confirm(blaze, "DERELICT_ASHE", 149, false);
        check(amount(ledger, blaze, "DERELICT_ASHE") == 0, "later sack total replaces early amount rather than adding it twice");
        ledger.pickup(blaze, "DERELICT_ASHE", 100); ledger.pickup(blaze, "DERELICT_ASHE", 50);
        ledger.confirm(blaze, "DERELICT_ASHE", 120, false);
        check(amount(ledger, blaze, "DERELICT_ASHE") == 30, "partial and merged reports reconcile by quantity");
        ledger.confirm(blaze, "DERELICT_ASHE", 30, false);
        check(amount(ledger, blaze, "DERELICT_ASHE") == 0, "split report consumes remainder");
        ledger.confirm(blaze, "KELVIN_INVERTER", 1, false);
        check(!ledger.pickup(blaze, "KELVIN_INVERTER", 1), "inventory report before pickup packet is not shown twice");
        ledger.pickup(spider, "TARANTULA_WEB", 64);
        ledger.confirm(blaze, "TARANTULA_WEB", 64, false);
        check(amount(ledger, spider, "TARANTULA_WEB") == 64, "tiers and tracker instances stay separate");
        ledger.confirm(spider, "TARANTULA_WEB", -10, true);
        check(amount(ledger, spider, "TARANTULA_WEB") == 0, "manual correction clears early preview");
        ledger.pickup(blaze, "DERELICT_ASHE", 10);
        clock.addAndGet(30_000_000_000L);
        check(ledger.expire().contains(blaze) && amount(ledger, blaze, "DERELICT_ASHE") == 0, "missing report expires display receipt without writing guessed totals");
        ledger.confirm(blaze, "DERELICT_ASHE", 10, false);
        check(amount(ledger, blaze, "DERELICT_ASHE") == 0, "very late authoritative report cannot double saved data");
        ledger.pickup(blaze, "WOLF_TOOTH", 20); ledger.clear();
        check(ledger.snapshot(blaze).isEmpty(), "world/profile changes clear previews");
        check(!ledger.pickup(blaze, "WOLF_TOOTH", -1) && !ledger.pickup(blaze, "WOLF_TOOTH", 0), "invalid pickup quantities ignored");
        clock.addAndGet(3_000_000_000L);
        check(ledger.pickup(blaze, "DERELICT_ASHE", 10), "old inventory confirmation cannot hide a new pickup indefinitely");
        ledger.pickup(spider, "TARANTULA_WEB", 10); ledger.clear(blaze);
        check(ledger.snapshot(blaze).isEmpty() && amount(ledger, spider, "TARANTULA_WEB") == 10, "reset clears only its tracker previews");
        checkGroundDrops();
        checkGroundTiming();
        System.out.println("Early pickup quantity, reverse packet order, split/batched reports, edits, expiry and reset checks passed.");
    }
    private static void checkGroundTiming() {
        var window = new SlayerDropWindow();
        Object tracker = new Object(), nextTier = new Object();
        var boss = new net.minecraft.world.phys.Vec3(0, 65, 0);
        var secondDemon = new net.minecraft.world.phys.Vec3(12, 65, 0);
        var otherBoss = new net.minecraft.world.phys.Vec3(6, 65, 0);
        window.completed(0);
        check(window.current(0) == null, "quest completion alone cannot attribute other players' ground loot");
        window.watch(tracker, java.util.List.of(boss, secondDemon), java.util.List.of(otherBoss), 0);
        check(window.current(0).accepts(boss, 0, 0), "owned loot is eligible before quest-complete chat");
        window.watch(tracker, java.util.List.of(boss, secondDemon), java.util.List.of(otherBoss), 10_000_000_000L);
        // A sack-bound drop is already on the floor 1.5 seconds before completion chat.
        check(window.current(11_500_000_000L).accepts(boss, 30, 11_500_000_000L), "late chat cannot exclude an already-spawned drop");
        check(window.current(11_500_000_000L).accepts(secondDemon, 30, 11_500_000_000L), "both owned Blaze demon locations are covered");
        check(!window.current(11_500_000_000L).accepts(otherBoss, 0, 11_500_000_000L), "nearby other bosses do not donate their drops");
        check(!window.current(11_500_000_000L).accepts(new net.minecraft.world.phys.Vec3(3, 65, 0), 0, 11_500_000_000L), "ambiguous ownership is excluded per drop");
        check(!window.current(11_500_000_000L).accepts(boss, 500, 11_500_000_000L), "pre-existing ground items are excluded");
        window.completed(11_500_000_000L);
        check(window.current(14_000_000_000L) != null, "completion retains a short delayed-metadata grace period");
        check(window.current(16_500_000_000L) == null, "dead boss ownership cannot persist forever");
        window.watch(nextTier, java.util.List.of(boss), java.util.List.of(), 17_000_000_000L);
        check(window.current(17_000_000_000L).tracker() == nextTier
            && !window.current(17_000_000_000L).accepts(boss, 100, 17_000_000_000L), "quest changes start a fresh item-age boundary");
        window.clear();
        check(window.current(17_000_000_000L) == null, "world reset forgets boss windows");
    }
    private static void checkGroundDrops() {
        var time = new AtomicLong();
        var receipts = new PickupLedger(time::get);
        var ground = new GroundPickupLedger();
        Object tracker = new Object();
        int observed = ground.observe(12, tracker, "DERELICT_ASHE", 100, time.get());
        check(observed == 100 && receipts.pickup(tracker, "DERELICT_ASHE", observed), "ground stack appears immediately");
        check(ground.observe(12, tracker, "DERELICT_ASHE", 100, time.get()) == 0, "repeated ground scans cannot count the same entity twice");
        var partial = ground.consume(12, 60);
        check(partial.amount() == 60 && ground.get(12).amount() == 40, "partial pickup uses the existing ground preview");
        receipts.confirm(tracker, "DERELICT_ASHE", 60, false);
        check(amount(receipts, tracker, "DERELICT_ASHE") == 40, "partial authoritative update replaces only its covered quantity");
        check(ground.observe(12, tracker, "DERELICT_ASHE", 40, time.get()) == 0, "remaining entity stack is not a new drop");
        ground.consume(12, 40); receipts.confirm(tracker, "DERELICT_ASHE", 40, false);
        check(amount(receipts, tracker, "DERELICT_ASHE") == 0 && ground.get(12) == null, "full confirmation leaves no extra profit");
        receipts.pickup(tracker, "TARANTULA_WEB", ground.observe(14, tracker, "TARANTULA_WEB", 20, time.get()));
        var other = ground.consume(14, 20); receipts.retract(other.tracker(), other.item(), other.amount());
        check(amount(receipts, tracker, "TARANTULA_WEB") == 0, "another player taking the item retracts the uncollected preview");
        receipts.confirm(tracker, "WOLF_TOOTH", 16, false);
        check(!receipts.pickup(tracker, "WOLF_TOOTH", ground.observe(16, tracker, "WOLF_TOOTH", 16, time.get())), "confirmation before ground metadata stays deduplicated");
        time.set(10_000_000_000L); ground.expire(time.get());
        check(ground.get(16) == null, "old entity IDs expire");
        ground.observe(16, tracker, "WOLF_TOOTH", 8, time.get()); ground.clear();
        check(ground.get(16) == null, "world/profile reset clears entity coverage");
    }
    private static int amount(PickupLedger ledger, Object tracker, String item) { return ledger.snapshot(tracker).getOrDefault(item, 0); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
