package dev.sunlit.bettersunlit.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.latvian.mods.kubejs.bindings.TextWrapper;
import dev.latvian.mods.kubejs.client.painter.Painter;
import dev.latvian.mods.kubejs.net.SendDataFromClientMessage;
import dev.sunlit.bettersunlit.client.SlimeMoodVisuals.Mood;
import dev.sunlit.fishvisuals.SunlitFishVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = SunlitFishVisuals.ID, value = Dist.CLIENT)
public final class AnimalMoodOverlay {
    public static final String REPLY_CHANNEL = "better_sunlit:animal_mood";
    private static final String REQUEST_CHANNEL = "better_sunlit:animal_mood_request";
    private static final ResourceLocation SCANNER = new ResourceLocation("society", "mood_scanner");
    private static final int NO_TARGET = -1;
    private static final int REPLY_MAX_AGE = 60;
    private static final int MAX_ANIMALS = 48;
    private static final double RANGE_SQUARED = 144.0D;
    private static final List<String> INSPECTION_LINES = List.of(
            "animalNameShadow", "affectionShadow", "animalNameIcons", "animalName", "affection");

    private static ClientLevel currentLevel;
    private static Player currentPlayer;
    private static boolean scanning;
    private static int tick;
    private static int session;
    private static int lastRequest;
    private static int lastTarget = NO_TARGET;
    private static Snapshot snapshot;
    private static MultiBufferSource.BufferSource worldBuffers;

    private AnimalMoodOverlay() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.m_91087_();
        tick++;
        var player = mc.f_91074_;
        ClientLevel level = mc.f_91073_;
        if (level != currentLevel || player != currentPlayer) {
            clear();
            currentLevel = level;
            currentPlayer = player;
        }
        if (player == null || level == null || !holdingScanner(player)) {
            if (scanning) clear();
            return;
        }

        Entity focused = focusedAnimal(mc);
        int target = focused == null ? NO_TARGET : focused.m_19879_();
        if (!scanning) {
            if (!ModList.get().isLoaded("kubejs") || mc.m_91403_() == null) return;
            scanning = true;
            session++;
            lastRequest = tick - 30;
        }

        int elapsed = tick - lastRequest;
        int refreshInterval = snapshot == null ? 30 : 10;
        if (elapsed < refreshInterval && (target == lastTarget || elapsed < 4)) return;
        CompoundTag request = new CompoundTag();
        request.m_128405_("session", session);
        request.m_128405_("target", target);
        new SendDataFromClientMessage(REQUEST_CHANNEL, request).sendToServer();
        lastRequest = tick;
        lastTarget = target;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        currentLevel = null;
        currentPlayer = null;
    }

    private static void clear() {
        scanning = false;
        snapshot = null;
        lastTarget = NO_TARGET;
    }

    public static void receive(CompoundTag response) {
        if (response == null || !scanning || currentLevel == null || currentPlayer == null) return;
        if (!holdingScanner(currentPlayer) || response.m_128451_("session") != session
                || !response.m_128461_("dimension").equals(currentLevel.m_46472_().m_135782_().toString())) return;
        snapshot = decode(response, tick);
    }

    static Snapshot decode(CompoundTag response, int tick) {
        var animals = response.m_128437_("animals", Tag.f_178203_);
        Map<Integer, Sample> moods = new HashMap<>();
        for (int i = 0; i < Math.min(MAX_ANIMALS, animals.size()); i++) {
            CompoundTag animal = animals.m_128728_(i);
            int id = animal.m_128451_("id");
            double mood = animal.m_128459_("mood");
            if (!animal.m_128425_("mood", Tag.f_178206_) || id < 0 || !Double.isFinite(mood) || mood < 0) continue;
            try {
                UUID uuid = UUID.fromString(animal.m_128461_("uuid"));
                moods.put(id, new Sample(uuid, mood));
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed snapshots.
            }
        }

        CompoundTag inspection = response.m_128469_("inspection");
        var lines = INSPECTION_LINES.stream().map(inspection::m_128469_)
                .filter(line -> line.m_128425_("text", Tag.f_178201_))
                .map(AnimalMoodOverlay::decodeLine).flatMap(Optional::stream).toList();
        return new Snapshot(Map.copyOf(moods), response.m_128451_("focus"), lines, tick);
    }

    private static Optional<InspectionLine> decodeLine(CompoundTag line) {
        String text = line.m_128461_("text");
        String color = line.m_128461_("color");
        if (text.isEmpty() || text.length() > 4096 || !color.matches("#[0-9a-fA-F]{6}")) {
            return Optional.empty();
        }
        Component component = TextWrapper.of(line.m_128423_("text"));
        return Optional.of(new InspectionLine(component, line.m_128451_("x"), line.m_128451_("y"),
                0xFF000000 | Integer.parseInt(color.substring(1), 16)));
    }

    @SubscribeEvent
    public static void onRenderWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.m_91087_();
        Snapshot report = activeReport(mc);
        if (report == null || report.animals().isEmpty()) return;

        var camera = event.getCamera();
        var cam = camera.m_90583_();
        var pose = event.getPoseStack();
        float partial = event.getPartialTick();
        boolean drew = false;
        for (var entry : report.animals().entrySet()) {
            Entity entity = currentLevel.m_6815_(entry.getKey());
            if (!visibleSample(entity, entry.getValue())) continue;
            if (worldBuffers == null) worldBuffers = MultiBufferSource.m_109898_(new BufferBuilder(2048));

            double x = Mth.m_14139_(partial, entity.f_19854_, entity.m_20185_());
            double y = Mth.m_14139_(partial, entity.f_19855_, entity.m_20186_());
            double z = Mth.m_14139_(partial, entity.f_19856_, entity.m_20189_());
            double head = entity.m_20206_() + (entity.m_8077_() ? 0.65D : 0.25D);
            pose.m_85836_();
            try {
                pose.m_85837_(x - cam.f_82479_, y + head - cam.f_82480_, z - cam.f_82481_);
                SlimeMoodVisuals.drawText(mc.f_91062_, pose, camera, moodFor(entry.getValue().mood()).icon,
                        0.22F, 0.043F, 0xFFFFFFFF, false, worldBuffers);
                drew = true;
            } finally {
                pose.m_85849_();
            }
        }
        if (drew) worldBuffers.m_109911_();
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91080_ != null) return;
        Snapshot report = activeReport(mc);
        if (report == null) return;
        Entity target = focusedAnimal(mc);
        if (target == null || target.m_19879_() != report.focus() || report.inspection().isEmpty()) return;
        Sample sample = report.animals().get(target.m_19879_());
        if (sample == null || !visibleSample(target, sample)) return;

        // Give Society's timed right-click HUD priority if it is still on-screen.
        if (Painter.INSTANCE.getObject("affection") != null) return;
        var gui = event.getGuiGraphics();
        Font font = mc.f_91062_;
        for (InspectionLine line : report.inspection()) {
            var text = line.text().m_7532_();
            float width = font.m_92865_().m_92336_(text);
            int x = (int) ((gui.m_280182_() - width) / 2.0F + line.x());
            int y = gui.m_280206_() - 10 + line.y(); // Society's bottom-aligned one-line Painter text.
            gui.m_280649_(font, text, x, y, line.color(), false);
        }
    }

    private static Snapshot activeReport(Minecraft mc) {
        if (!scanning || mc.f_91066_.f_92063_ || mc.f_91073_ != currentLevel || mc.f_91074_ != currentPlayer
                || currentPlayer == null || !holdingScanner(currentPlayer)) return null;
        Snapshot report = snapshot;
        return report != null && tick - report.receivedAt() < REPLY_MAX_AGE ? report : null;
    }

    private static boolean visibleSample(Entity entity, Sample sample) {
        return entity instanceof LivingEntity && entity.m_6084_() && !entity.m_20145_()
                && entity.m_20148_().equals(sample.uuid()) && entity.m_20280_(currentPlayer) <= RANGE_SQUARED;
    }

    private static Entity focusedAnimal(Minecraft mc) {
        return mc.f_91077_ instanceof EntityHitResult hit && hit.m_82443_() instanceof LivingEntity
                ? hit.m_82443_() : null;
    }

    private static boolean holdingScanner(Player player) {
        return isScanner(player.m_21205_()) || isScanner(player.m_21206_());
    }

    private static boolean isScanner(ItemStack stack) {
        return !stack.m_41619_() && SCANNER.equals(ForgeRegistries.ITEMS.getKey(stack.m_41720_()));
    }

    static Mood moodFor(double mood) {
        if (mood < 64) return Mood.FURIOUS;
        if (mood <= 160) return Mood.SAD;
        if (mood <= 224) return Mood.NEUTRAL;
        return Mood.HAPPY;
    }

    record Sample(UUID uuid, double mood) {}
    record InspectionLine(Component text, int x, int y, int color) {}
    record Snapshot(Map<Integer, Sample> animals, int focus, List<InspectionLine> inspection, int receivedAt) {}
}
