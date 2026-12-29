package com.peter.slate.slayer.bossesp;

import com.peter.slate.slayer.common.BlazeAttunement;
import com.peter.slate.slayer.common.SlayerBossNames;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Associates each shield/owner with its own boss nameplate, never a six-block neighbourhood. */
final class BlazeTargets {
    enum Kind {
        BOSS("Inferno Demonlord", "blaze"), QUAZII("Quazii", "wither_skeleton"), TYPHOEUS("Typhoeus", "zombified_piglin");
        final String type;
        final Pattern name;
        Kind(String name, String type) {
            this.type = type;
            this.name = Pattern.compile("\\b" + Pattern.quote(name.toUpperCase(Locale.ROOT)) + "\\b");
        }
    }
    record Body(BossAssociation.Body shape, String type) { }
    record Label(int id, Vec3 position, Component name) { }
    record Bound(Body body, Label label, Kind kind) { }
    record Target(int body, int label, Kind kind, String owner, BlazeAttunement shield, boolean conflict) { }
    private BlazeTargets() { }

    static Kind kind(Component name) {
        String text = Normalizer.normalize(SlayerBossNames.plain(name), Normalizer.Form.NFKC).toUpperCase(Locale.ROOT);
        for (Kind kind : Kind.values()) if (kind.name.matcher(text).find()) return kind;
        return null;
    }

    static List<Target> scan(List<Body> bodies, List<Label> labels) {
        var bindings = new LinkedHashMap<Integer, Bound>();
        for (Label label : labels) {
            Kind kind = kind(label.name);
            if (kind == null) continue;
            var candidates = bodies.stream().filter(body -> body.type.equals(kind.type)).toList();
            int id = candidates.stream().anyMatch(body -> body.shape.id() == label.id) ? label.id
                : BossAssociation.body(label.position, candidates.stream().map(Body::shape).toList());
            Body body = candidates.stream().filter(candidate -> candidate.shape.id() == id).findFirst().orElse(null);
            if (body == null) continue;
            Bound previous = bindings.get(id);
            if (previous == null || previous.label.id == id) bindings.put(id, new Bound(body, label, kind));
        }
        var names = bindings.values().stream().map(Bound::label).toList();
        var result = new ArrayList<Target>();
        for (Bound bound : bindings.values()) {
            String owner = null;
            BlazeAttunement shield = null;
            boolean ownerConflict = false, shieldConflict = false;
            for (Label line : labels) {
                String candidate = SlayerBossNames.owner(line.name);
                BlazeAttunement mode = BlazeAttunement.clock(SlayerBossNames.plain(line.name));
                if ((candidate == null && mode == null) || nearest(line.position, names) != bound.label.id) continue;
                if (candidate != null) {
                    if (owner != null && !owner.equalsIgnoreCase(candidate)) ownerConflict = true;
                    owner = candidate;
                }
                if (mode != null) {
                    if (shield != null && shield != mode) shieldConflict = true;
                    shield = mode;
                }
            }
            result.add(new Target(bound.body.shape.id(), bound.label.id, bound.kind,
                ownerConflict ? null : owner, shield, ownerConflict || shieldConflict));
        }
        return List.copyOf(result);
    }

    private static int nearest(Vec3 point, List<Label> labels) {
        double best = Double.POSITIVE_INFINITY, second = Double.POSITIVE_INFINITY;
        int id = -1;
        for (Label label : labels) {
            double dx = point.x - label.position.x, dz = point.z - label.position.z, dy = point.y - label.position.y;
            if (!Double.isFinite(dx + dy + dz) || dx * dx + dz * dz > .75 * .75 || Math.abs(dy) > 2.5) continue;
            double score = dx * dx + dz * dz + dy * dy;
            if (score < best) { second = best; best = score; id = label.id; }
            else if (score < second) second = score;
        }
        return second - best > .04 ? id : -1;
    }

    static List<Target> select(List<Target> targets, String player, boolean onlyYourBoss) {
        var groups = new LinkedHashMap<String, List<Target>>();
        for (Target target : targets) {
            if (onlyYourBoss && (target.owner == null || player == null || !target.owner.equalsIgnoreCase(player))) continue;
            String group = target.owner == null ? "#" + target.body : target.owner.toLowerCase(Locale.ROOT);
            groups.computeIfAbsent(group, ignored -> new ArrayList<>()).add(target);
        }
        var result = new ArrayList<Target>();
        for (var group : groups.values()) {
            boolean split = group.stream().anyMatch(target -> target.kind != Kind.BOSS);
            var available = group.stream().filter(target -> split ? target.kind != Kind.BOSS : target.kind == Kind.BOSS)
                .filter(target -> !target.conflict && target.shield != BlazeAttunement.IMMUNE && (!split || target.shield != null)).toList();
            if (available.size() == 1) result.add(available.getFirst());
        }
        return List.copyOf(result);
    }
}
