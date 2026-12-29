package com.peter.slate.mixin.dungeons.throwerlist;

import com.peter.slate.dungeons.throwerlist.ThrowerListIntegration;
import com.peter.slate.core.vendor.stl.ThrowerList;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Equivalent to ivyig's container hooks, with Slate's master switch. */
@Mixin(value = AbstractContainerScreen.class, priority = 2000)
public abstract class ThrowerContainerMixin {
    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void slate$highlightThrower(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (ThrowerListIntegration.enabled()) ThrowerList.INSTANCE.onRenderSlot((AbstractContainerScreen<?>) (Object) this, graphics, slot);
    }
    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V", at = @At("HEAD"), cancellable = true)
    private void slate$confirmThrowerJoin(Slot slot, int slotId, int button, ContainerInput input, CallbackInfo ci) {
        if (ThrowerListIntegration.enabled() && ThrowerList.INSTANCE.onSlotClicked((AbstractContainerScreen<?>) (Object) this, slot, input)) ci.cancel();
    }
}
