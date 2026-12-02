package dev.sunlit.bettersunlit.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.fluids.hosePulley.HosePulleyBlockEntity;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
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
    private static final int SOUND_WINDOW = 6;
    private static final int MAX_SPLASH_DISTANCE = 16;
    private static final int FADE_START = 22;
    private static final int LIFETIME = 28;
    private static final int MAX_FLOWS = 24;
    private static final int STREAM_SEGMENTS = 12;
    private static final int ARC_SEGMENTS = 10;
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
            case ALL -> 18;
            case DECREASED -> 12;
            case MINIMAL -> 7;
        };
        int droplets = switch (setting) {
            case ALL -> 14;
            case DECREASED -> 9;
            case MINIMAL -> 5;
        };
        int ringWaves = setting == ParticleStatus.MINIMAL ? 2 : 3;

        Vec3 view = event.getCamera().m_90583_();
        var entry = event.getPoseStack().m_85850_();
        Matrix4f pose = entry.m_252922_();
        Matrix3f normal = entry.m_252943_();
        var buffers = mc.m_91269_().m_110104_();
        // Opaque emissive beacon-beam pass writes depth before translucent water/glass so shader water
        // calculates real intake depth instead of obscuring the effect with infinite-depth water fog.
        var type = RenderType.m_110460_(WHITE, false);
        var vertices = buffers.m_6299_(type);
        float partialTick = event.getPartialTick();
        long now = level.m_46467_();

        for (Flow flow : FLOWS.values()) {
            float offset = CreateIntake.offset(flow.hose, partialTick);
            if (offset < 0.25F || flow.hose.m_58901_()) continue;
            BlockPos origin = flow.hose.m_58899_();
            double worldMouthX = origin.m_123341_() + 0.5D;
            double worldMouthY = origin.m_123342_() - offset;
            double worldMouthZ = origin.m_123343_() + 0.5D;
            BlockPos belowPos = BlockPos.m_274561_(worldMouthX, worldMouthY - 0.15D, worldMouthZ);
            boolean solidBelow = !level.m_8055_(belowPos).m_60812_(level, belowPos).m_83281_();

            Vec3 worldMouth = new Vec3(worldMouthX, worldMouthY, worldMouthZ);
            Vec3 mouth = worldMouth.m_82546_(view);

            float age = now - flow.started + partialTick;
            float idle = now - flow.lastDrain + partialTick;
            float strength = Math.min(1.0F, age / 3.0F)
                    * Math.max(0.0F, Math.min(1.0F, (LIFETIME - idle) / (LIFETIME - FADE_START)));
            if (strength <= 0.02F) continue;

            double seed = (origin.m_123341_() * 31L ^ origin.m_123343_() * 17L) * 0.19D;
            double swirlSign = ((origin.m_123341_() + origin.m_123343_()) & 1) == 0 ? 1.0D : -1.0D;

            renderStreamlines(level, vertices, pose, normal, worldMouth, mouth, age, strength, seed, swirlSign, solidBelow, streams);
            renderContractingArcs(level, vertices, pose, normal, worldMouth, mouth, age, strength, seed, swirlSign, ringWaves);
            renderIntakeRim(vertices, pose, normal, mouth, age, strength, seed, swirlSign);
            renderDroplets(level, vertices, pose, normal, worldMouth, mouth, age, strength, seed, swirlSign, solidBelow, droplets);
        }
        buffers.m_109912_(type);
    }

    private static double clampClearRadius(ClientLevel level, Vec3 worldMouth, double angle, double yOffset, double desired) {
        double cosA = Math.cos(angle);
        double sinA = Math.sin(angle);
        for (double probe = 0.42D; probe <= desired + 0.08D; probe += 0.18D) {
            BlockPos bp = BlockPos.m_274561_(
                    worldMouth.f_82479_ + cosA * probe,
                    worldMouth.f_82480_ + yOffset,
                    worldMouth.f_82481_ + sinA * probe);
            if (!level.m_8055_(bp).m_60812_(level, bp).m_83281_()) {
                return Math.max(0.35D, probe - 0.14D);
            }
        }
        return desired;
    }

    private static void renderStreamlines(ClientLevel level, VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                          Vec3 worldMouth, Vec3 mouth, float age, float strength,
                                          double seed, double swirlSign, boolean solidBelow, int count) {
        Vec3[] points = new Vec3[STREAM_SEGMENTS + 1];
        double[] widths = new double[STREAM_SEGMENTS + 1];
        int[] colors = new int[STREAM_SEGMENTS + 1];

        for (int i = 0; i < count; i++) {
            double period = 10.2D + (i % 4) * 1.45D;
            double raw = age / period + i * 0.6180339887D;
            double p = raw - Math.floor(raw);
            double tailP = Math.max(0.0D, p - 0.56D);
            double headU = easeInSuction(p);
            double tailU = easeInSuction(tailP);
            if (headU - tailU < 0.04D) continue;

            double env = Math.min(1.0D, Math.min(p * 5.0D, (1.0D - p) * 6.0D)) * strength;
            if (env <= 0.04D) continue;

            double baseAngle = seed + i * (TWO_PI / count) + Math.sin(age * 0.05D + i * 1.3D) * 0.05D + age * 0.022D * swirlSign;
            boolean upperTier = (i % 5) < 3;
            double desiredRadius = upperTier
                    ? (0.98D + (i % 3) * 0.22D)
                    : (0.82D + (i % 3) * 0.16D);
            double outerRadius = clampClearRadius(level, worldMouth, baseAngle, 0.35D, desiredRadius);
            double wallBoost = desiredRadius > outerRadius ? (desiredRadius - outerRadius) * 0.50D : 0.0D;

            double outerHeight;
            if (!solidBelow && i % 4 == 3) {
                outerHeight = -(0.38D + (i % 3) * 0.12D);
            } else if (upperTier) {
                outerHeight = 0.62D + ((i % 4) / 3.0D) * 0.58D + wallBoost;
            } else {
                outerHeight = 0.18D + ((i % 3) / 2.0D) * 0.32D + wallBoost * 0.6D;
            }
            // Curved Kirby vortex pull: starts gently radial, then hooks smoothly into the intake swirl.
            double swirlAmount = swirlSign * (0.58D + (i % 3) * 0.18D);
            double maxHalfWidth = (0.024D + (i % 3 == 0 ? 0.011D : 0.005D)) * env;

            int headColor = i % 3 == 0 ? 0xFFFFFF : (i % 3 == 1 ? 0xE2FCFF : 0xC2F7FF);
            int midColor = i % 3 == 0 ? 0xB8F5FF : (i % 3 == 1 ? 0x8CE9FF : 0x6ADBFF);
            int tailColor = i % 3 == 0 ? 0x6AD8FF : (i % 3 == 1 ? 0x47C5FF : 0x30B4F7);

            for (int s = 0; s <= STREAM_SEGMENTS; s++) {
                double frac = (double) s / STREAM_SEGMENTS;
                double u = tailU + (headU - tailU) * frac;
                points[s] = pointOnFunnel(mouth, baseAngle, outerRadius, outerHeight, swirlAmount, u, solidBelow);
                // Silky curved Kirby wind-ribbon: smooth tapered tail, graceful body, fine leading tip.
                double profile = Math.pow(Math.sin(Math.PI * frac), 0.58D) * (0.45D + 0.60D * frac);
                double throatScale = 1.0D - 0.34D * u * u;
                widths[s] = maxHalfWidth * profile * throatScale;
                colors[s] = frac < 0.55D
                        ? lerpColor(tailColor, midColor, frac / 0.55D)
                        : lerpColor(midColor, headColor, (frac - 0.55D) / 0.45D);
            }
            emitRibbon(vertices, pose, normal, points, widths, colors, STREAM_SEGMENTS);
        }
    }

    private static void renderContractingArcs(ClientLevel level, VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                              Vec3 worldMouth, Vec3 mouth, float age, float strength,
                                              double seed, double swirlSign, int waves) {
        Vec3[] points = new Vec3[ARC_SEGMENTS + 1];
        double[] widths = new double[ARC_SEGMENTS + 1];
        int[] colors = new int[ARC_SEGMENTS + 1];

        for (int w = 0; w < waves; w++) {
            double raw = age / 13.5D + w / (double) waves;
            double p = raw - Math.floor(raw);
            double u = easeInSuction(p);
            double env = Math.min(1.0D, Math.min(p * 4.5D, (1.0D - p) * 5.0D)) * strength;
            if (env <= 0.05D) continue;

            double d = 1.0D - u;
            // Descend smoothly along the trumpet-bell funnel from wide & high into the copper nozzle.
            double baseRadius = 0.16D + 0.64D * (0.14D * d + 0.86D * d * d);
            double y = 0.085D + 0.78D * Math.sin(d * (Math.PI * 0.5D));
            double spin = seed + w * 2.15D + age * 0.13D * swirlSign + u * 0.95D * swirlSign;
            double halfSpan = 0.82D - 0.12D * u;
            double maxHalfWidth = (0.023D * (1.0D - 0.25D * u)) * env;

            for (int a = 0; a < 2; a++) {
                double centerAngle = spin + a * Math.PI;
                for (int s = 0; s <= ARC_SEGMENTS; s++) {
                    double frac = (double) s / ARC_SEGMENTS;
                    double theta = centerAngle + (frac * 2.0D - 1.0D) * halfSpan;
                    double r = baseRadius > 0.36D
                            ? clampClearRadius(level, worldMouth, theta, y, baseRadius)
                            : baseRadius;
                    double waveY = y + Math.sin(frac * Math.PI) * 0.035D;
                    points[s] = mouth.m_82520_(Math.cos(theta) * r, waveY, Math.sin(theta) * r);
                    double taper = Math.pow(Math.sin(Math.PI * frac), 0.75D);
                    widths[s] = maxHalfWidth * taper;
                    colors[s] = lerpColor(0x5AD3FF, 0xF5FEFF, taper);
                }
                emitRibbon(vertices, pose, normal, points, widths, colors, ARC_SEGMENTS);
            }
        }
    }

    private static void renderIntakeRim(VertexConsumer vertices, Matrix4f pose, Matrix3f normal, Vec3 mouth,
                                        float age, float strength, double seed, double swirlSign) {
        Vec3[] points = new Vec3[ARC_SEGMENTS + 1];
        double[] widths = new double[ARC_SEGMENTS + 1];
        int[] colors = new int[ARC_SEGMENTS + 1];

        double pulse = 0.92D + 0.10D * Math.sin(age * 0.50D);
        double baseAngle = seed + age * 0.32D * swirlSign;
        double radius = 0.25D * pulse;
        double maxHalfWidth = 0.023D * strength;

        for (int a = 0; a < 2; a++) {
            double start = baseAngle + a * Math.PI;
            for (int s = 0; s <= ARC_SEGMENTS; s++) {
                double frac = (double) s / ARC_SEGMENTS;
                double theta = start + frac * 2.15D * swirlSign;
                double r = radius * (1.10D - 0.42D * frac);
                double y = 0.13D - 0.085D * frac;
                points[s] = mouth.m_82520_(Math.cos(theta) * r, y, Math.sin(theta) * r);
                double taper = Math.sin(Math.PI * frac);
                widths[s] = maxHalfWidth * taper;
                colors[s] = lerpColor(0x78E2FF, 0xFFFFFF, taper);
            }
            emitRibbon(vertices, pose, normal, points, widths, colors, ARC_SEGMENTS);
        }
    }

    private static void renderDroplets(ClientLevel level, VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                       Vec3 worldMouth, Vec3 mouth, float age, float strength,
                                       double seed, double swirlSign, boolean solidBelow, int count) {
        for (int i = 0; i < count; i++) {
            double period = 9.4D + (i % 5) * 1.4D;
            double raw = age / period + (i + 0.5D) * 0.3819660113D;
            double p = raw - Math.floor(raw);
            double u = easeInSuction(p);
            double env = Math.min(1.0D, Math.min(p * 6.0D, (1.0D - p) * 7.0D)) * strength;
            if (env <= 0.05D) continue;

            double angle = seed * 1.7D + i * (TWO_PI / count) + age * 0.022D * swirlSign;
            double desiredRadius = 0.82D + (i % 3) * 0.22D;
            double outerRadius = clampClearRadius(level, worldMouth, angle, 0.35D, desiredRadius);
            double outerHeight = (!solidBelow && i % 4 == 3)
                    ? -(0.28D + (i % 3) * 0.12D)
                    : (0.20D + ((i * 3) % 5) * 0.22D);
            double swirlAmount = swirlSign * (0.62D + (i % 2) * 0.18D);

            Vec3 center = pointOnFunnel(mouth, angle, outerRadius, outerHeight, swirlAmount, u, solidBelow);
            Vec3 ahead = pointOnFunnel(mouth, angle, outerRadius, outerHeight, swirlAmount, Math.min(1.0D, u + 0.06D), solidBelow);
            Vec3 tangent = ahead.m_82546_(center);
            if (tangent.m_82556_() < 1.0E-8D) continue;
            tangent = tangent.m_82541_();

            Vec3 toCam = center.m_82490_(-1.0D);
            Vec3 right = tangent.m_82537_(toCam);
            if (right.m_82556_() < 1.0E-8D) continue;
            right = right.m_82541_();

            double size = (0.025D + (i % 3 == 0 ? 0.009D : 0.0D)) * env * (1.0D - 0.30D * u);
            double stretch = size * (1.40D + 1.65D * u);
            Vec3 tipFront = center.m_82549_(tangent.m_82490_(stretch));
            Vec3 tipBack = center.m_82546_(tangent.m_82490_(stretch));
            Vec3 sideR = center.m_82549_(right.m_82490_(size));
            Vec3 sideL = center.m_82546_(right.m_82490_(size));

            int color = i % 3 == 0 ? 0xFFFFFF : (i % 3 == 1 ? 0xB8F5FF : 0x7CE4FF);
            // Emit camera-facing CCW diamond quad.
            vertex(vertices, pose, normal, tipBack, color);
            vertex(vertices, pose, normal, sideR, color);
            vertex(vertices, pose, normal, tipFront, color);
            vertex(vertices, pose, normal, sideL, color);
        }
    }

    private static double easeInSuction(double p) {
        // Gentle start at the outer rim so sweeping ribbons are immediately visible,
        // then accelerates strongly into the nozzle mouth like Kirby's inhale.
        return 0.24D * p + 0.76D * p * p;
    }

    private static Vec3 pointOnFunnel(Vec3 mouth, double angle, double outerRadius, double outerHeight,
                                      double swirlAmount, double u, boolean solidBelow) {
        double d = 1.0D - u;
        // Distinct trumpet-bell curve: radius contracts faster (d^2) while height arches over (sin),
        // producing unmistakable concave Kirby inhale curves instead of straight diagonal spikes.
        double radius = 0.035D + outerRadius * (0.14D * d + 0.86D * d * d);
        double turn = angle + swirlAmount * (0.25D * u + 0.75D * u * u);
        double height = 0.04D + outerHeight * Math.sin(d * (Math.PI * 0.5D));
        if (solidBelow && height < 0.04D) {
            height = 0.04D;
        }
        return mouth.m_82520_(Math.cos(turn) * radius, height, Math.sin(turn) * radius);
    }

    private static void emitRibbon(VertexConsumer vertices, Matrix4f pose, Matrix3f normal,
                                   Vec3[] points, double[] widths, int[] colors, int segments) {
        Vec3[] rights = new Vec3[segments + 1];
        for (int s = 0; s <= segments; s++) {
            Vec3 tangent = (s == 0)
                    ? points[1].m_82546_(points[0])
                    : (s == segments ? points[s].m_82546_(points[s - 1]) : points[s + 1].m_82546_(points[s - 1]));
            Vec3 toCam = points[s].m_82490_(-1.0D);
            Vec3 right = tangent.m_82537_(toCam);
            double lenSq = right.m_82556_();
            if (lenSq < 1.0E-8D) {
                rights[s] = s > 0 ? rights[s - 1] : Vec3.f_82478_;
            } else {
                rights[s] = right.m_82490_(1.0D / Math.sqrt(lenSq));
            }
        }
        for (int s = 0; s < segments; s++) {
            Vec3 p0 = points[s];
            Vec3 p1 = points[s + 1];
            Vec3 w0 = rights[s].m_82490_(widths[s]);
            Vec3 w1 = rights[s + 1].m_82490_(widths[s + 1]);
            int c0 = colors[s];
            int c1 = colors[s + 1];
            // Camera-facing CCW quad winding so backface-culled beaconBeam always faces the viewer.
            vertex(vertices, pose, normal, p0.m_82546_(w0), c0);
            vertex(vertices, pose, normal, p0.m_82549_(w0), c0);
            vertex(vertices, pose, normal, p1.m_82549_(w1), c1);
            vertex(vertices, pose, normal, p1.m_82546_(w1), c1);
        }
    }

    private static int lerpColor(int from, int to, double t) {
        double clamped = Math.max(0.0D, Math.min(1.0D, t));
        int r = (int) (((from >>> 16) & 255) + (((to >>> 16) & 255) - ((from >>> 16) & 255)) * clamped);
        int g = (int) (((from >>> 8) & 255) + (((to >>> 8) & 255) - ((from >>> 8) & 255)) * clamped);
        int b = (int) ((from & 255) + ((to & 255) - (from & 255)) * clamped);
        return (r << 16) | (g << 8) | b;
    }

    private static void vertex(VertexConsumer vertices, Matrix4f pose, Matrix3f normal, Vec3 point, int color) {
        vertices.m_252986_(pose, (float) point.f_82479_, (float) point.f_82480_, (float) point.f_82481_)
                .m_6122_((color >>> 16) & 255, (color >>> 8) & 255, color & 255, 255)
                .m_7421_(0.5F, 0.5F)
                .m_85969_(0x00F000F0)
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
