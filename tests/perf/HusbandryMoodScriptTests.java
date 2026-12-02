package dev.sunlit.bettersunlit.husbandry;

import dev.latvian.mods.rhino.Context;
import dev.sunlit.bettersunlit.inline.EntryMixinPlugin;

import java.nio.file.Files;
import java.nio.file.Path;

public final class HusbandryMoodScriptTests {
    private static final String LOCATION = "startup_scripts:globalAnimalHandlers.js";

    public static void main(String[] args) throws Exception {
        var plugin = new EntryMixinPlugin();
        String mixin = "dev.sunlit.fishvisuals.mixin.HusbandryMoodScriptMixin";
        check(plugin.canApplyGate("dev.latvian.mods.kubejs.script.ScriptFileInfo", mixin),
                "The installed KubeJS preloader must enable the mood correction");

        String[] source = Files.readAllLines(Path.of("minecraft/kubejs/startup_scripts/globalAnimalHandlers.js"))
                .toArray(String[]::new);
        check(HusbandryMoodScript.apply("server_scripts:other.js", source) == source,
                "Unrelated scripts must be left alone");
        String[] revised = HusbandryMoodScript.apply(LOCATION, source);
        check(revised != source, "The installed Society mood report must be replaced");
        check(HusbandryMoodScript.apply(LOCATION, revised) == revised, "The replacement must run once");

        // Execute the real script using the installed Rhino, with no world or Forge launch.
        Context cx = Context.enter();
        var scope = cx.initStandardObjects();
        cx.evaluateString(scope, "var global = {};", "Fixture globals", 1, null);
        cx.evaluateString(scope, String.join("\n", revised), LOCATION, 1, null);
        cx.evaluateString(scope, """
                function check(ok, message) { if (!ok) throw new Error(message); }
                var Text = {
                  of: function(json) { return JSON.parse(json); },
                  translatable: function() { return {gold: neutral, red: neutral, green: neutral, darkRed: neutral}; }
                };
                function neutral() { return {}; }
                var NBT = {stringTag: function(json) { return json; }};
                var messages = [];
                var player = {tell: function(text) { messages.push(text); }};
                var data = {
                  ageLastSetMood: 20, ageLastPet: 20, ageLastFed: 20, lastMood: 64,
                  getInt: function(key) { return this[key] || 0; }
                };
                var target = {type: 'test:cow', persistentData: data, getPos: function() { return {}; }};
                var level = {raining: false, canSeeSky: function() { return true; }};
                global.checkEntityTag = function() { return false; };
                global.tierTwoHusbandryAnimals = [];
                global.tierThreeHusbandryAnimals = [];
                global.coldMobs = [];
                global.compareDay = function(day, before, delta) { return day < before || day - before >= delta; };
                global.getSeasonFromBiome = function() { return 'spring'; };
                global.getAnimalIsNotCramped = function() { return true; };
                function moodLine(kind) {
                  return messages.find(function(line) {
                    return line.translate === 'better_sunlit.husbandry.mood.' + kind;
                  });
                }

                check(global.getOrFetchMood(level, target, 20, player, true) === 64, 'Keep the cached production mood');
                check(moodLine('current').with[0] === '256', 'Display mood from current conditions');
                check(moodLine('production').with[0] === '64', 'Show production mood when different');
                check(moodLine('production').fallback.indexOf('%s') >= 0, 'Provide fallback text for other clients');
                check(data.ageLastSetMood === 20, 'An inspection must not advance a same-day cache');

                messages = [];
                data.ageLastPet = 0;
                data.ageLastFed = 0;
                level.raining = true;
                global.getAnimalIsNotCramped = function() { return false; };
                check(global.getOrFetchMood(level, target, 21, player, true) === 0, 'A new day keeps the native floor');
                check(moodLine('current').with[0] === '0', 'Display the actual lower bound');
                check(!moodLine('production'), 'Single line when current and applied mood are identical');

                messages = [];
                data.ageLastPet = 22;
                data.ageLastFed = 22;
                data.ageLastBoosted = 21;
                data.clockwork = true;
                level.raining = false;
                global.getAnimalIsNotCramped = function() { return true; };
                check(global.getOrFetchMood(level, target, 22, player, false) === 344, 'Leave working mood boosts intact');
                check(messages.length === 0, 'Ordinary production must remain silent');
                """, "Mood regression checks", 1, null);
        System.out.println("PASS: husbandry scanner reports current conditions and cached production mood");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
