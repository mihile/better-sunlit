package dev.sunlit.bettersunlit.client;

import com.buuz135.functionalstorage.FunctionalStorage;
import com.buuz135.functionalstorage.block.tile.ItemControllableDrawerTile;
import com.buuz135.functionalstorage.item.UpgradeItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.kinetics.fan.NozzleBlockEntity;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackBlockEntity;
import net.p3pp3rf1y.sophisticatedcore.upgrades.magnet.MagnetUpgradeItem;
import net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.WoodStorageBlockEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.violetmoon.quark.addons.oddities.block.MagnetBlock;
import org.violetmoon.quark.addons.oddities.block.be.MagnetBlockEntity;
import vazkii.botania.common.block.flower.functional.HopperhockBlockEntity;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders chunk-border-style wireframe ranges when hovering placed magnet, collector,
 * and suction blocks so players can verify exact pickup boundaries without obscuring
 * blocks inside the volume.
 */
@Mod.EventBusSubscriber(modid = SunlitFishVisuals.ID, value = Dist.CLIENT)
public final class MagnetRangeOverlay {
    private static final double EPS = 0.05D;
    private static final double EDGE_MARGIN = 0.002D;

    // Bright outer frame, medium origin-axis guide, soft boundary face grid (0% filled quads).
    private static final int PULL_FRAME = 0xF252F2FF;
    private static final int PULL_GUIDE = 0x998CFFFF;
    private static final int PULL_GRID = 0x5640C4E8;

    private static final int PUSH_FRAME = 0xF2FF8259;
    private static final int PUSH_GUIDE = 0x99FFB48A;
    private static final int PUSH_GRID = 0x56E87250;

    private static Boolean hasSophisticatedCore;
    private static Boolean hasSophisticatedStorage;
    private static Boolean hasSophisticatedBackpacks;
    private static Boolean hasBotania;
    private static Boolean hasFunctionalStorage;
    private static Boolean hasCreate;
    private static Boolean hasQuark;

    private MagnetRangeOverlay() {}

    enum Style {
        PULL(PULL_FRAME, PULL_GUIDE, PULL_GRID),
        PUSH(PUSH_FRAME, PUSH_GUIDE, PUSH_GRID);

        final int frameColor;
        final int guideColor;
        final int gridColor;

        Style(int frameColor, int guideColor, int gridColor) {
            this.frameColor = frameColor;
            this.guideColor = guideColor;
            this.gridColor = gridColor;
        }
    }

    record RangeBox(AABB bounds, BlockPos origin, Style style) {}

    @SubscribeEvent
    public static void onBlockHighlight(RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null || mc.f_91066_.f_92063_) return;

        BlockPos pos = event.getTarget().m_82425_();
        BlockEntity be = level.m_7702_(pos);
        if (be == null) return;

        List<RangeBox> boxes = collectRanges(level, pos, level.m_8055_(pos), be);
        if (boxes.isEmpty()) return;

        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().m_90583_();
        VertexConsumer lines = event.getMultiBufferSource().m_6299_(RenderType.m_110504_());

        pose.m_85836_();
        try {
            PoseStack.Pose last = pose.m_85850_();
            Matrix4f mat = last.m_252922_();
            Matrix3f norm = last.m_252943_();
            for (RangeBox box : boxes) {
                renderChunkBorderBox(lines, mat, norm, cam, box);
            }
        } finally {
            pose.m_85849_();
        }
    }

    private static List<RangeBox> collectRanges(Level level, BlockPos pos, BlockState state, BlockEntity be) {
        List<RangeBox> out = new ArrayList<>(2);
        if (modLoaded("sophisticatedstorage") && modLoaded("sophisticatedcore")) {
            SophisticatedStorageProbe.collect(be, out);
            if (!out.isEmpty()) return out;
        }
        if (modLoaded("sophisticatedbackpacks") && modLoaded("sophisticatedcore")) {
            SophisticatedBackpacksProbe.collect(pos, be, out);
            if (!out.isEmpty()) return out;
        }
        if (modLoaded("botania")) {
            BotaniaProbe.collect(level, pos, be, out);
            if (!out.isEmpty()) return out;
        }
        if (modLoaded("functionalstorage")) {
            FunctionalStorageProbe.collect(pos, be, out);
            if (!out.isEmpty()) return out;
        }
        if (modLoaded("create")) {
            CreateNozzleProbe.collect(pos, be, out);
            if (!out.isEmpty()) return out;
        }
        if (modLoaded("quark")) {
            QuarkMagnetProbe.collect(level, pos, state, be, out);
        }
        return out;
    }

    private static boolean modLoaded(String id) {
        return switch (id) {
            case "sophisticatedcore" ->
                    hasSophisticatedCore != null ? hasSophisticatedCore : (hasSophisticatedCore = ModList.get().isLoaded(id));
            case "sophisticatedstorage" ->
                    hasSophisticatedStorage != null ? hasSophisticatedStorage : (hasSophisticatedStorage = ModList.get().isLoaded(id));
            case "sophisticatedbackpacks" ->
                    hasSophisticatedBackpacks != null ? hasSophisticatedBackpacks : (hasSophisticatedBackpacks = ModList.get().isLoaded(id));
            case "botania" ->
                    hasBotania != null ? hasBotania : (hasBotania = ModList.get().isLoaded(id));
            case "functionalstorage" ->
                    hasFunctionalStorage != null ? hasFunctionalStorage : (hasFunctionalStorage = ModList.get().isLoaded(id));
            case "create" ->
                    hasCreate != null ? hasCreate : (hasCreate = ModList.get().isLoaded(id));
            case "quark" ->
                    hasQuark != null ? hasQuark : (hasQuark = ModList.get().isLoaded(id));
            default -> ModList.get().isLoaded(id);
        };
    }

    static AABB cubeBox(BlockPos origin, int radius) {
        return new AABB(origin).m_82400_(radius);
    }

    static AABB centeredBox(BlockPos origin, double halfExtent) {
        double cx = origin.m_123341_() + 0.5D;
        double cy = origin.m_123342_() + 0.5D;
        double cz = origin.m_123343_() + 0.5D;
        return new AABB(cx - halfExtent, cy - halfExtent, cz - halfExtent,
                cx + halfExtent, cy + halfExtent, cz + halfExtent);
    }

    static AABB corridorBox(BlockPos origin, Direction dir, int length) {
        BlockPos start = origin.m_121945_(dir);
        BlockPos end = origin.m_5484_(dir, length);
        int minX = Math.min(start.m_123341_(), end.m_123341_());
        int minY = Math.min(start.m_123342_(), end.m_123342_());
        int minZ = Math.min(start.m_123343_(), end.m_123343_());
        int maxX = Math.max(start.m_123341_(), end.m_123341_()) + 1;
        int maxY = Math.max(start.m_123342_(), end.m_123342_()) + 1;
        int maxZ = Math.max(start.m_123343_(), end.m_123343_()) + 1;
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    static boolean isMagnetUpgradeTagActive(CompoundTag tag) {
        if (tag == null) return true;
        if (tag.m_128425_("enabled", 99) && !tag.m_128471_("enabled")) return false;
        boolean pickupItems = !tag.m_128425_("pickupItems", 99) || tag.m_128471_("pickupItems");
        boolean pickupXp = !tag.m_128425_("pickupXp", 99) || tag.m_128471_("pickupXp");
        return pickupItems || pickupXp;
    }

    static int chooseGridStep(double maxSpan) {
        if (maxSpan <= 1.05D) return 0;
        return maxSpan > 12.05D ? 2 : 1;
    }

    static int[] gridCoordinates(double min, double max, int step, Integer anchor) {
        if (step <= 0 || max - min <= 1.05D) return new int[0];
        int first = (int) Math.floor(min + EPS) + 1;
        int last = (int) Math.ceil(max - EPS) - 1;
        if (first > last) return new int[0];

        int originRef = anchor != null ? anchor : first;
        int count = 0;
        for (int v = first; v <= last; v++) {
            if (step == 1 || Math.floorMod(v - originRef, step) == 0) count++;
        }
        int[] coords = new int[count];
        int idx = 0;
        for (int v = first; v <= last; v++) {
            if (step == 1 || Math.floorMod(v - originRef, step) == 0) coords[idx++] = v;
        }
        return coords;
    }

    static boolean isOriginGuide(int coord, Integer originCoord, double span) {
        return originCoord != null && span > 2.05D && (coord == originCoord || coord == originCoord + 1);
    }

    private static void renderChunkBorderBox(VertexConsumer lines, Matrix4f mat, Matrix3f norm, Vec3 cam, RangeBox range) {
        AABB b = range.bounds();
        double minX = b.f_82288_ - cam.f_82479_ + EDGE_MARGIN;
        double minY = b.f_82289_ - cam.f_82480_ + EDGE_MARGIN;
        double minZ = b.f_82290_ - cam.f_82481_ + EDGE_MARGIN;
        double maxX = b.f_82291_ - cam.f_82479_ - EDGE_MARGIN;
        double maxY = b.f_82292_ - cam.f_82480_ - EDGE_MARGIN;
        double maxZ = b.f_82293_ - cam.f_82481_ - EDGE_MARGIN;

        Style style = range.style();
        int frame = style.frameColor;

        // 12 outer edges (bright anchor frame).
        emitX(lines, mat, norm, minX, maxX, minY, minZ, frame);
        emitX(lines, mat, norm, minX, maxX, maxY, minZ, frame);
        emitX(lines, mat, norm, minX, maxX, minY, maxZ, frame);
        emitX(lines, mat, norm, minX, maxX, maxY, maxZ, frame);

        emitY(lines, mat, norm, minX, minY, maxY, minZ, frame);
        emitY(lines, mat, norm, maxX, minY, maxY, minZ, frame);
        emitY(lines, mat, norm, minX, minY, maxY, maxZ, frame);
        emitY(lines, mat, norm, maxX, minY, maxY, maxZ, frame);

        emitZ(lines, mat, norm, minX, minY, minZ, maxZ, frame);
        emitZ(lines, mat, norm, maxX, minY, minZ, maxZ, frame);
        emitZ(lines, mat, norm, minX, maxY, minZ, maxZ, frame);
        emitZ(lines, mat, norm, maxX, maxY, minZ, maxZ, frame);

        double spanX = b.f_82291_ - b.f_82288_;
        double spanY = b.f_82292_ - b.f_82289_;
        double spanZ = b.f_82293_ - b.f_82290_;
        int step = chooseGridStep(Math.max(spanX, Math.max(spanY, spanZ)));
        if (step <= 0) return;

        BlockPos origin = range.origin();
        Integer ox = origin != null ? origin.m_123341_() : null;
        Integer oy = origin != null ? origin.m_123342_() : null;
        Integer oz = origin != null ? origin.m_123343_() : null;

        // Lines at constant X along the +/-Y and +/-Z boundary faces.
        for (int gx : gridCoordinates(b.f_82288_, b.f_82291_, step, ox)) {
            int color = isOriginGuide(gx, ox, spanX) ? style.guideColor : style.gridColor;
            double x = gx - cam.f_82479_;
            emitY(lines, mat, norm, x, minY, maxY, minZ, color);
            emitY(lines, mat, norm, x, minY, maxY, maxZ, color);
            emitZ(lines, mat, norm, x, minY, minZ, maxZ, color);
            emitZ(lines, mat, norm, x, maxY, minZ, maxZ, color);
        }

        // Lines at constant Y along the +/-X and +/-Z boundary faces.
        for (int gy : gridCoordinates(b.f_82289_, b.f_82292_, step, oy)) {
            int color = isOriginGuide(gy, oy, spanY) ? style.guideColor : style.gridColor;
            double y = gy - cam.f_82480_;
            emitX(lines, mat, norm, minX, maxX, y, minZ, color);
            emitX(lines, mat, norm, minX, maxX, y, maxZ, color);
            emitZ(lines, mat, norm, minX, y, minZ, maxZ, color);
            emitZ(lines, mat, norm, maxX, y, minZ, maxZ, color);
        }

        // Lines at constant Z along the +/-X and +/-Y boundary faces.
        for (int gz : gridCoordinates(b.f_82290_, b.f_82293_, step, oz)) {
            int color = isOriginGuide(gz, oz, spanZ) ? style.guideColor : style.gridColor;
            double z = gz - cam.f_82481_;
            emitX(lines, mat, norm, minX, maxX, minY, z, color);
            emitX(lines, mat, norm, minX, maxX, maxY, z, color);
            emitY(lines, mat, norm, minX, minY, maxY, z, color);
            emitY(lines, mat, norm, maxX, minY, maxY, z, color);
        }
    }

    private static void emitX(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                              double x1, double x2, double y, double z, int argb) {
        emitSegment(vc, mat, norm, (float) x1, (float) y, (float) z, (float) x2, (float) y, (float) z, 1.0F, 0.0F, 0.0F, argb);
    }

    private static void emitY(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                              double x, double y1, double y2, double z, int argb) {
        emitSegment(vc, mat, norm, (float) x, (float) y1, (float) z, (float) x, (float) y2, (float) z, 0.0F, 1.0F, 0.0F, argb);
    }

    private static void emitZ(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                              double x, double y, double z1, double z2, int argb) {
        emitSegment(vc, mat, norm, (float) x, (float) y, (float) z1, (float) x, (float) y, (float) z2, 0.0F, 0.0F, 1.0F, argb);
    }

    private static void emitSegment(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                    float x1, float y1, float z1, float x2, float y2, float z2,
                                    float nx, float ny, float nz, int argb) {
        int a = (argb >>> 24) & 255;
        int r = (argb >>> 16) & 255;
        int g = (argb >>> 8) & 255;
        int b = argb & 255;
        vc.m_252986_(mat, x1, y1, z1).m_6122_(r, g, b, a).m_252939_(norm, nx, ny, nz).m_5752_();
        vc.m_252986_(mat, x2, y2, z2).m_6122_(r, g, b, a).m_252939_(norm, nx, ny, nz).m_5752_();
    }

    private static final class SophisticatedMagnetProbe {
        static int maxActiveRadius(List<ItemStack> upgradeItems) {
            int maxRadius = 0;
            for (ItemStack stack : upgradeItems) {
                if (stack.m_41619_()) continue;
                if (!(stack.m_41720_() instanceof MagnetUpgradeItem magnet)) continue;
                if (!isMagnetUpgradeTagActive(stack.m_41783_())) continue;
                int radius = magnet.getRadius();
                if (radius > maxRadius) maxRadius = radius;
            }
            return maxRadius;
        }
    }

    private static final class SophisticatedStorageProbe {
        static void collect(BlockEntity be, List<RangeBox> out) {
            if (!(be instanceof StorageBlockEntity storage)) return;
            if (storage instanceof ChestBlockEntity chest) {
                ChestBlockEntity main = chest.getMainChestBlockEntity();
                if (main != null) storage = main;
            }
            if (storage instanceof WoodStorageBlockEntity wood && wood.isPacked()) return;
            int radius = SophisticatedMagnetProbe.maxActiveRadius(
                    storage.getStorageWrapper().getRenderInfo().getUpgradeItems());
            if (radius > 0) {
                BlockPos origin = storage.m_58899_();
                out.add(new RangeBox(cubeBox(origin, radius), origin, Style.PULL));
            }
        }
    }

    private static final class SophisticatedBackpacksProbe {
        static void collect(BlockPos pos, BlockEntity be, List<RangeBox> out) {
            if (!(be instanceof BackpackBlockEntity backpack)) return;
            int radius = SophisticatedMagnetProbe.maxActiveRadius(
                    backpack.getBackpackWrapper().getRenderInfo().getUpgradeItems());
            if (radius > 0) {
                out.add(new RangeBox(cubeBox(pos, radius), pos, Style.PULL));
            }
        }
    }

    private static final class BotaniaProbe {
        static void collect(Level level, BlockPos pos, BlockEntity be, List<RangeBox> out) {
            if (!(be instanceof HopperhockBlockEntity hopperhock)) return;
            if (level.m_277086_(pos) > 0) return;
            int range = hopperhock.getRange();
            if (range > 0) {
                out.add(new RangeBox(cubeBox(pos, range), pos, Style.PULL));
            }
        }
    }

    private static final class FunctionalStorageProbe {
        static void collect(BlockPos pos, BlockEntity be, List<RangeBox> out) {
            if (!(be instanceof ItemControllableDrawerTile<?> drawer)) return;
            var collector = FunctionalStorage.COLLECTOR_UPGRADE.get();
            var upgrades = drawer.getUtilityUpgrades();
            int seenDirs = 0;
            for (int slot = 0; slot < upgrades.getSlots(); slot++) {
                ItemStack stack = upgrades.getStackInSlot(slot);
                if (stack.m_41619_() || stack.m_41720_() != collector) continue;
                Direction dir = UpgradeItem.getDirection(stack);
                int bit = 1 << dir.ordinal();
                if ((seenDirs & bit) != 0) continue;
                seenDirs |= bit;
                out.add(new RangeBox(new AABB(pos.m_121945_(dir)), null, Style.PULL));
            }
        }
    }

    private static final class CreateNozzleProbe {
        private static final Field RANGE_FIELD = findField("range");
        private static final Field PUSHING_FIELD = findField("pushing");

        private static Field findField(String name) {
            try {
                Field f = NozzleBlockEntity.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }

        static void collect(BlockPos pos, BlockEntity be, List<RangeBox> out) {
            if (!(be instanceof NozzleBlockEntity nozzle) || RANGE_FIELD == null || PUSHING_FIELD == null) return;
            try {
                float range = RANGE_FIELD.getFloat(nozzle);
                if (range <= 0.0F) return;
                boolean pushing = PUSHING_FIELD.getBoolean(nozzle);
                out.add(new RangeBox(centeredBox(pos, range * 0.5D), pos, pushing ? Style.PUSH : Style.PULL));
            } catch (IllegalAccessException ignored) {
                // Reflection already unlocked in static initializer.
            }
        }
    }

    private static final class QuarkMagnetProbe {
        static void collect(Level level, BlockPos pos, BlockState state, BlockEntity be, List<RangeBox> out) {
            if (!(be instanceof MagnetBlockEntity)) return;
            if (!state.m_61138_(MagnetBlock.POWERED) || !state.m_61143_(MagnetBlock.POWERED)) return;
            int power = level.m_277086_(pos);
            if (power <= 0) return;
            Direction facing = state.m_61143_(MagnetBlock.FACING);
            out.add(new RangeBox(corridorBox(pos, facing, power), null, Style.PUSH));
            out.add(new RangeBox(corridorBox(pos, facing.m_122424_(), power), null, Style.PULL));
        }
    }
}
