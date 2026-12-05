package dev.sunlit.bettersunlit.client;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.chakyl.splendidslimes.entity.SlimeEntityBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;

import java.util.Map;

final class SlimeModelTop {
    // Compare BakedModel instances by identity so modded wrapper models with custom equals() never collide.
    private static final Map<BakedModel, Float> HAT_TOPS = new MapMaker().weakKeys().makeMap();
    private static final Direction[] FACES = Direction.values();

    private SlimeModelTop() {}

    static double height(LivingEntity entity, Minecraft mc, float partialTick) {
        if (!(entity instanceof SlimeEntityBase slime)) return entity.m_20206_();
        int size = slime.m_33632_();
        // Match SlimeEntityRenderer's changing vertical scale during jumps and landings.
        float squish = Mth.m_14179_(partialTick, slime.f_33585_, slime.f_33584_);
        float stretch = 1.0F + squish / (size * 0.5F + 1.0F);
        float top = slime.m_20206_() * stretch;
        var holder = slime.getHatSlime();
        if (!holder.isBound()) return top;
        var breed = holder.get();
        var stack = breed.hat();
        if (stack.m_41619_()) return top;

        BakedModel model = mc.m_91291_().m_174264_(stack, slime.m_9236_(), slime, slime.m_19879_());
        float modelTop = HAT_TOPS.computeIfAbsent(model, SlimeModelTop::bakedTop);
        // LivingEntityRenderer's model origin and SlimeHatLayer's GROUND item transform.
        float hatTop = (1.501F + breed.hatScale() * (breed.hatYOffset() + modelTop)) * (size * stretch * 0.999F);
        return Math.max(top, hatTop);
    }

    private static float bakedTop(BakedModel model) {
        PoseStack pose = new PoseStack();
        BakedModel transformed = model.applyTransform(ItemDisplayContext.GROUND, pose, false);
        pose.m_85837_(-0.5D, -0.5D, -0.5D);
        var matrix = pose.m_85850_().m_252922_();
        var random = RandomSource.m_216335_(42L);
        float top = Float.NEGATIVE_INFINITY;
        for (int face = -1; face < FACES.length; face++) {
            random.m_188584_(42L);
            for (var quad : transformed.m_213637_(null, face < 0 ? null : FACES[face], random)) {
                int[] vertices = quad.m_111303_();
                int stride = vertices.length / 4;
                if (stride < 3 || vertices.length % 4 != 0) continue;
                for (int index = 0; index < vertices.length; index += stride) {
                    float x = Float.intBitsToFloat(vertices[index]);
                    float y = Float.intBitsToFloat(vertices[index + 1]);
                    float z = Float.intBitsToFloat(vertices[index + 2]);
                    top = Math.max(top, matrix.m01() * x + matrix.m11() * y + matrix.m21() * z + matrix.m31());
                }
            }
        }
        return Float.isFinite(top) ? top : 0.25F;
    }
}
