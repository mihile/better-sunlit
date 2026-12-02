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
    private static final String ANIMAL_BASE = "server_scripts:entities/animalBase.js";
    private static final String CACHE_UPDATE = "  if (global.compareDay(day, data.getInt(\"ageLastSetMood\"), 1)) {";
    private static final String DISPLAY_ARGS = "  color\n) => {\n  const nameColor";
    private static final String DISPLAY_CALL = "  global.renderUiText(\n    player,\n    server,\n    {\n      animalNameIcons:";
    private static final String DISPLAY_DEBUG = "  debug && debugData(player, level, data, hearts);";

    private static final String PREVIEW = """
            global.betterSunlitPreviewAnimalMood = (level, target, day, disregardPet) =>
              global.getOrFetchMood(level, target, day, null, false, disregardPet, true);
            """;

    private static final String INSPECTION = """
            global.betterSunlitAnimalInspection = (level, target, day) => {
              const data = target.persistentData;
              const name = target.customName || global.getTranslatedEntityName(String(target.type));
              const hearts = Math.min(10, Math.max(0, Math.floor(data.getInt("affection") / 100)));
              const daysSinceFed = day - (data.getInt("ageLastFed") || day - 1);
              let color;
              if (!global.checkEntityTag(target, "society:pet_animal")) {
                if (daysSinceFed > 1) color = "#FF5555";
                else if (daysSinceFed === 1) color = "#FFAA00";
              }
              const mood = global.compareDay(day, data.getInt("ageLastSetMood"), 1)
                ? global.betterSunlitPreviewAnimalMood(level, target, day, true)
                : data.getInt("lastMood");
              let display;
              checkAnimal(null, level, null, data, name, mood, hearts, color,
                (_player, _server, messages) => { display = messages; });
              return display;
            };
            """;

    private HusbandryMoodScript() {}

    public static String[] apply(String location, String[] lines) {
        if (SCANNER.equals(location)) {
            if (Arrays.stream(lines).anyMatch(line -> line.contains("better_sunlit:animal_mood_request"))) return lines;
            return (String.join("\n", lines) + "\n\n" + PreviewDriver.TEXT).split("\n", -1);
        }
        if (ANIMAL_BASE.equals(location)) {
            String source = String.join("\n", lines);
            if (!occursOnce(source, DISPLAY_ARGS) || !occursOnce(source, DISPLAY_CALL)
                    || !occursOnce(source, DISPLAY_DEBUG)) return lines;
            return (source.replace(DISPLAY_ARGS, "  color,\n  renderUi\n) => {\n  const nameColor")
                    .replace(DISPLAY_CALL, DISPLAY_CALL.replace("global.renderUiText", "(renderUi || global.renderUiText)"))
                    .replace(DISPLAY_DEBUG, "  if (!renderUi) " + DISPLAY_DEBUG.strip())
                    + "\n\n" + INSPECTION).split("\n", -1);
        }
        if (!SCRIPT.equals(location)) return lines;
        String source = String.join("\n", lines);
        if (!occursOnce(source, CACHE_UPDATE) || !occursOnce(source, HEADER)) return lines;
        return (source.replace(HEADER, HEADER.substring(0, HEADER.length() - 1) + ", readOnly)")
                .replace(CACHE_UPDATE, "  if (readOnly) return Math.max(0, 256 - moodDebuffs);\n" + CACHE_UPDATE)
                + "\n\n" + PREVIEW).split("\n", -1);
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
