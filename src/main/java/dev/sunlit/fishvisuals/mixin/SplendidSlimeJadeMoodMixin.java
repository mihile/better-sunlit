package dev.sunlit.fishvisuals.mixin;

import dev.sunlit.bettersunlit.client.SlimeMoodVisuals;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "io.github.chakyl.splendidslimes.jade.SlimeInfoComponentProvider", remap = false)
public abstract class SplendidSlimeJadeMoodMixin {
    // The inspected provider's sixth text row is its four-way mood label.
    @ModifyArg(method = "appendTooltip", at = @At(value = "INVOKE",
            target = "Lsnownee/jade/api/ITooltip;add(Lnet/minecraft/network/chat/Component;)V", ordinal = 5),
            index = 0, require = 1)
    private Component sunlit$showMoodHeart(Component mood) {
        return SlimeMoodVisuals.moodIcon(mood);
    }
}
