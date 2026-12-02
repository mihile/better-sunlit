package dev.sunlit.fishvisuals.mixin;

import dev.sunlit.bettersunlit.client.HoseSuctionEffects;
import net.minecraft.core.BlockPos;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.simibubi.create.content.fluids.transfer.FluidSplashPacket", remap = false)
public abstract class CreateHoseSplashClientMixin {
    @Shadow private BlockPos pos;
    @Shadow private FluidStack fluid;

    @Inject(method = "lambda$handle$0()V", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/fluids/FluidFX;splash(Lnet/minecraft/core/BlockPos;Lnet/minecraftforge/fluids/FluidStack;)V"),
            require = 1)
    private void sunlit$showWaterDraw(CallbackInfo ci) {
        HoseSuctionEffects.onSplash(pos, fluid);
    }
}
