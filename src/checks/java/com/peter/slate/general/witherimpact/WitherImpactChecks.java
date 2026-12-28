package com.peter.slate.general.witherimpact;

import com.google.gson.Gson;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.concurrent.atomic.AtomicLong;

public final class WitherImpactChecks {
    public static void main(String[] args) throws Exception {
        var clock = new AtomicLong();
        var state = new WitherImpactState(clock::get);
        check(!state.seen() && !state.confirm(), "no shield is assumed before confirmation");
        state.attempt();
        check(!state.seen(), "input alone does not start the healing cooldown");
        clock.set(100_000_000L);
        check(state.confirm() && state.remainingMillis() == 5000, "shield cue starts five seconds");
        state.attempt();
        clock.addAndGet(50_000_000L);
        check(!state.confirm() && state.remainingMillis() == 4950, "duplicate cue does not restart cooldown");
        clock.set(1_100_000_000L);
        state.attempt();
        check(state.remainingMillis() == 4000, "teleport input during cooldown does not reset it");
        state.reject();
        check(!state.confirm() && state.remainingMillis() == 4000, "rejected use cannot start a shield");
        clock.set(5_099_999_999L);
        check(state.remainingMillis() == 1, "round up until the shield is ready");
        clock.incrementAndGet();
        check(state.remainingMillis() == 0 && state.seen(), "ready at five seconds");
        state.attempt();
        clock.addAndGet(1_000_000_001L);
        check(!state.confirm() && state.remainingMillis() == 0, "late unrelated sound ignored");
        state.clear();
        check(!state.seen() && !state.confirm(), "disconnect or world change resets detection");
        check(WitherImpactState.text(3201, true, false).equals("Wither Impact: 3.3s"), "decimal seconds round up");
        check(WitherImpactState.text(3201, false, true).equals("3201ms"), "millisecond display");
        check(WitherImpactState.text(0, false, false).equals("Ready"), "ready text");
        String cue = "minecraft:entity.zombie_villager.cure";
        check(WitherImpactDisplay.shieldSound(cue, .6984127f, 1f, 0), "original shield activation signature");
        check(!WitherImpactDisplay.shieldSound(cue, 1, 1, 0), "other cure pitches ignored");
        check(!WitherImpactDisplay.shieldSound(cue, .6984127f, 1, 100), "distant shields ignored");
        check(!WitherImpactDisplay.shieldSound(cue, .6984127f, .5f, 0), "different cue volume ignored");
        check(!WitherImpactDisplay.shieldSound(cue, Float.NaN, 1, 0), "invalid sound ignored");
        var tag = blade("HYPERION", "IMPLOSION_SCROLL", "SHADOW_WARP_SCROLL", "WITHER_SHIELD_SCROLL");
        check(WitherImpactDisplay.item(tag), "all three scrolls enable Wither Impact");
        var nested = new CompoundTag(); nested.put("ExtraAttributes", tag);
        check(WitherImpactDisplay.item(nested), "legacy extra attributes supported");
        for (String id : new String[]{"HYPERION", "SCYLLA", "ASTRAEA", "VALKYRIE"})
            check(WitherImpactDisplay.item(blade(id, "ULTIMATE_WITHER_SCROLL")), "combined scroll on " + id);
        check(!WitherImpactDisplay.item(blade("HYPERION", "IMPLOSION_SCROLL", "SHADOW_WARP_SCROLL")), "unshielded blade ignored");
        check(!WitherImpactDisplay.item(blade("ASPECT_OF_THE_VOID", "ULTIMATE_WITHER_SCROLL")), "other teleports ignored");
        check(!WitherImpactDisplay.item(null), "missing item data ignored");
        var config = new Gson().fromJson("{\"x\":-3,\"y\":-4,\"scale\":99,\"readyColor\":-1}", WitherImpactConfig.class);
        config.normalize();
        check(config.x == 0 && config.y == 0 && config.scale == 4 && config.readyColor == 0xFFFFFF, "config normalization");
        config.scale = Float.NaN; config.normalize();
        check(config.scale == 1.2f, "invalid size restored");
        config.x = config.y = Integer.MAX_VALUE; config.scale = 4;
        var box = WitherImpactDisplay.layout(80, 30, 180, 9, config);
        check(box.x() >= 0 && box.y() >= 0 && box.x() + box.width() <= 80 && box.y() + box.height() <= 30, "resized display remains on screen");
        check(WitherImpactDisplay.layout(0, 0, 180, 9, config).scale() == 0, "empty viewport ignored");
        wired("com/peter/slate/core/bootstrap/SlateClient", "register");
        wired("com/peter/slate/core/ui/settings/SlateGuiAdapter", "module");
        wired("com/peter/slate/mixin/general/autoclicker/AutoclickerHudMixin", "render");
        wired("com/peter/slate/mixin/general/etherwarp/EtherwarpUseMixin", "onUse");
        wired("com/peter/slate/mixin/f7/DungeonTimingPacketMixin", "onGamePacket");
        wired("com/peter/slate/core/ui/screens/SlateHudScreen", "draw");
        System.out.println("Wither Impact confirmation, cooldown, item, sound, layout and integration checks passed.");
    }
    private static CompoundTag blade(String id, String... scrolls) {
        var tag = new CompoundTag(); tag.putString("id", id); var list = new ListTag();
        for (String scroll : scrolls) list.add(StringTag.valueOf(scroll));
        tag.put("ability_scroll", list); return tag;
    }
    private static void wired(String caller, String method) throws Exception {
        try (var stream = WitherImpactChecks.class.getClassLoader().getResourceAsStream(caller + ".class")) {
            var model = ClassFile.of().parse(stream.readAllBytes());
            check(model.methods().stream().flatMap(m -> m.code().stream()).flatMap(c -> c.elementStream())
                .anyMatch(e -> e instanceof InvokeInstruction call && call.owner().asInternalName().equals("com/peter/slate/general/witherimpact/WitherImpactDisplay")
                    && call.name().equalsString(method)), caller + " calls WitherImpactDisplay." + method);
        }
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
