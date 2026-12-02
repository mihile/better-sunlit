package dev.sunlit.bettersunlit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

final class OverheadEntityIcons {
    private static final float ICON_HALF_SIZE = 0.22F;
    private static final int FULL_BRIGHT = 0x00F000F0;
    private static final ResourceLocation MOODS = new ResourceLocation("better_sunlit", "textures/font/slime_mood.png");
    private static final float MOOD_FRAME_WIDTH = 0.25F;

    private OverheadEntityIcons() {}

    static void position(PoseStack pose, Camera camera, Entity entity, float partialTick, double top) {
        var camPos = camera.m_90583_();
        double x = entity.f_19854_ + (entity.m_20185_() - entity.f_19854_) * partialTick;
        double y = entity.f_19855_ + (entity.m_20186_() - entity.f_19855_) * partialTick;
        double z = entity.f_19856_ + (entity.m_20189_() - entity.f_19856_) * partialTick;
        double headOffset = top + (entity.m_8077_() ? 0.68D : 0.42D);
        pose.m_85837_(x - camPos.f_82479_, y + headOffset - camPos.f_82480_, z - camPos.f_82481_);
        pose.m_252781_(camera.m_253121_());
    }

    static RenderType moodRenderType() {
        // slime_mood.png is 1-bit cutout (alpha 0/255), so opaque cutout stays visible behind glass/water shaders.
        return RenderType.m_110443_(MOODS, false);
    }

    static void drawMood(VertexConsumer vertices, PoseStack.Pose pose, int frame) {
        drawIcon(vertices, pose, frame * MOOD_FRAME_WIDTH, (frame + 1) * MOOD_FRAME_WIDTH);
    }

    static void drawIcon(VertexConsumer vertices, PoseStack.Pose pose, float u0, float u1) {
        float size = ICON_HALF_SIZE;
        emitQuad(vertices, pose.m_252922_(), pose.m_252943_(), -size, -size, size, size, u1, u0, 0xFFFFFF);
    }

    static void emitQuad(VertexConsumer vertices, Matrix4f mat, Matrix3f norm,
                         float left, float bottom, float right, float top, float uLeft, float uRight, int rgb) {
        emitVertex(vertices, mat, norm, left, bottom, uLeft, 1.0F, rgb);
        emitVertex(vertices, mat, norm, left, top, uLeft, 0.0F, rgb);
        emitVertex(vertices, mat, norm, right, top, uRight, 0.0F, rgb);
        emitVertex(vertices, mat, norm, right, bottom, uRight, 1.0F, rgb);
    }

    private static void emitVertex(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                   float x, float y, float u, float v, int rgb) {
        vc.m_252986_(mat, x, y, 0.0F)
                .m_6122_((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 255)
                .m_7421_(u, v)
                .m_86008_(OverlayTexture.f_118083_)
                .m_85969_(FULL_BRIGHT)
                .m_252939_(norm, 0.0F, 1.0F, 0.0F)
                .m_5752_();
    }
}
