package dev.sunlit.bettersunlit.client;

import dev.sunlit.bettersunlit.client.SlimeMoodVisuals.Mood;
import dev.sunlit.bettersunlit.client.SlimeMoodVisuals.MoodState;
import dev.sunlit.bettersunlit.inline.EntryMixinPlugin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class SlimeMoodVisualTests {
    public static void main(String[] args) {
        var plugin = new EntryMixinPlugin();
        String mixin = "dev.sunlit.fishvisuals.mixin.SplendidSlimeMoodMixin";
        check(plugin.canApplyGate("io.github.chakyl.splendidslimes.entity.SplendidSlime", mixin),
                "The installed Splendid Slimes must enable the client mixin");
        check(!plugin.canApplyGate("example.AbsentSlime", mixin),
                "The optional target must be skipped if absent");

        String jadeMixin = "dev.sunlit.fishvisuals.mixin.SplendidSlimeJadeMoodMixin";
        check(plugin.canApplyGate("io.github.chakyl.splendidslimes.jade.SlimeInfoComponentProvider", jadeMixin),
                "The installed Splendid Slimes and Jade must enable the tooltip heart");
        var font = new ResourceLocation("better_sunlit", "slime_mood");
        var keys = new String[] { "happy", "neutral", "sad", "furious" };
        for (int i = 0; i < keys.length; i++) {
            Component icon = SlimeMoodVisuals.moodIcon(Component.m_237115_("entity.splendid_slimes." + keys[i]));
            check(icon == Mood.values()[i].icon && icon.m_7383_().m_131192_().equals(font),
                    "Jade and the head display must share the same heart: " + keys[i]);
            check(icon.getString().equals(String.valueOf((char) (0xE100 + i))), "Expected exact bitmap glyph");
            check(icon.m_7383_().m_131135_() != null, "The tooltip theme must not tint the heart");
        }
        Component wild = Component.m_237115_("entity.splendid_slimes.wild");
        check(SlimeMoodVisuals.moodIcon(wild) == wild, "Keep unrelated tooltip text");

        check(mood(50) == Mood.FURIOUS && mood(51) == Mood.SAD, "Furious threshold");
        check(mood(300) == Mood.SAD && mood(301) == Mood.NEUTRAL, "Sad threshold");
        check(mood(599) == Mood.NEUTRAL && mood(600) == Mood.HAPPY, "Happy threshold");

        var state = new MoodState();
        sample(state, 500, 1);
        sample(state, 0, 2);
        check(state.pulseDirection(2) == 0, "Initial server sync must be quiet");
        sample(state, -50, 10);
        sample(state, 0, 11);
        check(state.pulseDirection(11) == 0, "A negative floor correction must be quiet");
        sample(state, 25, 20);
        sample(state, 50, 25);
        check(state.pulseDirection(25) == 1 && state.pulseAge(25, 0.5F) == 5.5F,
                "Further gains must not restart a visible gain pulse");
        check(state.pulseDirection(44) == 0, "A pulse must expire");
        sample(state, 25, 45);
        check(state.pulseDirection(45) == -1, "A loss must emit a negative pulse");
        sample(state, 50, 46);
        check(state.pulseDirection(46) == 1 && state.pulseAge(46, 0.0F) == 0.0F,
                "A direction change must replace the previous pulse");

        var full = new MoodState();
        sample(full, 970, 1);
        sample(full, 1060, 20);
        check(full.pulseDirection(20) == 1, "A gain can reach the ceiling");
        sample(full, 999, 50);
        check(full.pulseDirection(50) == 0, "The native overflow correction must be quiet");
        sample(full, 949, 51);
        check(full.pulseDirection(51) == -1, "A real loss near the ceiling must still show");

        check(SlimeMoodVisuals.pulseOpacity(0.0F) == 0.0F
                && SlimeMoodVisuals.pulseOpacity(3.0F) == 1.0F
                && SlimeMoodVisuals.pulseOpacity(16.0F) == 1.0F
                && SlimeMoodVisuals.pulseOpacity(20.0F) == 0.5F
                && SlimeMoodVisuals.pulseOpacity(24.0F) == 0.0F, "Pulse fade envelope");
        System.out.println("SlimeMoodVisualTests: passed");
    }

    private static Mood mood(int happiness) {
        return Mood.fromHappiness(happiness, 600, 300, 50);
    }

    private static void sample(MoodState state, int happiness, int tick) {
        state.observe(happiness, 1000, mood(happiness), tick);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
