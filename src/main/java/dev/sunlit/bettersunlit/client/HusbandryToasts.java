package dev.sunlit.bettersunlit.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;

@Mod.EventBusSubscriber(modid = "sunlit_fish_visuals", value = Dist.CLIENT)
public final class HusbandryToasts {
    private static final long ENTER_MS = 160;
    private static final long HOLD_MS = 1_900;
    private static final long EXIT_MS = 250;
    private static final long LIFETIME_MS = ENTER_MS + HOLD_MS + EXIT_MS;
    private static final long CROSSFADE_MS = 160;
    private static final int MAX_LAYERS = 4;
    private static final int RISE = 8;
    private static final ArrayDeque<Toast> ACTIVE = new ArrayDeque<>(MAX_LAYERS);

    private HusbandryToasts() {}

    public static boolean isHusbandry(Component message) {
        if (message == null) return false;
        if (message.m_214077_() instanceof TranslatableContents text
                && text.m_237508_().startsWith("society.husbandry.")) {
            return true;
        }
        return message.m_7360_().stream().anyMatch(HusbandryToasts::isHusbandry);
    }

    public static void show(NativeVisual visual) {
        long now = Util.m_137550_();
        removeExpired(now);
        if (!ACTIVE.isEmpty()) ACTIVE.getLast().replace(now);
        if (ACTIVE.size() == MAX_LAYERS) ACTIVE.removeFirst();
        ACTIVE.addLast(new Toast(visual, now));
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
        if (mc.f_91066_.f_92063_) return;

        GuiGraphics graphics = event.getGuiGraphics();
        var pose = graphics.m_280168_();
        for (Toast toast : ACTIVE) {
            float alpha = toast.opacity(now);
            // Minecraft's font treats alpha values below 4 as opaque.
            if (alpha <= 0.02F) continue;
            float progress = clamp((now - toast.startedAt) / (float) ENTER_MS);
            float remaining = 1.0F - progress;
            pose.m_85836_();
            try {
                pose.m_252880_(0.0F, RISE * remaining * remaining * remaining, 0.0F);
                toast.visual.draw(graphics, event.getPartialTick(), alpha);
            } finally {
                pose.m_85849_();
            }
        }
    }

    private static void removeExpired(long now) {
        while (!ACTIVE.isEmpty() && ACTIVE.getFirst().expired(now)) {
            ACTIVE.removeFirst();
        }
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    @FunctionalInterface
    public interface NativeVisual {
        void draw(GuiGraphics graphics, float partialTick, float opacity);
    }

    private static final class Toast {
        final NativeVisual visual;
        final long startedAt;
        long replacedAt = Long.MAX_VALUE;
        float replacedOpacity;

        Toast(NativeVisual visual, long startedAt) {
            this.visual = visual;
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
    }
}
