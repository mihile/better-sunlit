package dev.sunlit.fishvisuals.mixin;

import dev.sunlit.bettersunlit.client.SlimeMoodVisuals;
import io.github.chakyl.splendidslimes.entity.SplendidSlime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "io.github.chakyl.splendidslimes.entity.SplendidSlime", remap = false)
public abstract class SplendidSlimeMoodMixin {
    @Inject(method = "m_8119_", at = @At("RETURN"))
    private void sunlit$observeMood(CallbackInfo ci) {
        SplendidSlime slime = (SplendidSlime) (Object) this;
        if (!slime.m_9236_().m_5776_()) return;
        int happiness = slime.getHappiness();
        var mood = SlimeMoodVisuals.Mood.fromHappiness(happiness, SplendidSlime.HAPPY_THRESHOLD,
                SplendidSlime.UNHAPPY_THRESHOLD, SplendidSlime.FURIOUS_THRESHOLD);
        SlimeMoodVisuals.observe(slime, happiness, SplendidSlime.MAX_HAPPINESS, mood);
    }
}
