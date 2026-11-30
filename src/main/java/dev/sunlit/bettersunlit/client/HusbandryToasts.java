package dev.sunlit.bettersunlit.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.List;

@Mod.EventBusSubscriber(modid = "sunlit_fish_visuals", value = Dist.CLIENT)
public final class HusbandryToasts {
    private static final long ENTER_MS = 160;
    private static final long HOLD_MS = 1_900;
    private static final long EXIT_MS = 250;
    private static final long LIFETIME_MS = ENTER_MS + HOLD_MS + EXIT_MS;
    private static final long CROSSFADE_MS = 160;
    private static final int MAX_LAYERS = 4;
    private static final int RISE = 8;
    private static final int LINE_HEIGHT = 10;
    private static final int PADDING_X = 7;
    private static final int PADDING_Y = 4;
    private static final ArrayDeque<Toast> ACTIVE = new ArrayDeque<>(MAX_LAYERS);

    private HusbandryToasts() {}

    public static boolean show(Component message, int color) {
        if (!isHusbandry(message)) return false;
        long now = Util.m_137550_();
        removeExpired(now);
        if (!ACTIVE.isEmpty()) ACTIVE.getLast().replace(now);
        if (ACTIVE.size() == MAX_LAYERS) ACTIVE.removeFirst();
        ACTIVE.addLast(new Toast(message.m_6881_(), color, now));
        return true;
    }

    private static boolean isHusbandry(Component message) {
        if (message == null) return false;
        if (message.m_214077_() instanceof TranslatableContents text) {
            return text.m_237508_().startsWith("society.husbandry.");
        }
        return message.m_7360_().stream().anyMatch(HusbandryToasts::isHusbandry);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ == null) {
            ACTIVE.clear();
            return;
        }
        long now = Util.m_137550_();
        removeExpired(now);
        if (ACTIVE.isEmpty() || mc.f_91066_.f_92062_) return;

        GuiGraphics graphics = event.getGuiGraphics();
        int screenWidth = graphics.m_280182_();
        int screenHeight = graphics.m_280206_();
        int wrapWidth = Math.max(1, Math.min(220, screenWidth - 2 * PADDING_X - 16));
        Font font = mc.f_91062_;
        int bottom = screenHeight - Math.min(80, screenHeight / 3);
        for (Toast toast : ACTIVE) {
            float alpha = toast.opacity(now);
            if (alpha <= 0.02F) continue;
            toast.layout(font, wrapWidth);
            float entrance = easeOut((now - toast.startedAt) / (float) ENTER_MS);
            int top = Math.max(8, bottom - toast.height()) + Math.round((1.0F - entrance) * RISE);
            draw(graphics, font, toast, screenWidth / 2, top, alpha);
        }
    }

    private static void removeExpired(long now) {
        while (!ACTIVE.isEmpty() && ACTIVE.getFirst().expired(now)) {
            ACTIVE.removeFirst();
        }
    }

    private static float easeOut(float progress) {
        float remaining = 1.0F - clamp(progress);
        return 1.0F - remaining * remaining * remaining;
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static void draw(GuiGraphics g, Font font, Toast toast, int center, int top, float alpha) {
        int width = toast.textWidth + 2 * PADDING_X;
        int left = center - width / 2;
        int right = left + width;
        int bottom = top + toast.height();
        g.m_280509_(left + 1, top + 2, right + 1, bottom + 2, withAlpha(0x58000000, alpha));
        g.m_280509_(left, top, right, bottom, withAlpha(0x92636B54, alpha));
        g.m_280509_(left + 1, top + 1, right - 1, bottom - 1, withAlpha(0xDF171A13, alpha));
        int y = top + PADDING_Y;
        int color = withAlpha(0xFF000000 | toast.color, alpha);
        for (FormattedCharSequence line : toast.lines) {
            g.m_280649_(font, line, center - font.m_92724_(line) / 2, y, color, true);
            y += LINE_HEIGHT;
        }
    }

    private static int withAlpha(int argb, float opacity) {
        return (argb & 0xFFFFFF) | (Math.round((argb >>> 24) * opacity) << 24);
    }

    private static final class Toast {
        final Component message;
        final int color;
        final long startedAt;
        long replacedAt = Long.MAX_VALUE;
        float replacedOpacity;
        int wrapWidth;
        int textWidth;
        List<FormattedCharSequence> lines;

        Toast(Component message, int color, long startedAt) {
            this.message = message;
            this.color = color & 0xFFFFFF;
            this.startedAt = startedAt;
        }

        void replace(long now) {
            replacedOpacity = opacity(now);
            replacedAt = now;
        }

        boolean expired(long now) {
            return now - startedAt >= LIFETIME_MS
                    || (now >= replacedAt && now - replacedAt >= CROSSFADE_MS);
        }

        float opacity(long now) {
            long age = now - startedAt;
            float alpha = Math.min(clamp(age / (float) ENTER_MS), clamp((LIFETIME_MS - age) / (float) EXIT_MS));
            if (now >= replacedAt) {
                alpha = Math.min(alpha, replacedOpacity * clamp(1.0F - (now - replacedAt) / (float) CROSSFADE_MS));
            }
            return alpha;
        }

        void layout(Font font, int width) {
            if (lines != null && wrapWidth == width) return;
            wrapWidth = width;
            lines = font.m_92923_(message, width);
            textWidth = lines.stream().mapToInt(font::m_92724_).max().orElse(0);
        }

        int height() {
            return 2 * PADDING_Y + LINE_HEIGHT * Math.max(1, lines.size());
        }
    }
}
