package com.minephone.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.minephone.client.Hd;
import com.minephone.skills.client.ChatSkin;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import java.util.List;

/** Chat dessiné par ChatSkin ; la coupure des lignes et les liens cliquables suivent sa police et sa position. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    @Shadow private int chatScrollbarPos;
    @Shadow private boolean newMessageSinceScroll;

    @Shadow public abstract int getLinesPerPage();

    @Shadow public abstract double getScale();

    @Shadow public abstract int getWidth();

    @Shadow protected abstract int getLineHeight();

    @Shadow protected abstract boolean isChatFocused();

    /** Chat visible (les autres mods ont pu le cacher avant) : on le dessine, et Minecraft croit la liste vide. */
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/List;size()I", ordinal = 0), require = 0)
    private int multimedia$draw(int size, GuiGraphics g, int tick, int mx, int my) {
        if (size > 0) ChatSkin.render(g, trimmedMessages, chatScrollbarPos, getLinesPerPage(), getLineHeight(), (float) getScale(), getWidth(), isChatFocused(), newMessageSinceScroll, tick);
        return 0;
    }

    @ModifyExpressionValue(method = {"addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V", "getClickedComponentStyleAt", "getTagIconLeft"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;font:Lnet/minecraft/client/gui/Font;"), require = 0)
    private Font multimedia$font(Font f) {
        return Hd.smooth();
    }

    @ModifyReturnValue(method = "getLineHeight", at = @At("RETURN"), require = 0)
    private int multimedia$lineHeight(int h) {
        return h + ChatSkin.LEADING;
    }

    @ModifyConstant(method = "screenToChatX", constant = @Constant(doubleValue = 4), require = 0)
    private double multimedia$clickX(double v) {
        return v + ChatSkin.INDENT;
    }

    @ModifyConstant(method = "screenToChatY", constant = @Constant(doubleValue = 40), require = 0)
    private double multimedia$clickY(double v) {
        return ChatSkin.bottom();
    }

    /** Infobulle à gauche : seulement pour un message modifié par le serveur, le seul marqué dans la bulle. */
    @ModifyReturnValue(method = "getMessageTagAt", at = @At("RETURN"), require = 0)
    private GuiMessageTag multimedia$tag(GuiMessageTag t) {
        return t != null && t.icon() != null ? t : null;
    }
}
