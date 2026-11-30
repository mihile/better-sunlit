package dev.sunlit.bettersunlit.client;

import dev.latvian.mods.kubejs.client.painter.Painter;
import dev.latvian.mods.kubejs.client.painter.PainterObjectStorage;
import dev.latvian.mods.kubejs.client.painter.screen.PaintScreenEventJS;
import dev.latvian.mods.kubejs.client.painter.screen.ScreenPainterObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.FormattedCharSequence;

public final class PainterHusbandryVisual implements HusbandryToasts.NativeVisual {
    private final Painter painter;
    private final ScreenPainterObject foreground;
    private final ScreenPainterObject shadow;

    public PainterHusbandryVisual(Painter painter, CompoundTag message, CompoundTag shadowMessage) {
        this.painter = painter;
        // Use the native Painter loader in isolated storage so a later network packet cannot
        // change this message during a crossfade.
        var storage = new PainterObjectStorage(painter);
        var elements = new CompoundTag();
        elements.m_128365_("foreground", message);
        if ("text".equals(shadowMessage.m_128461_("type")) && shadowMessage.m_128441_("text")) {
            elements.m_128365_("shadow", shadowMessage);
        }
        storage.handle(elements);
        foreground = (ScreenPainterObject) storage.getObject("foreground");
        shadow = (ScreenPainterObject) storage.getObject("shadow");
    }

    @Override
    public void draw(GuiGraphics graphics, float partialTick, float opacity) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91080_ != null) return;
        var event = new PaintScreenEventJS(mc, graphics, painter, partialTick) {
            @Override
            public void rawText(FormattedCharSequence text, int x, int y, int color, boolean shadow) {
                int originalAlpha = color >>> 24;
                if (originalAlpha < 4) originalAlpha = 255;
                int alpha = Math.round(originalAlpha * opacity);
                if (alpha >= 4) super.rawText(text, x, y, (alpha << 24) | (color & 0xFFFFFF), shadow);
            }
        };
        draw(shadow, event);
        draw(foreground, event);
    }

    private static void draw(ScreenPainterObject text, PaintScreenEventJS event) {
        if (text != null && text.draw.ingame() && text.visible.getBoolean(event)) {
            text.preDraw(event);
            text.draw(event);
        }
    }
}
