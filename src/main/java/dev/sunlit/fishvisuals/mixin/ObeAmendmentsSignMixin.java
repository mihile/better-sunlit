package dev.sunlit.fishvisuals.mixin;

import net.mehvahdjukaar.amendments.configs.ClientConfigs;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "fr.madu59.obe.client.renderer.misc.RenderModeManager", remap = false)
public abstract class ObeAmendmentsSignMixin {
    @Inject(method = "shouldRenderEntity(ZLnet/minecraft/world/level/block/entity/BlockEntity;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void sunlit$keepAmendmentsTextTransform(boolean force, BlockEntity blockEntity,
            CallbackInfoReturnable<Boolean> cir) {
        // Amendments already renders these boards as block models. Its normal block entity
        // path still needs to run for the matching text offset and scale.
        if (!force && blockEntity instanceof SignBlockEntity
                && ClientConfigs.isPixelConsistentSign(blockEntity.m_58900_())) {
            cir.setReturnValue(true);
        }
    }
}
