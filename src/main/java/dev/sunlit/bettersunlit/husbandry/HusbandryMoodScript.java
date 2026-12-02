package dev.sunlit.bettersunlit.husbandry;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Supplies the read-only preview from the installed Society mood calculation. */
public final class HusbandryMoodScript {
    private static final String SCRIPT = "startup_scripts:globalAnimalHandlers.js";
    private static final String SCANNER = "server_scripts:entities/animalMoodScanner.js";
    private static final String HEADER = "global.getOrFetchMood = (level, target, day, player, debugMood, disregardPet)";
    private static final String CRAMPED_CHECK = "global.getAnimalIsNotCramped(target, 1.1, debugMood)";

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
              if (readOnly) return currentMood;
              if (refreshMood) {
                data.lastMood = currentMood;
                data.ageLastSetMood = day;
              }
              return data.lastMood;
            """;

    private static final String PREVIEW = """
            global.betterSunlitPreviewAnimalMood = (level, target, day, tell) => {
              var receiver = tell ? { tell: tell } : null;
              return global.getOrFetchMood(level, target, day, receiver, !!tell, false, true);
            };
            """;

    private HusbandryMoodScript() {}

    public static String[] apply(String location, String[] lines) {
        if (SCANNER.equals(location)) {
            if (Arrays.stream(lines).anyMatch(line -> line.contains("better_sunlit:animal_mood_request"))) return lines;
            return (String.join("\n", lines) + "\n\n" + PreviewDriver.TEXT).split("\n", -1);
        }
        if (!SCRIPT.equals(location)) return lines;
        String source = String.join("\n", lines);
        if (!occursOnce(source, ORIGINAL) || !occursOnce(source, HEADER) || !occursOnce(source, CRAMPED_CHECK)) return lines;
        return (source.replace(HEADER, HEADER.substring(0, HEADER.length() - 1) + ", readOnly)")
                .replace(CRAMPED_CHECK, "global.getAnimalIsNotCramped(target, 1.1, debugMood && !readOnly)")
                .replace(ORIGINAL, REVISED) + "\n\n" + PREVIEW).split("\n", -1);
    }

    private static boolean occursOnce(String source, String fragment) {
        int first = source.indexOf(fragment);
        return first >= 0 && source.indexOf(fragment, first + fragment.length()) == -1;
    }

    private static final class PreviewDriver {
        private static final String TEXT = load();
        private static String load() {
            try (var in = HusbandryMoodScript.class.getResourceAsStream("/assets/better_sunlit/scripts/animalMoodPreview.js")) {
                if (in == null) throw new IllegalStateException("Missing bundled animal mood script");
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }
    }
}
