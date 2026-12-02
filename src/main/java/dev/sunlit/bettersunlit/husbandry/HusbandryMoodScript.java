package dev.sunlit.bettersunlit.husbandry;

/** Updates the scanner report in the installed Society script before Rhino compiles it. */
public final class HusbandryMoodScript {
    private static final String SCRIPT = "startup_scripts:globalAnimalHandlers.js";

    private static final String ORIGINAL = """
              if (debugMood) {
                if (baseDebuffs > 0) player.tell(Text.translatable("society.husbandry.mood.total_debuffs", Number(baseDebuffs)).darkRed());
                player.tell(Text.translatable("society.husbandry.mood.final_mood", Number(256 - moodDebuffs)).gray());
              }
              if (global.compareDay(day, data.getInt("ageLastSetMood"), 1)) {
                data.lastMood = Math.max(0, 256 - moodDebuffs);
                data.ageLastSetMood = day;
              }
              return data.lastMood;
            """;

    private static final String REVISED = """
              const currentMood = Math.max(0, 256 - moodDebuffs);
              const refreshMood = global.compareDay(day, data.getInt("ageLastSetMood"), 1);
              if (debugMood) {
                if (baseDebuffs > 0) player.tell(Text.translatable("society.husbandry.mood.total_debuffs", Number(baseDebuffs)).darkRed());
                var tellMood = (key, fallback, value, color) => {
                  player.tell(Text.of(NBT.stringTag(JSON.stringify({
                    translate: key, fallback: fallback, with: [String(value)], color: color
                  }))));
                };
                tellMood("better_sunlit.husbandry.mood.current", "Mood under current conditions: %s", currentMood, "gray");
                var activeMood = Number(data.lastMood);
                if (!refreshMood && Number.isFinite(activeMood) && activeMood !== currentMood) {
                  tellMood("better_sunlit.husbandry.mood.production", "Mood used for today's production: %s", activeMood, "yellow");
                }
              }
              if (refreshMood) {
                data.lastMood = currentMood;
                data.ageLastSetMood = day;
              }
              return data.lastMood;
            """;

    private HusbandryMoodScript() {}

    public static String[] apply(String location, String[] lines) {
        if (!SCRIPT.equals(location)) return lines;
        String source = String.join("\n", lines);
        int start = source.indexOf(ORIGINAL);
        if (start < 0 || source.indexOf(ORIGINAL, start + ORIGINAL.length()) >= 0) return lines;
        return source.replace(ORIGINAL, REVISED).split("\n", -1);
    }
}
