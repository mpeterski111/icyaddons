package com.peter.slate.mixin.dungeons;

import com.peter.slate.dungeons.instaclear.InstaClearAlert;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class InstaClearPacketMixin {
    @Inject(method = "handleSetEntityData", at = @At("TAIL"))
    private void icy$keyData(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
        InstaClearAlert.entityUpdated(Minecraft.getInstance(), packet.id());
    }
    @Inject(method = "handleTakeItemEntity", at = @At("HEAD"))
    private void icy$keyPickup(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        InstaClearAlert.entityUpdated(Minecraft.getInstance(), packet.getItemId());
    }
}
