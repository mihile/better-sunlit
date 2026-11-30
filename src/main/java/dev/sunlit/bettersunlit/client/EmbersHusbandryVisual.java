package dev.sunlit.bettersunlit.client;

import net.minecraft.client.gui.GuiGraphics;
import net.tysontheember.emberstextapi.immersivemessages.api.ImmersiveMessage;

public record EmbersHusbandryVisual(ImmersiveMessage message) implements HusbandryToasts.NativeVisual {
    private static ImmersiveMessage rendering;
    private static float opacity;

    @Override
    public void draw(GuiGraphics graphics, float partialTick, float alpha) {
        rendering = message;
        opacity = alpha;
        try {
            message.render(graphics);
        } finally {
            rendering = null;
        }
    }

    public static float opacityFor(Object message) {
        return message == rendering ? opacity : Float.NaN;
    }
}
