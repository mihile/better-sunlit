package dev.sunlit.fishvisuals.mixin;

import dev.latvian.mods.kubejs.bindings.TextWrapper;
import dev.latvian.mods.kubejs.client.painter.Painter;
import dev.sunlit.bettersunlit.client.HusbandryToasts;
import dev.sunlit.bettersunlit.client.PainterHusbandryVisual;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.client.painter.PainterObjectStorage", remap = false)
public abstract class PainterHusbandryToastMixin {
    @Shadow @Final public Painter painter;

    @ModifyVariable(method = "handle(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("HEAD"),
            argsOnly = true, remap = false)
    private CompoundTag sunlit$showHusbandryToast(CompoundTag updates) {
        CompoundTag message = updates.m_128469_("husbandryMessage");
        if (!"text".equals(message.m_128461_("type")) || !message.m_128441_("text") || message.m_128471_("remove")
                || !HusbandryToasts.isHusbandry(TextWrapper.of(message.m_128423_("text")))) {
            return updates;
        }
        CompoundTag shadow = updates.m_128469_("husbandryMessageShadow");
        HusbandryToasts.show(new PainterHusbandryVisual(painter, message, shadow));
        CompoundTag remaining = updates.m_6426_();
        remaining.m_128473_("husbandryMessage");
        remaining.m_128473_("husbandryMessageShadow");
        return remaining;
    }
}
