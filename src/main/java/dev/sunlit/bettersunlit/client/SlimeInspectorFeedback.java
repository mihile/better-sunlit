package dev.sunlit.bettersunlit.client;

import io.github.chakyl.splendidslimes.entity.SplendidSlime;
import io.github.chakyl.splendidslimes.util.SlimeComfortUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import java.util.List;
import java.util.function.Function;

public final class SlimeInspectorFeedback {
    private static final String PREFIX = "better_sunlit.slime_inspector.";

    private SlimeInspectorFeedback() {}

    public static void completeInspection(List<Component> messages, boolean allGood, SplendidSlime slime) {
        Component originalSummary = messages.remove(messages.size() - 1);
        if (slime.hasTrait("weeping")) {
            var level = slime.m_9236_();
            if (tearSpaceBlocked(slime.m_20183_(), level.m_6042_().f_63857_(), level::m_8055_)) {
                messages.add(Component.m_237115_(PREFIX + "weeping").m_130940_(ChatFormatting.GOLD));
            }
        }
        if (SlimeComfortUtils.photosynthesizingTraitCheck(slime)) {
            messages.add(Component.m_237115_(PREFIX + "photosynthesizing").m_130940_(ChatFormatting.GOLD));
        }
        if (slime.getHunger() == 0) {
            messages.add(Component.m_237115_(PREFIX + "starving").m_130940_(ChatFormatting.RED));
        }
        messages.add(environmentSummary(originalSummary, allGood, !messages.isEmpty()));
        if (slime.hasTrait("picky") && slime.isLargo()) {
            messages.add(Component.m_237115_(PREFIX + "picky").m_130940_(ChatFormatting.YELLOW));
        }
        if (slime.getHappiness() <= SplendidSlime.FURIOUS_THRESHOLD) {
            messages.add(Component.m_237115_(PREFIX + "furious").m_130940_(ChatFormatting.RED));
        }
    }

    static Component environmentSummary(Component original, boolean allGood, boolean hasWarnings) {
        if (!allGood) return original;
        if (hasWarnings) {
            return Component.m_237115_("info.splendid_slimes.slime_inspector.not_happy").m_130940_(ChatFormatting.RED);
        }
        return Component.m_237115_(PREFIX + "environment_ok").m_130940_(ChatFormatting.GREEN);
    }

    // Use the same block and fluid checks as SlimeUtils.cry without placing water or playing sounds.
    static boolean tearSpaceBlocked(BlockPos origin, boolean ultraWarm, Function<BlockPos, BlockState> blockAt) {
        if (ultraWarm) return false;

        var flowingWater = Fluids.f_76192_.m_76145_();
        for (BlockPos pos : BlockPos.m_121940_(origin.m_7918_(-2, -1, -2), origin.m_7918_(2, 1, 2))) {
            BlockState state = blockAt.apply(pos);
            if (state.m_60734_() == Blocks.f_50016_ || state.m_60819_() == flowingWater) return false;
        }
        return true;
    }
}
