package com.peter.slate.slayer.bossesp;

import com.google.gson.Gson;
import com.peter.slate.slayer.common.BlazeAttunement;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class BlazeTargetChecks {
    public static void main(String[] args) {
        var mine = body(1, 0, "blaze");
        var other = body(2, 2, "blaze");
        var ownLabels = labels(1, 0, "Inferno Demonlord", "Peter", "SPIRIT ♨8 04:15");
        var foreignLabels = labels(2, 2, "Inferno Demonlord", "Other", "AURIC ♨8 04:15");
        var all = new ArrayList<>(ownLabels); all.addAll(foreignLabels);
        var scanned = BlazeTargets.scan(List.of(mine, other), all);
        var selected = BlazeTargets.select(scanned, "peter", true);
        check(selected.size() == 1 && selected.getFirst().body() == 1
            && selected.getFirst().shield() == BlazeAttunement.SPIRIT, "nearby foreign shield never controls own boss");
        check(BlazeTargets.select(scanned, "nobody", true).isEmpty(), "other person's boss");
        check(BlazeTargets.select(scanned, "peter", false).size() == 2, "ownership option off");
        check(BlazeTargets.select(BlazeTargets.scan(List.of(mine), ownLabels.stream()
            .filter(line -> line.id() != 102).toList()), "Peter", true).isEmpty(), "unknown ownership");
        var conflict = new ArrayList<>(ownLabels);
        conflict.add(label(999, 0, 2.9, "SomeoneElse's SLAYER BOSS"));
        check(BlazeTargets.select(BlazeTargets.scan(List.of(mine), conflict), "Peter", true).isEmpty(), "conflicting owners");
        conflict = new ArrayList<>(ownLabels);
        conflict.add(label(999, 0, 3.2, "AURIC ♨8 04:15"));
        check(BlazeTargets.select(BlazeTargets.scan(List.of(mine), conflict), "Peter", true).isEmpty(), "conflicting shields");
        check(BlazeTargets.scan(List.of(), all).isEmpty(), "removed bodies");
        check(BlazeTargets.scan(List.of(mine, body(3, .03, "blaze")), ownLabels).isEmpty(), "overlapping bodies are ambiguous");

        var bodies = List.of(mine, body(3, 3, "wither_skeleton"), body(4, 6, "zombified_piglin"));
        var split = new ArrayList<>(labels(1, 0, "Inferno Demonlord", "Peter", "IMMUNE 04:11"));
        split.addAll(labels(3, 3, "ⓆⓊⒶⓏⒾⒾ", "Peter", "SPIRIT ♨8 04:11"));
        split.addAll(labels(4, 6, "ⓉⓎⓅⒽⓄⒺⓊⓈ", "Peter", "IMMUNE 04:11"));
        selected = BlazeTargets.select(BlazeTargets.scan(bodies, split), "Peter", true);
        check(selected.size() == 1 && selected.getFirst().body() == 3, "Quazii vulnerable");
        split.set(split.indexOf(split.stream().filter(line -> line.id() == 303).findFirst().orElseThrow()),
            label(303, 3, 3.2, "IMMUNE 04:10"));
        split.set(split.indexOf(split.stream().filter(line -> line.id() == 403).findFirst().orElseThrow()),
            label(403, 6, 3.2, "AURIC ♨8 04:10"));
        selected = BlazeTargets.select(BlazeTargets.scan(bodies, split), "Peter", true);
        check(selected.size() == 1 && selected.getFirst().body() == 4 && selected.getFirst().shield() == BlazeAttunement.AURIC,
            "target changes with the server's immunity status");
        split.add(label(999, 6, 3.2, "CRYSTAL ♨8 04:10"));
        check(BlazeTargets.select(BlazeTargets.scan(bodies, split), "Peter", true).isEmpty(), "unresolved split never falls back to the root");
        split.removeLast();
        split.removeIf(line -> line.id() == 303);
        check(BlazeTargets.select(BlazeTargets.scan(bodies, split), "Peter", true).size() == 1, "known vulnerable demon alongside unknown one");
        split.add(label(303, 3, 3.2, "SPIRIT ♨8 04:10"));
        check(BlazeTargets.select(BlazeTargets.scan(bodies, split), "Peter", true).isEmpty(), "two vulnerable demons are ambiguous");

        check(BlazeAttunement.clock("§e§lAURIC §r♨8 04:15") == BlazeAttunement.AURIC, "formatted shield");
        check(BlazeAttunement.clock("Restless Spirit") == null, "ordinary name is not a shield");
        check(BlazeAttunement.fromText("Attuned: ASHEN") == BlazeAttunement.ASHEN, "server subtitle");
        check(BlazeAttunement.fromText("ASHEN SPIRIT") == null, "ambiguous subtitle");
        check(BlazeAttunement.fromText("IMMUNE 04:11") == null, "immunity is not an attunement confirmation");
        check(BlazeAttunement.family("STARRED_HEARTMAW_DAGGER") == 1
            && BlazeAttunement.family("HEARTFIRE_DAGGER") == 0 && BlazeAttunement.family("HYPERION") == -1, "dagger IDs");
        check(BlazeAttunement.ASHEN.other() == BlazeAttunement.AURIC && BlazeAttunement.SPIRIT.other() == BlazeAttunement.CRYSTAL,
            "Noamm dagger pairs");
        var config = new Gson().fromJson("{\"daggerSwapDelay\":900}", BossEspConfig.class); config.normalize();
        check(config.daggerSwapDelay == 300 && config.daggerOnlyYourBoss && !config.autoBlazeDaggers && config.blazeAttunements, "settings defaults and delay bounds");
        System.out.println("Blaze ownership, shield association, demon switching, ambiguity and dagger checks passed.");
    }

    private static BlazeTargets.Body body(int id, double x, String type) {
        return new BlazeTargets.Body(new BossAssociation.Body(id, new AABB(x - .3, 0, -.3, x + .3, 2, .3)), type);
    }
    private static List<BlazeTargets.Label> labels(int body, double x, String name, String owner, String shield) {
        return List.of(label(body * 100 + 1, x, 2.5, name), label(body * 100 + 2, x, 2.9, owner + "'s SLAYER BOSS"),
            label(body * 100 + 3, x, 3.2, shield));
    }
    private static BlazeTargets.Label label(int id, double x, double y, String name) {
        return new BlazeTargets.Label(id, new Vec3(x, y, 0), Component.literal(name));
    }
    private static void check(boolean value, String name) { if (!value) throw new AssertionError(name); }
}
