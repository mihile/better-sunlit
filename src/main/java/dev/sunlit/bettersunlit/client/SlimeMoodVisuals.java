package dev.sunlit.bettersunlit.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = SunlitFishVisuals.ID, value = Dist.CLIENT)
public final class SlimeMoodVisuals {
    private static final ResourceLocation INSPECTOR = new ResourceLocation("splendid_slimes", "slime_inspector");
    private static final double STATUS_RANGE_SQ = 12.0D * 12.0D;
    private static final double PULSE_RANGE_SQ = 16.0D * 16.0D;
    private static final int INITIAL_SYNC_TICKS = 5;
    private static final int PULSE_TICKS = 24;
    private static final int FULL_BRIGHT = 0x00F000F0;
    private static final int LABEL_BACKGROUND = 0x55142120;
    private static final int POSITIVE_COLOR = 0x94EFB0;
    private static final int NEGATIVE_COLOR = 0xFFA28D;
    private static final Component PLUS = Component.m_237113_("+");
    private static final Component MINUS = Component.m_237113_("−");
    private static final Map<LivingEntity, MoodState> MOODS = new WeakHashMap<>();
    private static ClientLevel currentLevel;
    private static MultiBufferSource.BufferSource buffers;

    private SlimeMoodVisuals() {}

    public enum Mood {
        HAPPY("happy", 0xADEB9F),
        NEUTRAL("neutral", 0xE2E7E4),
        SAD("sad", 0xFFD598),
        FURIOUS("furious", 0xFFA39D);

        final Component label;
        final int color;

        Mood(String key, int color) {
            this.label = Component.m_237115_("entity.splendid_slimes." + key);
            this.color = color;
        }

        public static Mood fromHappiness(int happiness, int happyThreshold, int unhappyThreshold, int furiousThreshold) {
            // Match the four comparisons in Splendid Slimes' Jade tooltip.
            if (happiness >= happyThreshold) return HAPPY;
            if (happiness <= furiousThreshold) return FURIOUS;
            if (happiness <= unhappyThreshold) return SAD;
            return NEUTRAL;
        }
    }

    public static void observe(LivingEntity slime, int happiness, int maximum, Mood mood) {
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (level == null || slime.m_9236_() != level) return;
        syncLevel(level);
        MOODS.computeIfAbsent(slime, ignored -> new MoodState()).observe(happiness, maximum, mood, slime.f_19797_);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        syncLevel(null);
    }

    private static void syncLevel(ClientLevel level) {
        if (currentLevel == level) return;
        MOODS.clear();
        currentLevel = level;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.m_91087_();
        syncLevel(mc.f_91073_);
        var player = mc.f_91074_;
        if (player == null || MOODS.isEmpty() || mc.f_91066_.f_92063_) return;

        boolean inspecting = isInspector(player.m_21205_()) || isInspector(player.m_21206_());
        var camera = event.getCamera();
        Vec3 cam = camera.m_90583_();
        float partialTick = event.getPartialTick();
        var pose = event.getPoseStack();
        Font font = mc.f_91062_;
        boolean drew = false;
        for (var entry : MOODS.entrySet()) {
            LivingEntity slime = entry.getKey();
            if (!slime.m_6084_() || slime.m_20145_()) continue;
            double distance = slime.m_20280_(player);
            if (distance > PULSE_RANGE_SQ) continue;

            MoodState state = entry.getValue();
            boolean label = inspecting && distance <= STATUS_RANGE_SQ;
            float age = state.pulseAge(slime.f_19797_, partialTick);
            int direction = state.pulseDirection(slime.f_19797_);
            int alpha = direction == 0 ? 0 : Math.round(255.0F * pulseOpacity(age));
            if (!label && alpha < 4) continue;
            if (buffers == null) buffers = MultiBufferSource.m_109898_(new BufferBuilder(2048));

            double x = Mth.m_14139_(partialTick, slime.f_19854_, slime.m_20185_());
            double y = Mth.m_14139_(partialTick, slime.f_19855_, slime.m_20186_());
            double z = Mth.m_14139_(partialTick, slime.f_19856_, slime.m_20189_());
            double head = slime.m_20206_() + (slime.m_8077_() ? 0.65D : 0.25D);

            pose.m_85836_();
            try {
                pose.m_85837_(x - cam.f_82479_, y + head - cam.f_82480_, z - cam.f_82481_);
                if (label) {
                    drawText(font, pose, camera, state.mood.label, 0.0F, 0.019F,
                            0xFF000000 | state.mood.color, LABEL_BACKGROUND);
                }
                if (alpha >= 4) {
                    float progress = age / PULSE_TICKS;
                    float rise = 0.08F + progress * 0.45F;
                    if (label) rise += 0.22F;
                    int color = direction > 0 ? POSITIVE_COLOR : NEGATIVE_COLOR;
                    drawText(font, pose, camera, direction > 0 ? PLUS : MINUS, rise, 0.027F,
                            (alpha << 24) | color, 0);
                }
                drew = true;
            } finally {
                pose.m_85849_();
            }
        }
        if (drew) buffers.m_109911_();
    }

    private static boolean isInspector(ItemStack stack) {
        return !stack.m_41619_() && INSPECTOR.equals(ForgeRegistries.ITEMS.getKey(stack.m_41720_()));
    }

    private static void drawText(Font font, PoseStack pose, Camera camera, Component text, float rise, float scale,
                                 int color, int background) {
        pose.m_85836_();
        try {
            pose.m_85837_(0.0D, rise, 0.0D);
            pose.m_252781_(camera.m_253121_());
            pose.m_85841_(-scale, -scale, scale);
            float left = -font.m_92852_(text) / 2.0F;
            font.m_272077_(text, left, 0.0F, color, true, pose.m_85850_().m_252922_(),
                    buffers, Font.DisplayMode.NORMAL, background, FULL_BRIGHT);
        } finally {
            pose.m_85849_();
        }
    }

    static float pulseOpacity(float age) {
        return Math.max(0.0F, Math.min(1.0F, Math.min(age / 3.0F, (PULSE_TICKS - age) / 8.0F)));
    }

    static final class MoodState {
        private int firstTick = -1;
        private int lastHappiness;
        private int direction;
        private int pulseStart;
        private Mood mood;

        void observe(int happiness, int maximum, Mood nextMood, int tick) {
            mood = nextMood;
            int previous = lastHappiness;
            lastHappiness = happiness;
            if (firstTick == -1) firstTick = tick;
            // The spawn and initial synced happiness can arrive on different ticks.
            if (tick - firstTick < INITIAL_SYNC_TICKS) return;
            // The native tick occasionally repairs an overshoot to max-1. That isn't a loss of mood.
            if (previous > maximum && happiness == maximum - 1) return;
            int next = Integer.compare(clampHappiness(happiness, maximum), clampHappiness(previous, maximum));
            if (next != 0 && (direction != next || tick - pulseStart >= PULSE_TICKS)) {
                direction = next;
                pulseStart = tick;
            }
        }

        int pulseDirection(int tick) {
            return tick - pulseStart < PULSE_TICKS ? direction : 0;
        }

        float pulseAge(int tick, float partialTick) {
            return tick - pulseStart + partialTick;
        }

        private static int clampHappiness(int value, int maximum) {
            return Math.max(0, Math.min(maximum, value));
        }
    }
}
