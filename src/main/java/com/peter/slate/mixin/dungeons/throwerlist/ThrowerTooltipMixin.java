package com.peter.slate.mixin.dungeons.throwerlist;

import com.peter.slate.dungeons.throwerlist.ThrowerListIntegration;
import com.peter.slate.core.vendor.stl.ThrowerList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

/** Equivalent to ivyig's tooltip hook, with Slate's master switch. */
@Mixin(Screen.class)
public abstract class ThrowerTooltipMixin {
    @Inject(method = "getTooltipFromItem", at = @At("RETURN"), cancellable = true)
    private static void slate$showThrowerReason(Minecraft client, ItemStack item, CallbackInfoReturnable<List<Component>> ci) {
        var original = ci.getReturnValue();
        if (ThrowerListIntegration.enabled() && original != null && !original.isEmpty())
            ci.setReturnValue(ThrowerList.INSTANCE.processTooltipLines(item, original));
    }
}
