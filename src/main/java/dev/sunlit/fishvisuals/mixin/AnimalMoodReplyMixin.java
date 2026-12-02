package dev.sunlit.fishvisuals.mixin;

import dev.architectury.networking.NetworkManager;
import dev.sunlit.bettersunlit.client.AnimalMoodOverlay;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.net.SendDataFromServerMessage", remap = false)
public abstract class AnimalMoodReplyMixin {
    @Shadow @Final private String channel;
    @Shadow @Final private CompoundTag data;

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, require = 1)
    private void sunlit$receiveAnimalMood(NetworkManager.PacketContext context, CallbackInfo ci) {
        if (!AnimalMoodOverlay.REPLY_CHANNEL.equals(channel)) return;
        context.queue(() -> AnimalMoodOverlay.receive(data));
        ci.cancel();
    }
}
