package dev.sunlit.fishvisuals.mixin;

import dev.latvian.mods.kubejs.bindings.TextWrapper;
import dev.sunlit.bettersunlit.client.HusbandryToasts;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.TextColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.client.painter.PainterObjectStorage", remap = false)
public abstract class PainterHusbandryToastMixin {
    @ModifyVariable(method = "handle(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("HEAD"),
            argsOnly = true, remap = false)
    private CompoundTag sunlit$showHusbandryToast(CompoundTag updates) {
        CompoundTag message = updates.m_128469_("husbandryMessage");
        if (!message.m_128441_("text") || message.m_128471_("remove")) return updates;
        TextColor color = TextColor.m_131268_(message.m_128461_("color"));
        if (!HusbandryToasts.show(TextWrapper.of(message.m_128423_("text")),
                color == null ? 0xFFFFFF : color.m_131265_())) {
            return updates;
        }
        CompoundTag remaining = updates.m_6426_();
        remaining.m_128473_("husbandryMessage");
        remaining.m_128473_("husbandryMessageShadow");
        return remaining;
    }
}
