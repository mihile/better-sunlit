package dev.sunlit.fishvisuals.mixin;

import dev.latvian.mods.kubejs.script.ScriptSource;
import dev.sunlit.bettersunlit.husbandry.HusbandryMoodScript;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.script.ScriptFileInfo", remap = false)
public abstract class HusbandryMoodScriptMixin {
    @Shadow @Final public String location;
    @Shadow public String[] lines;

    @Inject(method = "preload(Ldev/latvian/mods/kubejs/script/ScriptSource;)V", at = @At("RETURN"), require = 1)
    private void sunlit$correctMoodReport(ScriptSource source, CallbackInfo ci) {
        lines = HusbandryMoodScript.apply(location, lines);
    }
}
