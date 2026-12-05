package dev.sunlit.bettersunlit.client;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import io.github.chakyl.splendidslimes.entity.SplendidSlime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

@Mod.EventBusSubscriber(modid = SunlitFishVisuals.ID, value = Dist.CLIENT)
public final class SlimeMoodVisuals {
    private static final ResourceLocation INSPECTOR = new ResourceLocation("splendid_slimes", "slime_inspector");
    static final double STATUS_RANGE = 16.0D;
    private static final double STATUS_RANGE_SQ = STATUS_RANGE * STATUS_RANGE;
    private static final double PULSE_RANGE_SQ = 16.0D * 16.0D;
    private static final int INITIAL_SYNC_TICKS = 5;
    private static final int PULSE_TICKS = 24;
    private static final int FULL_BRIGHT = 0x00F000F0;
    private static final int POSITIVE_COLOR = 0x94EFB0;
    private static final int NEGATIVE_COLOR = 0xFFA28D;
    private static final Component PLUS = Component.m_237113_("+");
    private static final Component MINUS = Component.m_237113_("−");
    // Entity equality uses the network ID, which can be reused after the client reloads a slime.
    // Weak keys in MapMaker compare the actual instances and let unloaded entities go.
    private static final Map<LivingEntity, MoodState> MOODS = new MapMaker().weakKeys().makeMap();
    private static ClientLevel currentLevel;
    private static MultiBufferSource.BufferSource buffers;

    private SlimeMoodVisuals() {}

    public enum Mood {
        HAPPY(0),
        NEUTRAL(1),
        SAD(2),
        FURIOUS(3);

        final int textureFrame;

        Mood(int textureFrame) {
            this.textureFrame = textureFrame;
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
        ClientLevel level = mc.f_91073_;
        syncLevel(level);
        var player = mc.f_91074_;
        if (player == null || level == null || mc.f_91066_.f_92063_) return;

        boolean inspecting = isInspector(player.m_21205_()) || isInspector(player.m_21206_());
        if (inspecting) {
            SplendidSlimeScanner.syncNearby(level, player, STATUS_RANGE);
        }
        if (MOODS.isEmpty()) return;

        var camera = event.getCamera();
        float partialTick = event.getPartialTick();
        var pose = event.getPoseStack();
        Font font = mc.f_91062_;
        var iconBuffers = mc.m_91269_().m_110104_();
        var iconType = OverheadEntityIcons.moodRenderType();
        boolean drewIcon = false;
        boolean drewPulse = false;
        for (var entry : MOODS.entrySet()) {
            LivingEntity slime = entry.getKey();
            if (slime.m_9236_() != level || !slime.m_6084_() || slime.m_20145_()) continue;
            double distance = slime.m_20280_(player);
            if (distance > PULSE_RANGE_SQ) continue;

            MoodState state = entry.getValue();
            boolean label = inspecting && distance <= STATUS_RANGE_SQ;
            float age = state.pulseAge(slime.f_19797_, partialTick);
            int direction = state.pulseDirection(slime.f_19797_);
            int alpha = direction == 0 ? 0 : Math.round(255.0F * pulseOpacity(age));
            if (!label && alpha < 4) continue;
            pose.m_85836_();
            try {
                double top = SlimeModelTop.height(slime, mc, partialTick);
                OverheadEntityIcons.position(pose, camera, slime, partialTick, top);
                if (label) {
                    OverheadEntityIcons.drawMood(iconBuffers.m_6299_(iconType), pose.m_85850_(), state.mood.textureFrame);
                    drewIcon = true;
                }
                if (alpha >= 4) {
                    if (buffers == null) buffers = MultiBufferSource.m_109898_(new BufferBuilder(2048));
                    float rise = (label ? 0.38F : 0.04F) + age / PULSE_TICKS * 0.45F;
                    int color = direction > 0 ? POSITIVE_COLOR : NEGATIVE_COLOR;
                    drawPulse(font, pose, direction > 0 ? PLUS : MINUS, rise, (alpha << 24) | color);
                    drewPulse = true;
                }
            } finally {
                pose.m_85849_();
            }
        }
        if (drewIcon) iconBuffers.m_109912_(iconType);
        if (drewPulse) buffers.m_109911_();
    }

    private static void syncFromRender(LivingEntity slime, int happiness, int maximum, Mood mood) {
        MoodState state = MOODS.get(slime);
        if (state == null) {
            state = new MoodState();
            state.observe(happiness, maximum, mood, slime.f_19797_);
            MOODS.put(slime, state);
        } else {
            state.syncMood(mood);
        }
    }

    private static final class SplendidSlimeScanner {
        static void syncNearby(ClientLevel level, Entity player, double range) {
            AABB box = player.m_20191_().m_82400_(range);
            for (SplendidSlime slime : level.m_45976_(SplendidSlime.class, box)) {
                if (!slime.m_6084_() || slime.m_20145_()) continue;
                int happiness = slime.getHappiness();
                Mood mood = Mood.fromHappiness(happiness, SplendidSlime.HAPPY_THRESHOLD,
                        SplendidSlime.UNHAPPY_THRESHOLD, SplendidSlime.FURIOUS_THRESHOLD);
                syncFromRender(slime, happiness, SplendidSlime.MAX_HAPPINESS, mood);
            }
        }
    }

    private static boolean isInspector(ItemStack stack) {
        return !stack.m_41619_() && INSPECTOR.equals(ForgeRegistries.ITEMS.getKey(stack.m_41720_()));
    }

    private static void drawPulse(Font font, PoseStack pose, Component text, float rise, int color) {
        pose.m_85836_();
        try {
            pose.m_85837_(0.0D, rise, 0.0D);
            pose.m_85841_(-0.027F, -0.027F, 0.027F);
            float left = -font.m_92852_(text) / 2.0F;
            font.m_272077_(text, left, -4.0F, color, true, pose.m_85850_().m_252922_(),
                    buffers, Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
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

        void syncMood(Mood nextMood) {
            mood = nextMood;
        }

        Mood currentMood() {
            return mood;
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
