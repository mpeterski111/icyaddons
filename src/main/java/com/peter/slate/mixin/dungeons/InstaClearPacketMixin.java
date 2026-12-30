package com.peter.slate.mixin.dungeons;

import com.peter.slate.dungeons.instaclear.InstaClearAlert;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class InstaClearPacketMixin {
    @Inject(method = "handleMapItemData", at = @At("TAIL"))
    private void icy$map(ClientboundMapItemDataPacket packet, CallbackInfo ci) { InstaClearAlert.mapUpdated(Minecraft.getInstance(), packet.mapId()); }
    @Inject(method = "handleSystemChat", at = @At("HEAD"))
    private void icy$start(ClientboundSystemChatPacket packet, CallbackInfo ci) { if (!packet.overlay()) InstaClearAlert.chat(Minecraft.getInstance(), packet.content().getString()); }
}
