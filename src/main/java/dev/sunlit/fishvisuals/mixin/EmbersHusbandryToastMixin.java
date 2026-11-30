package dev.sunlit.fishvisuals.mixin;

import dev.sunlit.bettersunlit.client.EmbersHusbandryVisual;
import dev.sunlit.bettersunlit.client.HusbandryToasts;
import net.minecraft.client.player.LocalPlayer;
import net.tysontheember.emberstextapi.immersivemessages.api.ImmersiveMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.tysontheember.emberstextapi.immersivemessages.ImmersiveMessagesManager", remap = false)
public abstract class EmbersHusbandryToastMixin {
    @Inject(method = "showToPlayer", at = @At("HEAD"), cancellable = true, remap = false)
    private static void sunlit$showHusbandryToast(LocalPlayer player, ImmersiveMessage message, CallbackInfo ci) {
        if (HusbandryToasts.isHusbandry(message.component())) {
            HusbandryToasts.show(new EmbersHusbandryVisual(message));
            ci.cancel();
        }
    }
}
