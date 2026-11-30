package dev.sunlit.fishvisuals.mixin;

import dev.sunlit.bettersunlit.client.EmbersHusbandryVisual;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.tysontheember.emberstextapi.immersivemessages.api.ImmersiveMessage", remap = false)
public abstract class EmbersHusbandryOpacityMixin {
    @Inject(method = "computeAlpha", at = @At("HEAD"), cancellable = true, remap = false)
    private void sunlit$toastOpacity(float age, CallbackInfoReturnable<Float> cir) {
        float opacity = EmbersHusbandryVisual.opacityFor(this);
        if (!Float.isNaN(opacity)) cir.setReturnValue(opacity);
    }
}
