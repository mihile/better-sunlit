package dev.sunlit.fishvisuals.mixin;

import dev.sunlit.bettersunlit.client.SlimeInspectorFeedback;
import io.github.chakyl.splendidslimes.entity.SplendidSlime;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import java.util.List;

@Pseudo
@Mixin(targets = "io.github.chakyl.splendidslimes.item.SlimeInspector", remap = false)
public abstract class SplendidSlimeInspectorMixin {
    // The second iterator emits the assembled inspection lines on the logical client.
    @Inject(method = "runInspection", at = @At(value = "INVOKE",
            target = "Ljava/util/List;iterator()Ljava/util/Iterator;", ordinal = 1),
            locals = LocalCapture.CAPTURE_FAILHARD, require = 1)
    private void sunlit$completeInspection(Player player, SplendidSlime slime, CallbackInfo ci,
                                           boolean allGood, List<Component> messages) {
        SlimeInspectorFeedback.completeInspection(messages, allGood, slime);
    }
}
