package dev.sunlit.bettersunlit.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.fluids.hosePulley.HosePulleyBlockEntity;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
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
    private static final ResourceLocation WHITE = new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final int SOUND_WINDOW = 5;
    private static final int MAX_SPLASH_DISTANCE = 10;
    private static final int FADE_START = 7;
    private static final int LIFETIME = 13;
    private static final int MAX_FLOWS = 24;
    private static final Map<Long, Long> DRAIN_SOUNDS = new HashMap<>();
    private static final Map<Long, Flow> FLOWS = new HashMap<>();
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
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (level == null) return;
        syncLevel(level);
        long key = position.m_121878_();
        long now = level.m_46467_();
        Long drain = DRAIN_SOUNDS.remove(key);
        if (drain == null || now - drain > SOUND_WINDOW) return;

        BlockEntity hose = CreateIntake.findHose(level, position);
        if (hose == null) return;
        long hoseKey = hose.m_58899_().m_121878_();
        Flow flow = FLOWS.get(hoseKey);
        if (flow != null && flow.hose == hose) {
            flow.lastDrain = now;
        } else if (FLOWS.size() < MAX_FLOWS) {
            FLOWS.put(hoseKey, new Flow(hose, now));
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        syncLevel(level);
        if (level == null || (DRAIN_SOUNDS.isEmpty() && FLOWS.isEmpty())) return;
        long now = level.m_46467_();
        DRAIN_SOUNDS.values().removeIf(tick -> now - tick > SOUND_WINDOW);
        FLOWS.values().removeIf(flow -> now - flow.lastDrain >= LIFETIME || flow.hose.m_58901_());
    }

    private static void syncLevel(ClientLevel level) {
        if (level == currentLevel) return;
        currentLevel = level;
        DRAIN_SOUNDS.clear();
        FLOWS.clear();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || FLOWS.isEmpty()) return;
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null || level != currentLevel) return;
        ParticleStatus setting = mc.f_91066_.m_231929_().m_231551_();
        int streaks = switch (setting) {
            case ALL -> 10;
            case DECREASED -> 7;
            case MINIMAL -> 4;
        };
        Vec3 view = event.getCamera().m_90583_();
        var entry = event.getPoseStack().m_85850_();
        var buffers = mc.m_91269_().m_110104_();
        var type = RenderType.m_234335_(WHITE, false);
        var vertices = buffers.m_6299_(type);
        float partialTick = event.getPartialTick();
        long now = level.m_46467_();
        for (Flow flow : FLOWS.values()) {
            float offset = CreateIntake.offset(flow.hose, partialTick);
            if (offset < 0.25F || flow.hose.m_58901_()) continue;
            BlockPos origin = flow.hose.m_58899_();
            // Create translates the mouth model down by this offset. Its opening is at y=0 in the model.
            Vec3 mouth = new Vec3(origin.m_123341_() + 0.5D - view.f_82479_,
                    origin.m_123342_() - offset - view.f_82480_, origin.m_123343_() + 0.5D - view.f_82481_);
            float age = now - flow.started + partialTick;
            float idle = now - flow.lastDrain + partialTick;
            float opacity = Math.min(1.0F, age / 2.0F)
                    * Math.max(0.0F, Math.min(1.0F, (LIFETIME - idle) / (LIFETIME - FADE_START)));
            for (int i = 0; i < streaks; i++) {
                double phase = age / (9.5D + i % 3) + i * 0.618034D;
                double progress = phase - Math.floor(phase);
                double angle = origin.m_123341_() + i * Math.PI * 2.0D / streaks + age * 0.025D;
                double radius = 0.78D + (i % 3) * 0.14D;
                Vec3 head = pointOnFlow(mouth, angle, radius, progress);
                Vec3 tail = pointOnFlow(mouth, angle, radius, Math.max(0.0D, progress - 0.30D));
                double envelope = Math.min(1.0D, Math.min(progress * 8.0D, (1.0D - progress) * 10.0D));
                int alpha = (int) (250.0D * opacity * envelope);
                if (alpha == 0) continue;

                Vec3 across = head.m_82546_(tail).m_82537_(head).m_82548_();
                Vec3 headWidth = across.m_82490_(0.052D - 0.018D * progress);
                Vec3 tailWidth = across.m_82490_(0.006D);
                int color = i % 3 == 0 ? 0xF5FEFF : 0xBDEEFF;
                vertex(vertices, entry.m_252922_(), entry.m_252943_(), tail.m_82546_(tailWidth), color, 0);
                vertex(vertices, entry.m_252922_(), entry.m_252943_(), head.m_82546_(headWidth), color, alpha);
                vertex(vertices, entry.m_252922_(), entry.m_252943_(), head.m_82549_(headWidth), color, alpha);
                vertex(vertices, entry.m_252922_(), entry.m_252943_(), tail.m_82549_(tailWidth), color, 0);
            }
        }
        buffers.m_109912_(type);
    }

    private static Vec3 pointOnFlow(Vec3 mouth, double angle, double width, double progress) {
        double distance = 1.0D - progress;
        double radius = 0.035D + width * distance * (0.8D + 0.2D * distance);
        double turn = angle + 0.48D * progress;
        // Bring the water in from the sides so a tank floor flush with the intake cannot hide the streaks.
        double height = 0.018D + 0.68D * distance * (0.6D + 0.4D * distance);
        return mouth.m_82520_(Math.cos(turn) * radius, height, Math.sin(turn) * radius);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f pose, Matrix3f normal, Vec3 point,
                               int color, int alpha) {
        vertices.m_252986_(pose, (float) point.f_82479_, (float) point.f_82480_, (float) point.f_82481_)
                .m_6122_((color >>> 16) & 255, (color >>> 8) & 255, color & 255, alpha)
                .m_7421_(0.5F, 0.5F).m_86008_(OverlayTexture.f_118083_).m_85969_(0x00F000F0)
                .m_252939_(normal, 0.0F, 1.0F, 0.0F).m_5752_();
    }

    // Keep Create types out of the event subscriber signatures when the mod is absent.
    private static final class CreateIntake {
        private static float offset(BlockEntity entity, float partialTick) {
            return ((HosePulleyBlockEntity) entity).getInterpolatedOffset(partialTick);
        }

        private static BlockEntity findHose(ClientLevel level, BlockPos splash) {
            int x = splash.m_123341_();
            int y = splash.m_123342_();
            int z = splash.m_123343_();
            BlockEntity best = null;
            double bestDistance = MAX_SPLASH_DISTANCE * MAX_SPLASH_DISTANCE;
            // Finite drains send the removed water cell, while bottomless drains send the intake cell.
            // Resolve the closest lowered nozzle using loaded chunks only.
            for (int cx = (x - MAX_SPLASH_DISTANCE) >> 4; cx <= (x + MAX_SPLASH_DISTANCE) >> 4; cx++) {
                for (int cz = (z - MAX_SPLASH_DISTANCE) >> 4; cz <= (z + MAX_SPLASH_DISTANCE) >> 4; cz++) {
                    var chunk = level.m_7726_().m_7587_(cx, cz, ChunkStatus.f_62326_, false);
                    if (chunk == null) continue;
                    for (BlockEntity entity : chunk.m_62954_().values()) {
                        if (!(entity instanceof HosePulleyBlockEntity hose) || entity.m_58901_()) continue;
                        float offset = hose.getInterpolatedOffset(1.0F);
                        if (offset < 0.25F) continue;
                        BlockPos origin = entity.m_58899_();
                        int dx = origin.m_123341_() - x;
                        int dy = origin.m_123342_() - (int) Math.ceil(offset) - y;
                        int dz = origin.m_123343_() - z;
                        double distance = dx * dx + dy * dy + dz * dz;
                        if (distance == 0) return entity;
                        if (distance >= bestDistance) continue;
                        bestDistance = distance;
                        best = entity;
                    }
                }
            }
            return best;
        }
    }

    private static final class Flow {
        private final BlockEntity hose;
        private final long started;
        private long lastDrain;

        private Flow(BlockEntity hose, long tick) {
            this.hose = hose;
            started = tick;
            lastDrain = tick;
        }
    }
}
