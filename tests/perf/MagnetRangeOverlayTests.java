package dev.sunlit.bettersunlit.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import dev.sunlit.fishvisuals.client.FishPondVisuals;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;

public final class MagnetRangeOverlayTests {
    public static void main(String[] args) {
        BlockPos origin = new BlockPos(10, 64, -20);

        // Sophisticated basic (radius 3 -> 7x7x7) and advanced (radius 5 -> 11x11x11)
        AABB basic = MagnetRangeOverlay.cubeBox(origin, 3);
        checkBox(basic, 7, 61, -23, 14, 68, -16, "Basic magnet cube must be 7x7x7 centered on origin");
        AABB advanced = MagnetRangeOverlay.cubeBox(origin, 5);
        checkBox(advanced, 5, 59, -25, 16, 70, -14, "Advanced magnet cube must be 11x11x11 centered on origin");

        // Botania Hopperhock (radius 6 without mana -> 13x13x13, radius 10 with mana -> 21x21x21)
        AABB hopperhockMana = MagnetRangeOverlay.cubeBox(origin, 10);
        checkBox(hopperhockMana, 0, 54, -30, 21, 75, -9, "Mana Hopperhock cube must be 21x21x21");

        // Create Nozzle centered box (range 6.0 -> half 3.0 around block center 10.5, 64.5, -19.5)
        AABB nozzle = MagnetRangeOverlay.centeredBox(origin, 3.0D);
        checkBox(nozzle, 7.5, 61.5, -22.5, 13.5, 67.5, -16.5, "Create nozzle box must center on block center");

        // Quark magnet push/pull corridors along +/- axis
        AABB pushEast = MagnetRangeOverlay.corridorBox(origin, Direction.EAST, 5);
        checkBox(pushEast, 11, 64, -20, 16, 65, -19, "East push corridor length 5");
        AABB pullWest = MagnetRangeOverlay.corridorBox(origin, Direction.WEST, 5);
        checkBox(pullWest, 5, 64, -20, 10, 65, -19, "West pull corridor length 5");
        AABB pushUp = MagnetRangeOverlay.corridorBox(origin, Direction.UP, 3);
        checkBox(pushUp, 10, 65, -20, 11, 68, -19, "Up push corridor length 3");

        // Upgrade NBT active/enabled/pickup checks
        check(MagnetRangeOverlay.isMagnetUpgradeTagActive(null), "Default tagless magnet upgrade must be active");
        check(MagnetRangeOverlay.isMagnetUpgradeTagActive(new CompoundTag()), "Empty NBT magnet upgrade must be active");

        CompoundTag disabled = new CompoundTag();
        disabled.m_128379_("enabled", false);
        check(!MagnetRangeOverlay.isMagnetUpgradeTagActive(disabled), "Disabled magnet upgrade must be inactive");

        CompoundTag itemsOffXpOn = new CompoundTag();
        itemsOffXpOn.m_128379_("pickupItems", false);
        itemsOffXpOn.m_128379_("pickupXp", true);
        check(MagnetRangeOverlay.isMagnetUpgradeTagActive(itemsOffXpOn), "XP-only magnet upgrade must stay active");

        CompoundTag bothOff = new CompoundTag();
        bothOff.m_128379_("pickupItems", false);
        bothOff.m_128379_("pickupXp", false);
        check(!MagnetRangeOverlay.isMagnetUpgradeTagActive(bothOff), "Magnet with both items and XP off must be inactive");

        // Chunk-border-style grid density & symmetry
        check(MagnetRangeOverlay.chooseGridStep(1.0D) == 0, "1x1x1 collector box needs no interior grid");
        check(MagnetRangeOverlay.chooseGridStep(7.0D) == 1, "7x7x7 basic magnet uses 1-block grid");
        check(MagnetRangeOverlay.chooseGridStep(11.0D) == 1, "11x11x11 advanced magnet uses 1-block grid");
        check(MagnetRangeOverlay.chooseGridStep(13.0D) == 2, "13x13x13 Hopperhock uses 2-block grid");
        check(MagnetRangeOverlay.chooseGridStep(21.0D) == 2, "21x21x21 Mana Hopperhock uses 2-block grid");

        int[] basicGrid = MagnetRangeOverlay.gridCoordinates(basic.f_82288_, basic.f_82291_, 1, origin.m_123341_());
        check(Arrays.equals(basicGrid, new int[]{8, 9, 10, 11, 12, 13}),
                "7-wide box should produce 6 interior block lines: " + Arrays.toString(basicGrid));

        int[] manaGrid = MagnetRangeOverlay.gridCoordinates(hopperhockMana.f_82288_, hopperhockMana.f_82291_, 2, origin.m_123341_());
        check(Arrays.equals(manaGrid, new int[]{2, 4, 6, 8, 10, 12, 14, 16, 18, 20}),
                "21-wide box anchored at 10 should produce symmetric 2-block grid: " + Arrays.toString(manaGrid));

        check(MagnetRangeOverlay.isOriginGuide(10, 10, 7.0D) && MagnetRangeOverlay.isOriginGuide(11, 10, 7.0D),
                "Origin block boundaries must be highlighted as guides");
        check(!MagnetRangeOverlay.isOriginGuide(9, 10, 7.0D), "Non-origin grid lines must not be guides");
        check(!MagnetRangeOverlay.isOriginGuide(10, 10, 1.0D), "1-wide boxes must not highlight guides");

        // Gentle pulsing / blinking animation curve
        checkClose(MagnetRangeOverlay.pulseFactor(0.0D), 1.0F, 0.001F, "Pulse must start at peak brightness");
        checkClose(MagnetRangeOverlay.pulseFactor(0.5D), 0.38F, 0.001F, "Pulse must dip gently at half period");
        checkClose(MagnetRangeOverlay.pulseFactor(1.0D), 1.0F, 0.001F, "Pulse must return to peak at full period");

        // Post-hover linger duration and smooth tail fade-out
        checkClose(MagnetRangeOverlay.lingerFade(0.0D, 4.0F), 1.0F, 0.001F, "Linger must start at full opacity");
        checkClose(MagnetRangeOverlay.lingerFade(3.0D, 4.0F), 1.0F, 0.001F, "Linger must stay full before fade window");
        checkClose(MagnetRangeOverlay.lingerFade(3.7D, 4.0F), 0.5F, 0.01F, "Linger must fade smoothly near expiry");
        checkClose(MagnetRangeOverlay.lingerFade(4.0D, 4.0F), 0.0F, 0.001F, "Linger must end cleanly at duration");
        checkClose(MagnetRangeOverlay.lingerFade(0.1D, 0.0F), 0.0F, 0.001F, "Zero linger must expire immediately on look-away");

        // Alpha scaling preserves RGB channels and clamps alpha
        check(MagnetRangeOverlay.scaleAlpha(0x8052F2FF, 0.5F) == 0x4052F2FF, "scaleAlpha must halve alpha while preserving RGB");
        check(MagnetRangeOverlay.scaleAlpha(0xF252F2FF, 0.0F) == 0x0052F2FF, "scaleAlpha(0) must clear alpha");

        // Settings JSON parsing, clamping, and formatting
        MagnetRangeOverlay.Settings defaults = MagnetRangeOverlay.parseSettings("");
        check(defaults.enabled() == MagnetRangeOverlay.DEFAULT_ENABLED
                && defaults.lingerSeconds() == MagnetRangeOverlay.DEFAULT_LINGER_SECONDS, "Blank config must use defaults");

        MagnetRangeOverlay.Settings custom = MagnetRangeOverlay.parseSettings("{\"enabled\":false,\"lingerSeconds\":6.5}");
        check(!custom.enabled() && custom.lingerSeconds() == 6.5F, "Valid JSON config must parse cleanly");

        MagnetRangeOverlay.Settings clamped = MagnetRangeOverlay.parseSettings("{\"enabled\":true,\"lingerSeconds\":999}");
        check(clamped.enabled() && clamped.lingerSeconds() == MagnetRangeOverlay.MAX_LINGER_SECONDS, "Excessive linger must clamp to max");

        MagnetRangeOverlay.Settings negative = MagnetRangeOverlay.parseSettings("{\"lingerSeconds\":-5}");
        check(negative.enabled() && negative.lingerSeconds() == 0.0F, "Negative linger must clamp to 0 and default enabled");

        MagnetRangeOverlay.Settings broken = MagnetRangeOverlay.parseSettings("{not-json");
        check(broken.enabled() == MagnetRangeOverlay.DEFAULT_ENABLED
                && broken.lingerSeconds() == MagnetRangeOverlay.DEFAULT_LINGER_SECONDS, "Malformed JSON must fall back to defaults");

        check("4".equals(MagnetRangeOverlay.formatSeconds(4.0F)), "Whole seconds should format without decimal");
        check("2.5".equals(MagnetRangeOverlay.formatSeconds(2.54F)), "Fractional seconds should format to 0.1s");

        // Client command tree registration (/bettersunlit magnet <on|off|toggle|seconds>)
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        FishPondVisuals.registerClientCommands(dispatcher);
        CommandNode<CommandSourceStack> root = dispatcher.getRoot().getChild("bettersunlit");
        check(root != null, "/bettersunlit root node must exist");
        CommandNode<CommandSourceStack> magnet = root.getChild("magnet");
        check(magnet != null, "/bettersunlit magnet subcommand must exist");
        check(magnet.getChild("on") != null, "/bettersunlit magnet on must exist");
        check(magnet.getChild("off") != null, "/bettersunlit magnet off must exist");
        check(magnet.getChild("toggle") != null, "/bettersunlit magnet toggle must exist");
        check(magnet.getChild("seconds") != null, "/bettersunlit magnet <seconds> must exist");

        System.out.println("MagnetRangeOverlayTests: passed");
    }

    private static void checkBox(AABB box, double minX, double minY, double minZ,
                                 double maxX, double maxY, double maxZ, String message) {
        if (box.f_82288_ != minX || box.f_82289_ != minY || box.f_82290_ != minZ
                || box.f_82291_ != maxX || box.f_82292_ != maxY || box.f_82293_ != maxZ) {
            throw new AssertionError(message + " (got " + box + ")");
        }
    }

    private static void checkClose(float actual, float expected, float tolerance, String message) {
        if (Math.abs(actual - expected) > tolerance) {
            throw new AssertionError(message + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
