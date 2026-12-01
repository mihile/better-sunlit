package dev.sunlit.bettersunlit.husbandry;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class BarnWander {
    private static final int SEARCH_RADIUS = 10;
    private static final double SPACING = 3.5D;
    private static final int MIN_NEIGHBORS = 3;

    private BarnWander() {}

    public static Vec3 chooseDestination(PathfinderMob mob) {
        if (!(mob instanceof Animal animal) || !(mob.m_9236_() instanceof ServerLevel level)
                || !AnimalStatusSync.isHusbandryAnimal(animal.m_6095_())
                || animal.m_21523_() || animal.m_20072_()
                || !isShelteredWoodenFloor(level, animal.m_20183_())) {
            return null;
        }

        double radius = SEARCH_RADIUS + SPACING;
        List<Animal> others = level.m_6443_(Animal.class, animal.m_20191_().m_82377_(radius, 2.0D, radius),
                other -> other != animal && AnimalStatusSync.isHusbandryAnimal(other.m_6095_()));
        if (others.size() < MIN_NEIGHBORS) return null;

        return LandRandomPos.m_148503_(mob, SEARCH_RADIUS, 2, pos ->
                isShelteredWoodenFloor(level, pos) ? spacingScore(pos, others) : Double.NEGATIVE_INFINITY);
    }

    private static boolean isShelteredWoodenFloor(ServerLevel level, BlockPos pos) {
        var floor = level.m_8055_(pos.m_7495_());
        return (floor.m_204336_(BlockTags.f_13090_) || floor.m_204336_(BlockTags.f_13106_))
                && !level.m_45527_(pos);
    }

    private static double spacingScore(BlockPos pos, List<Animal> others) {
        double score = 0;
        double radiusSq = SPACING * SPACING;
        for (Animal other : others) {
            double dx = pos.m_123341_() + 0.5D - other.m_20185_();
            double dz = pos.m_123343_() + 0.5D - other.m_20189_();
            double distance = dx * dx + dz * dz;
            if (distance < radiusSq) score -= 1.0D - distance / radiusSq;
        }
        return score;
    }
}
