package dev.sunlit.bettersunlit.client;

import dev.sunlit.bettersunlit.inline.EntryMixinPlugin;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;

public final class SlimeInspectorTests {
    public static void main(String[] args) {
        var out = System.out;
        var err = System.err;
        try {
            SharedConstants.m_142977_();
            Bootstrap.m_135870_();
        } finally {
            System.setOut(out);
            System.setErr(err);
        }
        var plugin = new EntryMixinPlugin();
        String mixin = "dev.sunlit.fishvisuals.mixin.SplendidSlimeInspectorMixin";
        check(plugin.canApplyGate("io.github.chakyl.splendidslimes.item.SlimeInspector", mixin),
                "The installed inspector and tear rules must enable the mixin");
        check(!plugin.canApplyGate("example.AbsentInspector", mixin), "Absent inspector must be ignored");

        BlockPos center = new BlockPos(-10, 65, -20);
        var air = Blocks.f_50016_.m_49966_();
        var source = Blocks.f_49990_.m_49966_();
        for (int waterLevel : new int[] {0, 7, 8}) {
            var water = source.m_61124_(LiquidBlock.f_54688_, waterLevel);
            check(SlimeInspectorFeedback.tearSpaceBlocked(center, false, pos -> water),
                    "A tank filled with water of level " + waterLevel + " must warn");
        }
        for (int y = -1; y <= 1; ++y) {
            BlockPos opening = center.m_7918_(2, y, -2);
            check(!SlimeInspectorFeedback.tearSpaceBlocked(center, false, pos -> pos.equals(opening) ? air : source),
                    "Air inside the native search must clear the warning");
        }
        BlockPos outside = center.m_7918_(0, 2, 0);
        check(SlimeInspectorFeedback.tearSpaceBlocked(center, false, pos -> pos.equals(outside) ? air : source),
                "Air outside the native search must not clear the warning");
        check(!SlimeInspectorFeedback.tearSpaceBlocked(center, true, pos -> {
            throw new AssertionError("The Nether skips the native search");
        }), "Ultra-warm dimensions must not warn");

        Component red = Component.m_237115_("info.splendid_slimes.slime_inspector.not_happy");
        Component green = Component.m_237115_("info.splendid_slimes.slime_inspector.all_good");
        check(SlimeInspectorFeedback.environmentSummary(red, false, true) == red,
                "Keep the original red summary for native failures");
        check(key(SlimeInspectorFeedback.environmentSummary(green, true, true)).equals(key(red)),
                "A newly found problem uses the original red message");
        check(SlimeInspectorFeedback.environmentSummary(green, true, false) == green,
                "Keep the original green message and style for healthy slimes");
        System.out.println("SlimeInspectorTests: passed");
    }

    private static String key(Component text) {
        return ((TranslatableContents) text.m_214077_()).m_237508_();
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
