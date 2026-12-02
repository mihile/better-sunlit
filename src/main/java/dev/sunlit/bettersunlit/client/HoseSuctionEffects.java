package dev.sunlit.bettersunlit.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.fluids.hosePulley.HosePulleyBlockEntity;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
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
    private static final ResourceLocation BUBBLE = new ResourceLocation("minecraft", "textures/particle/bubble.png");
    private static final int SOUND_WINDOW = 6;
    private static final int MAX_SPLASH_DISTANCE = 16;
    private static final int FADE_START = 22;
    private static final int LIFETIME = 28;
    private static final int MAX_FLOWS = 24;
    private static final int STREAM_SEGMENTS = 5;
    private static final double TWO_PI = Math.PI * 2.0D;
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
        int streams = switch (setting) {
            case ALL -> 14;
            case DECREASED -> 9;
            case MINIMAL -> 5;
        };
        int bubbles = switch (setting) {
            case ALL -> 18;
            case DECREASED -> 12;
            case MINIMAL -> 6;
        };
        int droplets = switch (setting) {
            case ALL -> 12;
            case DECREASED -> 8;
            case MINIMAL -> 4;
        };

        Vec3 view = event.getCamera().m_90583_();
        var entry = event.getPoseStack().m_85850_();
        Matrix4f pose = entry.m_252922_();
        Matrix3f normal = entry.m_252943_();
        var buffers = mc.m_91269_().m_110104_();
        float partialTick = event.getPartialTick();
        long now = level.m_46467_();

        // World-lit cutout pass writes opaque depth before translucent water/glass so shaders render
        // realistic water depth over the suction effect without neon emissive glow.
        var pixelType = RenderType.m_110443_(WHITE, false);
        var pixelVerts = buffers.m_6299_(pixelType);
        for (Flow flow : FLOWS.values()) {
            float offset = CreateIntake.offset(flow.hose, partialTick);
            if (offset < 0.25F || flow.hose.m_58901_()) continue;
            BlockPos origin = flow.hose.m_58899_();
            double worldMouthX = origin.m_123341_() + 0.5D;
            double worldMouthY = origin.m_123342_() - offset;
            double worldMouthZ = origin.m_123343_() + 0.5D;
            BlockPos mouthPos = BlockPos.m_274561_(worldMouthX, worldMouthY + 0.25D, worldMouthZ);
            BlockPos belowPos = BlockPos.m_274561_(worldMouthX, worldMouthY - 0.15D, worldMouthZ);
            boolean solidBelow = !level.m_8055_(belowPos).m_60812_(level, belowPos).m_83281_();
            int light = sampleLight(level, mouthPos);

            Vec3 worldMouth = new Vec3(worldMouthX, worldMouthY, worldMouthZ);
            Vec3 mouth = worldMouth.m_82546_(view);

            float age = now - flow.started + partialTick;
            float idle = now - flow.lastDrain + partialTick;
            float strength = Math.min(1.0F, age / 3.0F)
                    * Math.max(0.0F, Math.min(1.0F, (LIFETIME - idle) / (LIFETIME - FADE_START)));
            if (strength <= 0.05F) continue;

            double seed = (origin.m_123341_() * 31L ^ origin.m_123343_() * 17L) * 0.19D;
            double swirlSign = ((origin.m_123341_() + origin.m_123343_()) & 1) == 0 ? 1.0D : -1.0D;

            renderPixelStreams(level, pixelVerts, pose, normal, worldMouth, mouth, age, strength, seed, swirlSign, solidBelow, streams, light);
            renderNozzleFoam(pixelVerts, pose, normal, mouth, age, strength, seed, swirlSign, light);
            renderWaterPixels(level, pixelVerts, pose, normal, worldMouth, mouth, age, strength, seed, swirlSign, solidBelow, droplets, light);
        }
        buffers.m_109912_(pixelType);

        // Vanilla Minecraft bubble sprites pulled inward along the same suction funnel.
        var bubbleType = RenderType.m_110443_(BUBBLE, false);
        var bubbleVerts = buffers.m_6299_(bubbleType);
        for (Flow flow : FLOWS.values()) {
            float offset = CreateIntake.offset(flow.hose, partialTick);
            if (offset < 0.25F || flow.hose.m_58901_()) continue;
            BlockPos origin = flow.hose.m_58899_();
            double worldMouthX = origin.m_123341_() + 0.5D;
            double worldMouthY = origin.m_123342_() - offset;
            double worldMouthZ = origin.m_123343_() + 0.5D;
            BlockPos mouthPos = BlockPos.m_274561_(worldMouthX, worldMouthY + 0.25D, worldMouthZ);
            BlockPos belowPos = BlockPos.m_274561_(worldMouthX, worldMouthY - 0.15D, worldMouthZ);
            boolean solidBelow = !level.m_8055_(belowPos).m_60812_(level, belowPos).m_83281_();
            int light = sampleLight(level, mouthPos);

            Vec3 worldMouth = new Vec3(worldMouthX, worldMouthY, worldMouthZ);
            Vec3 mouth = worldMouth.m_82546_(view);

            float age = now - flow.started + partialTick;
            float idle = now - flow.lastDrain + partialTick;
            float strength = Math.min(1.0F, age / 3.0F)
                    * Math.max(0.0F, Math.min(1.0F, (LIFETIME - idle) / (LIFETIME - FADE_START)));
            if (strength <= 0.05F) continue;

            double seed = (origin.m_123341_() * 31L ^ origin.m_123343_() * 17L) * 0.19D;
            double swirlSign = ((origin.m_123341_() + origin.m_123343_()) & 1) == 0 ? 1.0D : -1.0D;

            renderBubbles(level, bubbleVerts, pose, normal, worldMouth, mouth, age, strength, seed, swirlSign, solidBelow, bubbles, light);
        }
        buffers.m_109912_(bubbleType);
    }

    private static int sampleLight(ClientLevel level, BlockPos pos) {
        int raw = LevelRenderer.m_109541_(level, pos);
        // Use clean daylight-level lightmap on non-emissive entityCutoutNoCull so water foam
        // stays readable behind glass and shader water without neon bloom.
        int block = Math.max(15, (raw >>> 4) & 15);
        int sky = Math.max(15, (raw >>> 20) & 15);
        return (sky << 20) | (block << 4);
    }

    private static double clampClearRadius(ClientLevel level, Vec3 worldMouth, double angle, double yOffset, double desired) {
        double cosA = Math.cos(angle);
        double sinA = Math.sin(angle);
        for (double probe = 0.38D; probe <= desired + 0.06D; probe += 0.16D) {
            BlockPos bp = BlockPos.m_274561_(
                    worldMouth.f_82479_ + cosA * probe,
                    worldMouth.f_82480_ + yOffset,
                    worldMouth.f_82481_ + sinA * probe);
            if (!level.m_8055_(bp).m_60812_(level, bp).m_83281_()) {
                return Math.max(0.32D, probe - 0.14D);
            }
        }
        return desired;
    }

    private static void renderPixelStreams(ClientLevel level, VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                           Vec3 worldMouth, Vec3 mouth, float age, float strength,
                                           double seed, double swirlSign, boolean solidBelow, int count, int light) {
        Vec3[] points = new Vec3[STREAM_SEGMENTS + 1];
        double[] widths = new double[STREAM_SEGMENTS + 1];
        int[] colors = new int[STREAM_SEGMENTS + 1];

        for (int i = 0; i < count; i++) {
            double period = 10.5D + (i % 4) * 1.5D;
            double raw = age / period + i * 0.6180339887D;
            double p = raw - Math.floor(raw);
            double tailP = Math.max(0.0D, p - 0.42D);
            double headU = easeInSuction(p);
            double tailU = easeInSuction(tailP);
            if (headU - tailU < 0.05D) continue;

            double env = Math.min(1.0D, Math.min(p * 5.5D, (1.0D - p) * 6.5D)) * strength;
            if (env <= 0.12D) continue;

            double baseAngle = seed + i * (TWO_PI / count) + age * 0.018D * swirlSign;
            boolean upperTier = (i % 3) != 0;
            double desiredRadius = upperTier ? (0.82D + (i % 3) * 0.16D) : (0.70D + (i % 3) * 0.14D);
            double outerRadius = clampClearRadius(level, worldMouth, baseAngle, 0.32D, desiredRadius);
            double wallBoost = desiredRadius > outerRadius ? (desiredRadius - outerRadius) * 0.45D : 0.0D;

            double outerHeight;
            if (!solidBelow && i % 4 == 3) {
                outerHeight = -(0.32D + (i % 3) * 0.10D);
            } else if (upperTier) {
                outerHeight = 0.50D + ((i % 4) / 3.0D) * 0.45D + wallBoost;
            } else {
                outerHeight = 0.14D + ((i % 3) / 2.0D) * 0.26D + wallBoost * 0.5D;
            }
            double swirlAmount = swirlSign * (0.48D + (i % 3) * 0.14D);
            // Authentic 1-pixel Minecraft voxel width (~0.9 to 1.2 of a 1/16 block pixel), blocky stepped ends.
            double baseHalfWidth = (i % 2 == 0 ? 0.032D : 0.025D) * Math.min(1.0D, env * 1.2D);

            int headColor = i % 3 == 0 ? 0xFFFFFF : (i % 3 == 1 ? 0xE6F3FC : 0xCEE6F8);
            int tailColor = i % 3 == 0 ? 0xC6E2F6 : (i % 3 == 1 ? 0xA8D0EE : 0x8EBDE6);

            for (int s = 0; s <= STREAM_SEGMENTS; s++) {
                double frac = (double) s / STREAM_SEGMENTS;
                double u = tailU + (headU - tailU) * frac;
                points[s] = pointOnFunnel(mouth, baseAngle, outerRadius, outerHeight, swirlAmount, u, solidBelow);
                // Blocky 2-step Minecraft pixel bar (square ends, no sharp anime needle tips).
                double stepWidth = frac < 0.38D ? 0.65D : 1.0D;
                widths[s] = baseHalfWidth * stepWidth * (1.0D - 0.22D * u);
                colors[s] = frac < 0.45D ? tailColor : headColor;
            }
            emitBlockyRibbon(vertices, pose, normal, points, widths, colors, STREAM_SEGMENTS, light);
        }
    }

    private static void renderNozzleFoam(VertexConsumer vertices, Matrix4f pose, Matrix3f normal, Vec3 mouth,
                                         float age, float strength, double seed, double swirlSign, int light) {
        // Blocky Minecraft foam pixels churning around the copper nozzle rim.
        int count = 6;
        for (int i = 0; i < count; i++) {
            double raw = age / 9.5D + i / (double) count;
            double p = raw - Math.floor(raw);
            double theta = seed + i * (TWO_PI / count) + age * 0.22D * swirlSign + p * 0.95D * swirlSign;
            double r = 0.29D - 0.13D * p;
            double y = 0.11D - 0.06D * p;
            Vec3 center = mouth.m_82520_(Math.cos(theta) * r, y, Math.sin(theta) * r);
            double env = Math.min(1.0D, Math.min(p * 5.0D, (1.0D - p) * 6.0D)) * strength;
            double half = (0.036D + (i % 2) * 0.010D) * env;
            if (half < 0.009D) continue;
            int color = i % 2 == 0 ? 0xF5FAFF : 0xCEE5F7;
            emitBillboardSquare(vertices, pose, normal, center, half, color, light, false);
        }
    }

    private static void renderWaterPixels(ClientLevel level, VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                          Vec3 worldMouth, Vec3 mouth, float age, float strength,
                                          double seed, double swirlSign, boolean solidBelow, int count, int light) {
        for (int i = 0; i < count; i++) {
            double period = 9.2D + (i % 5) * 1.4D;
            double raw = age / period + (i + 0.3D) * 0.3819660113D;
            double p = raw - Math.floor(raw);
            double u = easeInSuction(p);
            double env = Math.min(1.0D, Math.min(p * 6.0D, (1.0D - p) * 7.0D)) * strength;
            if (env <= 0.10D) continue;

            double angle = seed * 1.7D + i * (TWO_PI / count) + age * 0.020D * swirlSign;
            double desiredRadius = 0.72D + (i % 3) * 0.18D;
            double outerRadius = clampClearRadius(level, worldMouth, angle, 0.32D, desiredRadius);
            double outerHeight = (!solidBelow && i % 4 == 3)
                    ? -(0.26D + (i % 3) * 0.10D)
                    : (0.16D + ((i * 3) % 5) * 0.18D);
            double swirlAmount = swirlSign * (0.52D + (i % 2) * 0.16D);

            Vec3 center = pointOnFunnel(mouth, angle, outerRadius, outerHeight, swirlAmount, u, solidBelow);
            double half = (0.036D + (i % 3 == 0 ? 0.012D : 0.0D)) * env * (1.0D - 0.30D * u);
            if (half < 0.010D) continue;

            int color = i % 3 == 0 ? 0xF4FAFF : (i % 3 == 1 ? 0xCAE4F7 : 0x9AC7EC);
            emitBillboardSquare(vertices, pose, normal, center, half, color, light, false);
        }
    }

    private static void renderBubbles(ClientLevel level, VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                      Vec3 worldMouth, Vec3 mouth, float age, float strength,
                                      double seed, double swirlSign, boolean solidBelow, int count, int light) {
        for (int i = 0; i < count; i++) {
            double period = 10.2D + (i % 5) * 1.5D;
            double raw = age / period + (i + 0.5D) * 0.6180339887D;
            double p = raw - Math.floor(raw);
            double u = easeInSuction(p);
            double env = Math.min(1.0D, Math.min(p * 5.5D, (1.0D - p) * 6.5D)) * strength;
            if (env <= 0.12D) continue;

            double angle = seed * 1.3D + i * (TWO_PI / count) + age * 0.022D * swirlSign;
            double desiredRadius = 0.76D + (i % 3) * 0.18D;
            double outerRadius = clampClearRadius(level, worldMouth, angle, 0.34D, desiredRadius);
            double outerHeight = (!solidBelow && i % 4 == 3)
                    ? -(0.30D + (i % 3) * 0.10D)
                    : (0.16D + ((i * 2) % 5) * 0.20D);
            double swirlAmount = swirlSign * (0.56D + (i % 3) * 0.14D);

            Vec3 center = pointOnFunnel(mouth, angle, outerRadius, outerHeight, swirlAmount, u, solidBelow);
            double half = (0.076D + (i % 3) * 0.020D) * env * (1.0D - 0.35D * u);
            if (half < 0.020D) continue;

            int color = i % 2 == 0 ? 0xFFFFFF : 0xE2F1FC;
            emitBillboardSquare(vertices, pose, normal, center, half, color, light, true);
        }
    }

    private static double easeInSuction(double p) {
        return 0.25D * p + 0.75D * p * p;
    }

    private static Vec3 pointOnFunnel(Vec3 mouth, double angle, double outerRadius, double outerHeight,
                                      double swirlAmount, double u, boolean solidBelow) {
        double d = 1.0D - u;
        double radius = 0.04D + outerRadius * (0.18D * d + 0.82D * d * d);
        double turn = angle + swirlAmount * (0.28D * u + 0.72D * u * u);
        double height = 0.04D + outerHeight * Math.sin(d * (Math.PI * 0.5D));
        if (solidBelow && height < 0.04D) {
            height = 0.04D;
        }
        return mouth.m_82520_(Math.cos(turn) * radius, height, Math.sin(turn) * radius);
    }

    private static void emitBlockyRibbon(VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                         Vec3[] points, double[] widths, int[] colors, int segments, int light) {
        Vec3[] rights = new Vec3[segments + 1];
        for (int s = 0; s <= segments; s++) {
            Vec3 tangent = (s == 0)
                    ? points[1].m_82546_(points[0])
                    : (s == segments ? points[s].m_82546_(points[s - 1]) : points[s + 1].m_82546_(points[s - 1]));
            Vec3 toCam = points[s].m_82490_(-1.0D);
            Vec3 right = tangent.m_82537_(toCam);
            double lenSq = right.m_82556_();
            rights[s] = lenSq < 1.0E-8D ? (s > 0 ? rights[s - 1] : Vec3.f_82478_) : right.m_82490_(1.0D / Math.sqrt(lenSq));
        }
        for (int s = 0; s < segments; s++) {
            Vec3 p0 = points[s];
            Vec3 p1 = points[s + 1];
            Vec3 w0 = rights[s].m_82490_(widths[s]);
            Vec3 w1 = rights[s + 1].m_82490_(widths[s + 1]);
            int c0 = colors[s];
            int c1 = colors[s + 1];
            vertex(vertices, pose, normal, p0.m_82546_(w0), 0.5F, 0.5F, c0, light);
            vertex(vertices, pose, normal, p0.m_82549_(w0), 0.5F, 0.5F, c0, light);
            vertex(vertices, pose, normal, p1.m_82549_(w1), 0.5F, 0.5F, c1, light);
            vertex(vertices, pose, normal, p1.m_82546_(w1), 0.5F, 0.5F, c1, light);
        }
    }

    private static void emitBillboardSquare(VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                            Vec3 center, double half, int color, int light, boolean fullUv) {
        Vec3 toCam = center.m_82490_(-1.0D);
        double distSq = toCam.m_82556_();
        if (distSq < 1.0E-6D) return;
        Vec3 forward = toCam.m_82490_(1.0D / Math.sqrt(distSq));
        Vec3 worldUp = Math.abs(forward.f_82480_) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = worldUp.m_82537_(forward).m_82541_().m_82490_(half);
        Vec3 up = forward.m_82537_(right).m_82541_().m_82490_(half);

        float u0 = fullUv ? 0.0F : 0.5F;
        float u1 = fullUv ? 1.0F : 0.5F;
        vertex(vertices, pose, normal, center.m_82546_(right).m_82546_(up), u0, u1, color, light);
        vertex(vertices, pose, normal, center.m_82549_(right).m_82546_(up), u1, u1, color, light);
        vertex(vertices, pose, normal, center.m_82549_(right).m_82549_(up), u1, u0, color, light);
        vertex(vertices, pose, normal, center.m_82546_(right).m_82549_(up), u0, u0, color, light);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f pose, Matrix3f normal, Vec3 point,
                               float u, float v, int color, int light) {
        vertices.m_252986_(pose, (float) point.f_82479_, (float) point.f_82480_, (float) point.f_82481_)
                .m_6122_((color >>> 16) & 255, (color >>> 8) & 255, color & 255, 255)
                .m_7421_(u, v)
                .m_86008_(OverlayTexture.f_118083_)
                .m_85969_(light)
                .m_252939_(normal, 0.0F, 1.0F, 0.0F)
                .m_5752_();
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
