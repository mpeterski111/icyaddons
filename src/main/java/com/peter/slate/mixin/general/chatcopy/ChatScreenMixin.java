package com.peter.slate.mixin.general.chatcopy;

import com.peter.slate.core.compat.MinecraftGuiAccess;
import net.minecraft.client.Minecraft;
import com.peter.slate.general.chat.ChatConfig;
import com.peter.slate.general.chat.ChatCursorState;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = ChatScreen.class, priority = 1500)
public class ChatScreenMixin {
    @Shadow protected EditBox input;

    @Inject(method = "init", at = @At("TAIL"))
    private void slate$trackChatInput(CallbackInfo ci) {
        ChatCursorState.trackInput(input);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void slate$trackRenderedChatInput(net.minecraft.client.gui.GuiGraphicsExtractor graphics,
                                                  int mouseX, int mouseY, float delta, CallbackInfo ci) {
        // Other chat mods can replace the EditBox after init has returned.
        ChatCursorState.trackInput(input);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void slate$copyChatMessage(MouseButtonEvent event, boolean doubleClick,
                                            CallbackInfoReturnable<Boolean> cir) {
        Minecraft client = Minecraft.getInstance();
        ChatConfig config = ChatConfig.get();
        if (!config.enabled || !config.shiftClickCopy) return;
        if (!com.peter.slate.general.chat.ChatCopy.gesture(com.peter.slate.core.compat.MinecraftVersionCompat.portableMouseButton(event.button()), client.hasShiftDown())) return;

        ChatComponent chat = MinecraftGuiAccess.chat(client);
        ChatComponentAccessor access = (ChatComponentAccessor) chat;
        List<GuiMessage.Line> lines = access.slate$getTrimmedMessages();
        int lineIndex = com.peter.slate.general.chat.ChatCopy.lineIndex(event.x(), event.y(), client.getWindow().getGuiScaledHeight(),
            access.slate$getScale(), access.slate$getWidth(), access.slate$getLineHeight(), chat.getLinesPerPage(), access.slate$getChatScrollbarPos(), lines.size());
        if (lineIndex < 0) return;

        String text = lines.get(lineIndex).parent().content().getString();
        client.keyboardHandler.setClipboard(text);
        MinecraftGuiAccess.showOverlay(client, Component.literal("Copied chat message"));
        cir.setReturnValue(true);
    }
}
