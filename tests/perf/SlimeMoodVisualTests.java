package dev.sunlit.bettersunlit.client;

import dev.sunlit.bettersunlit.client.SlimeMoodVisuals.Mood;
import dev.sunlit.bettersunlit.client.SlimeMoodVisuals.MoodState;
import dev.sunlit.bettersunlit.inline.EntryMixinPlugin;

public final class SlimeMoodVisualTests {
    public static void main(String[] args) throws ReflectiveOperationException {
        checkReloadedSlime();
        var plugin = new EntryMixinPlugin();
        String mixin = "dev.sunlit.fishvisuals.mixin.SplendidSlimeMoodMixin";
        check(plugin.canApplyGate("io.github.chakyl.splendidslimes.entity.SplendidSlime", mixin),
                "The installed Splendid Slimes must enable the client mixin");
        check(!plugin.canApplyGate("example.AbsentSlime", mixin),
                "The optional target must be skipped if absent");

        check(Mood.HAPPY.textureFrame == 0 && Mood.NEUTRAL.textureFrame == 1
                && Mood.SAD.textureFrame == 2 && Mood.FURIOUS.textureFrame == 3,
                "The four mood states match the original texture strip order");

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

        check(SlimeMoodVisuals.STATUS_RANGE == 16.0D, "Status range must match 16-block harvest/pulse range");
        var renderSeeded = new MoodState();
        sample(renderSeeded, 200, 10);
        check(renderSeeded.currentMood() == Mood.SAD && renderSeeded.pulseDirection(10) == 0,
                "Render-seeded state must show current mood without emitting a fake pulse");
        renderSeeded.syncMood(Mood.HAPPY);
        check(renderSeeded.currentMood() == Mood.HAPPY && renderSeeded.pulseDirection(10) == 0,
                "Render-time mood refresh must update displayed icon without disturbing pulse state");
        sample(renderSeeded, 700, 20);
        check(renderSeeded.pulseDirection(20) == 1,
                "Tick-driven pulse detection must still trigger after render-time mood sync");
        System.out.println("SlimeMoodVisualTests: passed");
    }

    @SuppressWarnings("unchecked")
    private static void checkReloadedSlime() throws ReflectiveOperationException {
        // Minecraft entities compare equal by network ID, even across client tracking lifetimes.
        record EntityKey(int networkId) {}
        var previous = new EntityKey(17);
        var reloaded = new EntityKey(17);
        var field = SlimeMoodVisuals.class.getDeclaredField("MOODS");
        field.setAccessible(true);
        var cache = (java.util.Map<Object, MoodState>) field.get(null);
        try {
            var oldState = cache.computeIfAbsent(previous, ignored -> new MoodState());
            var currentState = cache.computeIfAbsent(reloaded, ignored -> new MoodState());
            check(oldState != currentState && cache.keySet().stream().anyMatch(key -> key == reloaded),
                    "The renderer must track the newly loaded slime with a reused network ID");
        } finally {
            cache.remove(previous);
            cache.remove(reloaded);
        }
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
