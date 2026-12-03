package dev.sunlit.bettersunlit.client;

import com.buuz135.functionalstorage.FunctionalStorage;
import com.buuz135.functionalstorage.block.tile.ItemControllableDrawerTile;
import com.buuz135.functionalstorage.item.UpgradeItem;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.simibubi.create.content.kinetics.fan.NozzleBlockEntity;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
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

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Renders gently pulsing chunk-border-style wireframe ranges when hovering placed magnet,
 * collector, and suction blocks, lingering briefly after look-away so players can inspect
 * pickup boundaries without obscuring blocks inside the volume.
 */
@Mod.EventBusSubscriber(modid = SunlitFishVisuals.ID, value = Dist.CLIENT)
public final class MagnetRangeOverlay {
    public static final boolean DEFAULT_ENABLED = true;
    public static final float DEFAULT_LINGER_SECONDS = 4.0F;
    public static final float MIN_LINGER_SECONDS = 0.0F;
    public static final float MAX_LINGER_SECONDS = 30.0F;

    private static final double EPS = 0.05D;
    private static final double EDGE_MARGIN = 0.002D;
    private static final double PULSE_PERIOD_SECONDS = 1.0D;
    private static final float PULSE_MIN = 0.38F;
    private static final double MAX_FADE_OUT_SECONDS = 0.6D;
    private static final int MAX_ACTIVE_OVERLAYS = 8;

    // Bright outer frame, medium origin-axis guide, soft boundary face grid (0% filled quads).
    private static final int PULL_FRAME = 0xF252F2FF;
    private static final int PULL_GUIDE = 0x998CFFFF;
    private static final int PULL_GRID = 0x5640C4E8;

    private static final int PUSH_FRAME = 0xF2FF8259;
    private static final int PUSH_GUIDE = 0x99FFB48A;
    private static final int PUSH_GRID = 0x56E87250;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<BlockPos, ActiveEntry> ACTIVE = new LinkedHashMap<>();

    private static volatile boolean settingsLoaded;
    private static volatile boolean enabled = DEFAULT_ENABLED;
    private static volatile float lingerSeconds = DEFAULT_LINGER_SECONDS;
    private static ClientLevel currentLevel;

    private static Boolean hasSophisticatedCore;
    private static Boolean hasSophisticatedStorage;
    private static Boolean hasSophisticatedBackpacks;
    private static Boolean hasBotania;
    private static Boolean hasFunctionalStorage;
    private static Boolean hasCreate;
    private static Boolean hasQuark;

    private MagnetRangeOverlay() {}

    public record Settings(boolean enabled, float lingerSeconds) {}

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

    private static final class ActiveEntry {
        BlockPos sourcePos;
        List<RangeBox> boxes;
        final long startedNanos;
        long lastSeenNanos;

        ActiveEntry(BlockPos sourcePos, List<RangeBox> boxes, long nowNanos) {
            this.sourcePos = sourcePos;
            this.boxes = boxes;
            this.startedNanos = nowNanos;
            this.lastSeenNanos = nowNanos;
        }
    }

    public static boolean isEnabled() {
        ensureSettingsLoaded();
        return enabled;
    }

    public static float getLingerSeconds() {
        ensureSettingsLoaded();
        return lingerSeconds;
    }

    static void applySettings(boolean nextEnabled, float nextLingerSeconds) {
        enabled = nextEnabled;
        lingerSeconds = clampLingerSeconds(nextLingerSeconds);
        settingsLoaded = true;
        if (!enabled) {
            ACTIVE.clear();
        }
    }

    static float clampLingerSeconds(float value) {
        if (!Float.isFinite(value)) return DEFAULT_LINGER_SECONDS;
        float clamped = Math.max(MIN_LINGER_SECONDS, Math.min(MAX_LINGER_SECONDS, value));
        return Math.round(clamped * 10.0F) / 10.0F;
    }

    static String formatSeconds(float seconds) {
        float rounded = clampLingerSeconds(seconds);
        int whole = Math.round(rounded);
        if (Math.abs(rounded - whole) < 0.01F) {
            return Integer.toString(whole);
        }
        return String.format(Locale.ROOT, "%.1f", rounded);
    }

    static Settings parseSettings(String text) {
        if (text == null || text.isBlank()) {
            return new Settings(DEFAULT_ENABLED, DEFAULT_LINGER_SECONDS);
        }
        try {
            JsonObject json = GSON.fromJson(text, JsonObject.class);
            if (json == null) {
                return new Settings(DEFAULT_ENABLED, DEFAULT_LINGER_SECONDS);
            }
            boolean parsedEnabled = json.has("enabled") && json.get("enabled").isJsonPrimitive()
                    ? json.get("enabled").getAsBoolean()
                    : DEFAULT_ENABLED;
            float parsedLinger = json.has("lingerSeconds") && json.get("lingerSeconds").isJsonPrimitive()
                    ? clampLingerSeconds(json.get("lingerSeconds").getAsFloat())
                    : DEFAULT_LINGER_SECONDS;
            return new Settings(parsedEnabled, parsedLinger);
        } catch (Exception ex) {
            return new Settings(DEFAULT_ENABLED, DEFAULT_LINGER_SECONDS);
        }
    }

    private static Path settingsFile() {
        return FMLPaths.CONFIGDIR.get().resolve("sunlit-magnet-range.json");
    }

    private static void ensureSettingsLoaded() {
        if (settingsLoaded) return;
        settingsLoaded = true;
        try {
            Path file = settingsFile();
            if (!Files.exists(file)) return;
            Settings loaded = parseSettings(Files.readString(file));
            enabled = loaded.enabled();
            lingerSeconds = loaded.lingerSeconds();
        } catch (Exception ex) {
            SunlitFishVisuals.LOG.warn("Cannot load magnet range settings; using defaults", ex);
        }
    }

    private static void saveSettings(boolean nextEnabled, float nextLingerSeconds) throws IOException {
        float clamped = clampLingerSeconds(nextLingerSeconds);
        JsonObject json = new JsonObject();
        json.addProperty("enabled", nextEnabled);
        json.addProperty("lingerSeconds", clamped);
        Path file = settingsFile();
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, GSON.toJson(json) + "\n");
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static Component summaryComponent(boolean stateEnabled, float stateLinger) {
        return Component.m_264642_(
                "better_sunlit.magnet.summary",
                "Magnet range: %s (linger %ss)",
                stateEnabled ? "ON" : "OFF",
                formatSeconds(stateLinger));
    }

    private static int applyCommandSettings(CommandSourceStack source, boolean nextEnabled, float nextLingerSeconds) {
        float clamped = clampLingerSeconds(nextLingerSeconds);
        try {
            saveSettings(nextEnabled, clamped);
            applySettings(nextEnabled, clamped);
        } catch (IOException ex) {
            source.m_81352_(Component.m_264642_(
                    "better_sunlit.magnet.save_failed",
                    "Failed to save magnet range settings. Keeping previous settings."));
            return 0;
        }
        source.m_288197_(() -> Component.m_264642_(
                "better_sunlit.magnet.saved",
                "Saved: %s (applied immediately)",
                summaryComponent(nextEnabled, clamped)), false);
        return 1;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> commandNode() {
        return Commands.m_82127_("magnet")
                .executes(ctx -> {
                    boolean curEnabled = isEnabled();
                    float curLinger = getLingerSeconds();
                    ctx.getSource().m_288197_(() -> Component.m_264642_(
                            "better_sunlit.magnet.usage",
                            "%s | /bettersunlit magnet <on|off|toggle|sec>",
                            summaryComponent(curEnabled, curLinger)), false);
                    return 1;
                })
                .then(Commands.m_82127_("on")
                        .executes(ctx -> applyCommandSettings(ctx.getSource(), true, getLingerSeconds())))
                .then(Commands.m_82127_("off")
                        .executes(ctx -> applyCommandSettings(ctx.getSource(), false, getLingerSeconds())))
                .then(Commands.m_82127_("toggle")
                        .executes(ctx -> applyCommandSettings(ctx.getSource(), !isEnabled(), getLingerSeconds())))
                .then(Commands.m_82129_("seconds", FloatArgumentType.floatArg(MIN_LINGER_SECONDS, MAX_LINGER_SECONDS))
                        .suggests((ctx, builder) -> {
                            builder.suggest("0");
                            builder.suggest("2");
                            builder.suggest("4");
                            builder.suggest("6");
                            builder.suggest("10");
                            return builder.buildFuture();
                        })
                        .executes(ctx -> applyCommandSettings(
                                ctx.getSource(), isEnabled(), FloatArgumentType.getFloat(ctx, "seconds"))));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        syncLevel(null);
    }

    private static void syncLevel(ClientLevel level) {
        if (currentLevel == level) return;
        ACTIVE.clear();
        currentLevel = level;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        syncLevel(level);
        if (level == null || mc.f_91066_.f_92063_) return;
        if (!isEnabled()) {
            ACTIVE.clear();
            return;
        }

        long nowNanos = System.nanoTime();
        BlockPos hoveredKey = null;
        HitResult hitResult = mc.f_91077_;
        if (hitResult instanceof BlockHitResult hit && hit.m_6662_() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.m_82425_();
            BlockEntity be = level.m_7702_(pos);
            if (be != null) {
                List<RangeBox> boxes = collectRanges(level, pos, level.m_8055_(pos), be);
                if (!boxes.isEmpty()) {
                    BlockPos key = canonicalKey(pos, boxes);
                    hoveredKey = key;
                    ActiveEntry existing = ACTIVE.get(key);
                    if (existing != null) {
                        existing.sourcePos = pos.m_7949_();
                        existing.boxes = boxes;
                        existing.lastSeenNanos = nowNanos;
                    } else {
                        trimToCapacity(MAX_ACTIVE_OVERLAYS - 1);
                        ACTIVE.put(key, new ActiveEntry(pos.m_7949_(), boxes, nowNanos));
                    }
                }
            }
        }

        if (ACTIVE.isEmpty()) return;

        float linger = getLingerSeconds();
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().m_90583_();
        var buffers = mc.m_91269_().m_110104_();
        RenderType lineType = RenderType.m_110504_();
        VertexConsumer lines = null;
        boolean drew = false;

        pose.m_85836_();
        try {
            PoseStack.Pose last = pose.m_85850_();
            Matrix4f mat = last.m_252922_();
            Matrix3f norm = last.m_252943_();
            Iterator<Map.Entry<BlockPos, ActiveEntry>> it = ACTIVE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<BlockPos, ActiveEntry> mapEntry = it.next();
                BlockPos key = mapEntry.getKey();
                ActiveEntry entry = mapEntry.getValue();
                boolean isHovered = key.equals(hoveredKey);
                float fade;
                if (isHovered) {
                    fade = 1.0F;
                } else {
                    if (!level.m_46749_(entry.sourcePos) || level.m_7702_(entry.sourcePos) == null) {
                        it.remove();
                        continue;
                    }
                    double elapsedSec = (nowNanos - entry.lastSeenNanos) * 1.0e-9D;
                    fade = lingerFade(elapsedSec, linger);
                    if (fade <= 0.0F) {
                        it.remove();
                        continue;
                    }
                }
                double ageSec = (nowNanos - entry.startedNanos) * 1.0e-9D;
                float alphaScale = pulseFactor(ageSec) * fade;
                if (alphaScale <= 0.01F) continue;
                if (lines == null) {
                    lines = buffers.m_6299_(lineType);
                }
                for (RangeBox box : entry.boxes) {
                    renderChunkBorderBox(lines, mat, norm, cam, box, alphaScale);
                    drew = true;
                }
            }
        } finally {
            pose.m_85849_();
        }
        if (drew) {
            buffers.m_109912_(lineType);
        }
    }

    private static BlockPos canonicalKey(BlockPos hoveredPos, List<RangeBox> boxes) {
        if (boxes.size() == 1 && boxes.get(0).origin() != null) {
            return boxes.get(0).origin().m_7949_();
        }
        return hoveredPos.m_7949_();
    }

    private static void trimToCapacity(int maxSize) {
        while (ACTIVE.size() > maxSize) {
            BlockPos oldestKey = null;
            long oldestSeen = Long.MAX_VALUE;
            for (var entry : ACTIVE.entrySet()) {
                if (entry.getValue().lastSeenNanos < oldestSeen) {
                    oldestSeen = entry.getValue().lastSeenNanos;
                    oldestKey = entry.getKey();
                }
            }
            if (oldestKey == null) break;
            ACTIVE.remove(oldestKey);
        }
    }

    static float pulseFactor(double ageSeconds) {
        double phase = Math.max(0.0D, ageSeconds) * (Math.PI * 2.0D / PULSE_PERIOD_SECONDS);
        double wave = 0.5D + 0.5D * Math.cos(phase);
        return (float) (PULSE_MIN + (1.0D - PULSE_MIN) * wave);
    }

    static float lingerFade(double elapsedSeconds, float lingerDurationSeconds) {
        if (lingerDurationSeconds <= 0.0F || elapsedSeconds >= lingerDurationSeconds) return 0.0F;
        if (elapsedSeconds <= 0.0D) return 1.0F;
        double fadeWindow = Math.min(MAX_FADE_OUT_SECONDS, lingerDurationSeconds * 0.4D);
        double remaining = lingerDurationSeconds - elapsedSeconds;
        return remaining < fadeWindow ? (float) (remaining / fadeWindow) : 1.0F;
    }

    static int scaleAlpha(int argb, float factor) {
        int baseAlpha = (argb >>> 24) & 255;
        int scaled = Math.max(0, Math.min(255, Math.round(baseAlpha * factor)));
        return (scaled << 24) | (argb & 0x00FFFFFF);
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

    private static void renderChunkBorderBox(VertexConsumer lines, Matrix4f mat, Matrix3f norm, Vec3 cam,
                                             RangeBox range, float alphaScale) {
        AABB b = range.bounds();
        double minX = b.f_82288_ - cam.f_82479_ + EDGE_MARGIN;
        double minY = b.f_82289_ - cam.f_82480_ + EDGE_MARGIN;
        double minZ = b.f_82290_ - cam.f_82481_ + EDGE_MARGIN;
        double maxX = b.f_82291_ - cam.f_82479_ - EDGE_MARGIN;
        double maxY = b.f_82292_ - cam.f_82480_ - EDGE_MARGIN;
        double maxZ = b.f_82293_ - cam.f_82481_ - EDGE_MARGIN;

        Style style = range.style();
        int frame = scaleAlpha(style.frameColor, alphaScale);
        int guide = scaleAlpha(style.guideColor, alphaScale);
        int grid = scaleAlpha(style.gridColor, alphaScale);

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
            int color = isOriginGuide(gx, ox, spanX) ? guide : grid;
            double x = gx - cam.f_82479_;
            emitY(lines, mat, norm, x, minY, maxY, minZ, color);
            emitY(lines, mat, norm, x, minY, maxY, maxZ, color);
            emitZ(lines, mat, norm, x, minY, minZ, maxZ, color);
            emitZ(lines, mat, norm, x, maxY, minZ, maxZ, color);
        }

        // Lines at constant Y along the +/-X and +/-Z boundary faces.
        for (int gy : gridCoordinates(b.f_82289_, b.f_82292_, step, oy)) {
            int color = isOriginGuide(gy, oy, spanY) ? guide : grid;
            double y = gy - cam.f_82480_;
            emitX(lines, mat, norm, minX, maxX, y, minZ, color);
            emitX(lines, mat, norm, minX, maxX, y, maxZ, color);
            emitZ(lines, mat, norm, minX, y, minZ, maxZ, color);
            emitZ(lines, mat, norm, maxX, y, minZ, maxZ, color);
        }

        // Lines at constant Z along the +/-X and +/-Y boundary faces.
        for (int gz : gridCoordinates(b.f_82290_, b.f_82293_, step, oz)) {
            int color = isOriginGuide(gz, oz, spanZ) ? guide : grid;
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
        if (a <= 1) return;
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
