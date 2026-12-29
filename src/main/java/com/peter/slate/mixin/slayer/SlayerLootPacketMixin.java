package com.peter.slate.mixin.slayer;

import com.peter.slate.core.backend.FastSlayerDrops;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe each packet when actually handled, rather than pre-reading an entire bundle. */
@Mixin(ClientPacketListener.class)
public abstract class SlayerLootPacketMixin {
    @Inject(method = "handleSetEntityData", at = @At("TAIL"))
    private void icy$itemData(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
        FastSlayerDrops.entityDataApplied(Minecraft.getInstance(), packet.id());
    }
    @Inject(method = "handleTakeItemEntity", at = @At("HEAD"))
    private void icy$pickup(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (client.isSameThread()) FastSlayerDrops.onGamePacket(client, packet);
    }
    @Inject(method = "handleSystemChat", at = @At("HEAD"))
    private void icy$complete(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (client.isSameThread()) FastSlayerDrops.onGamePacket(client, packet);
    }
}
