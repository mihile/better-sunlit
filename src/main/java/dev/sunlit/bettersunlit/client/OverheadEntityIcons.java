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
        var view = camera.m_90583_();
        double x = entity.f_19854_ + (entity.m_20185_() - entity.f_19854_) * partialTick;
        double y = entity.f_19855_ + (entity.m_20186_() - entity.f_19855_) * partialTick;
        double z = entity.f_19856_ + (entity.m_20189_() - entity.f_19856_) * partialTick;
        var up = camera.m_253028_();
        // A top corner projects higher than the center when the camera looks down at a wide mob.
        double projectedDepth = projectedHalfWidth(entity.m_20205_(), up.x(), up.z());
        double clearance = entity.m_8077_() ? 0.68D : 0.42D;
        // Start at the model's center and raise the icon in the camera plane. A world-Y
        // lift alone changes depth under a tilted camera and makes off-center icons drift sideways.
        double centerHeight = top * 0.5D;
        pose.m_85837_(x - view.f_82479_, y + centerHeight - view.f_82480_, z - view.f_82481_);
        pose.m_252781_(camera.m_253121_());
        pose.m_85837_(0.0D, centerHeight * up.y() + clearance + projectedDepth, 0.0D);
    }

    static double projectedHalfWidth(float width, float upX, float upZ) {
        return width * 0.5D * (Math.abs(upX) + Math.abs(upZ));
    }

    static RenderType moodRenderType() {
        return RenderType.m_110473_(MOODS);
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
