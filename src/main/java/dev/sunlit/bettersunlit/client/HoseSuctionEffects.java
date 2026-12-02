package dev.sunlit.bettersunlit.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = SunlitFishVisuals.ID, value = Dist.CLIENT)
public final class HoseSuctionEffects {
    private static final ResourceLocation WATER_FILL = new ResourceLocation("minecraft", "item.bucket.fill");
    private static final ResourceLocation DROPLET = new ResourceLocation("minecraft", "textures/particle/bubble.png");
    private static final int SOUND_WINDOW = 5;
    private static final int LIFETIME = 13;
    private static final int MAX_BURSTS = 24;
    private static final Map<Long, Long> DRAIN_SOUNDS = new HashMap<>();
    private static final Map<Long, Burst> BURSTS = new HashMap<>();
    private static ClientLevel currentLevel;

    private HoseSuctionEffects() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onWaterSound(PlayLevelSoundEvent.AtPosition event) {
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (level == null || event.getLevel() != level || event.getSource() != SoundSource.BLOCKS
                || event.getSound() == null || event.getOriginalVolume() != 0.3F
                || !WATER_FILL.equals(event.getSound().m_203334_().m_11660_())) return;
        syncLevel(level);
        // Create sends bucket-fill immediately before the shared drain/fill splash packet.
        DRAIN_SOUNDS.put(BlockPos.m_274446_(event.getPosition()).m_121878_(), level.m_46467_());
    }

    public static void onSplash(BlockPos position, FluidStack fluid) {
        if (fluid.getFluid() != Fluids.f_76193_ && fluid.getFluid() != Fluids.f_76192_) return;
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null) return;
        syncLevel(level);
        long key = position.m_121878_();
        long now = level.m_46467_();
        Long drain = DRAIN_SOUNDS.remove(key);
        if (drain == null || now - drain > SOUND_WINDOW || BURSTS.containsKey(key) || BURSTS.size() >= MAX_BURSTS) return;

        var surface = position;
        for (int step = 0; step < 4 && level.m_6425_(surface.m_7494_()).m_205070_(FluidTags.f_13131_); step++) {
            surface = surface.m_7494_();
        }
        var water = level.m_6425_(surface);
        double height = water.m_205070_(FluidTags.f_13131_) ? water.m_76155_(level, surface) : 0.92D;
        BURSTS.put(key, new Burst(position.m_123341_() + 0.5D, surface.m_123342_() + height + 0.025D,
                position.m_123343_() + 0.5D, level.f_46441_.m_188501_() * Math.PI * 2.0D, now));
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        syncLevel(level);
        if (level == null || (DRAIN_SOUNDS.isEmpty() && BURSTS.isEmpty())) return;
        long now = level.m_46467_();
        DRAIN_SOUNDS.values().removeIf(tick -> now - tick > SOUND_WINDOW);
        BURSTS.values().removeIf(burst -> now - burst.started() >= LIFETIME);
    }

    private static void syncLevel(ClientLevel level) {
        if (level == currentLevel) return;
        currentLevel = level;
        DRAIN_SOUNDS.clear();
        BURSTS.clear();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || BURSTS.isEmpty()) return;
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null || level != currentLevel) return;
        ParticleStatus setting = mc.f_91066_.m_231929_().m_231551_();
        int droplets = switch (setting) {
            case ALL -> 6;
            case DECREASED -> 4;
            case MINIMAL -> 2;
        };
        var camera = event.getCamera();
        var view = camera.m_90583_();
        var pose = event.getPoseStack();
        var buffers = mc.m_91269_().m_110104_();
        var type = RenderType.m_110464_(DROPLET);
        var vertices = buffers.m_6299_(type);
        for (var burst : BURSTS.values()) {
            float age = level.m_46467_() - burst.started() + event.getPartialTick();
            for (int i = 0; i < droplets; i++) {
                float progress = (age - i % 3) / (LIFETIME - 2);
                if (progress < 0.0F || progress >= 1.0F) continue;
                double angle = burst.angle() + i * 2.39996D + 0.70D * progress;
                double startRadius = 0.37D + (i % 3) * 0.10D;
                double radius = 0.065D + startRadius * (1.0D - progress);
                double height = 0.03D + 0.32D * progress * progress;
                float halfSize = 0.062F - 0.016F * progress;
                int alpha = (int) (238F * Math.min(1.0F, (1.0F - progress) * 3.2F));

                pose.m_85836_();
                try {
                    pose.m_85837_(burst.x() + Math.cos(angle) * radius - view.f_82479_,
                            burst.y() + height - view.f_82480_, burst.z() + Math.sin(angle) * radius - view.f_82481_);
                    pose.m_252781_(camera.m_253121_());
                    var entry = pose.m_85850_();
                    var matrix = entry.m_252922_();
                    var normal = entry.m_252943_();
                    float tall = halfSize * (1.0F + 0.60F * progress);
                    int color = i % 3 == 0 ? 0xFFFFFF : 0xC5ECFA;
                    vertex(vertices, matrix, normal, -halfSize, -tall, 1.0F, 1.0F, color, alpha);
                    vertex(vertices, matrix, normal, -halfSize, tall, 1.0F, 0.0F, color, alpha);
                    vertex(vertices, matrix, normal, halfSize, tall, 0.0F, 0.0F, color, alpha);
                    vertex(vertices, matrix, normal, halfSize, -tall, 0.0F, 1.0F, color, alpha);
                } finally {
                    pose.m_85849_();
                }
            }
        }
        buffers.m_109912_(type);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f pose, Matrix3f normal, float x, float y,
                               float u, float v, int color, int alpha) {
        vertices.m_252986_(pose, x, y, 0.0F)
                .m_6122_((color >>> 16) & 255, (color >>> 8) & 255, color & 255, alpha)
                .m_7421_(u, v).m_86008_(OverlayTexture.f_118083_).m_85969_(0x00F000F0)
                .m_252939_(normal, 0.0F, 1.0F, 0.0F).m_5752_();
    }

    private record Burst(double x, double y, double z, double angle, long started) {}
}
