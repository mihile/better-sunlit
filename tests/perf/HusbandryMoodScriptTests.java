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
                  of: function(json) { return message(JSON.parse(json)); },
                  translatable: function(key) { return message({translate: key}); }
                };
                function message(text) {
                  text.gold = text.red = text.green = text.darkRed = function() { return text; };
                  text.toJson = function() { return JSON.stringify(text); };
                  return text;
                }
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

                messages = [];
                data.ageLastFed = 24;
                data.ageLastPet = 24;
                data.ageLastBoosted = 0;
                data.clockwork = false;
                global.getAnimalIsNotCramped = function(entity, radius, glow) {
                  check(!glow, 'A preview must never apply glowing to nearby animals');
                  return false;
                };
                check(global.betterSunlitPreviewAnimalMood(level, target, 24, player.tell) === 160,
                    'Preview uses the current calculation when the day changes');
                check(moodLine('current').with[0] === '160' && !moodLine('production'),
                    'Read-only inspection returns the correct new-day report');
                check(data.ageLastSetMood === 22 && data.lastMood === 344,
                    'Hovering must not write any daily production state');
                """, "Mood regression checks", 1, null);

        String scanner = "server_scripts:entities/animalMoodScanner.js";
        String[] scannerSource = Files.readAllLines(Path.of("minecraft/kubejs/server_scripts/entities/animalMoodScanner.js"))
                .toArray(String[]::new);
        String[] withPreview = HusbandryMoodScript.apply(scanner, scannerSource);
        check(withPreview != scannerSource && HusbandryMoodScript.apply(scanner, withPreview) == withPreview,
                "Supply the preview responder just once");
        cx.evaluateString(scope, """
                var originalScannerRegistrations = 0, received = null, logOut = null;
                var console = {info: function() {}};
                var ItemEvents = {entityInteracted: function() { originalScannerRegistrations++; }};
                var NetworkEvents = { dataReceived: function(channel, callback) { received = callback; }};
                var PlayerEvents = { loggedOut: function(callback) { logOut = callback; }};
                """, "Scanner fixture declarations", 1, null);
        cx.evaluateString(scope, String.join("\n", withPreview), scanner, 1, null);
        Object entities = cx.evaluateString(scope, """
                check(originalScannerRegistrations === 1 && !!received, 'Register both actions');
                function mob(id, x, isAnimal) {
                  return { getId: function() { return id; }, getUUID: function() { return 'uuid-' + id; },
                    x: x, y: 0, z: 0, type: 'minecraft:cow', isAnimal: isAnimal,
                    isAlive: function() { return true; }, getPos: function() { return {}; },
                    persistentData: data };
                }
                [mob(3, 3, true), mob(4, 8, true), mob(8, 13, true), mob(9, 2, false)];
                """, "Animal fixture", 1, null);
        var nativeAnimals = new java.util.ArrayList<>((java.util.List<?>) entities);
        dev.latvian.mods.rhino.ScriptableObject.putProperty(scope, "near", Context.javaToJS(cx, nativeAnimals, scope), cx);
        cx.evaluateString(scope, """
                var sent = [];
                level.dimension = 'minecraft:overworld';
                level.getEntitiesWithin = function() { return near; };
                global.getDay = function() { return 24; };
                global.checkEntityTag = function(entity, tag) { return tag === 'society:husbandry_animal' && entity.isAnimal; };
                var viewer = {
                  getUUID: function() { return 'viewer'; }, isFake: function() { return false; },
                  isSpectator: function() { return false; }, age: 40, mainHandItem: {id: 'minecraft:air'},
                  offHandItem: {id: 'minecraft:air'}, level: level, x: 0, y: 0, z: 0,
                  boundingBox: {inflate: function() { return {}; }},
                  sendData: function(channel, value) { sent.push(value); }
                };
                var request = { player: viewer, data: {getInt: function(key) { return key === 'target' ? 3 : 7; }}};
                received(request);
                check(!sent.length, 'Ignore a request without the scanner');
                viewer.offHandItem.id = 'society:mood_scanner';
                received(request);
                check(sent.length === 1 && sent[0].animals.length === 2 && sent[0].session === 7,
                    'Return only eligible nearby animals for this scanner session');
                check(sent[0].animals[0].mood === 160 && sent[0].focus === 3 && sent[0].detail.length > 0,
                    'Share the live mood and the right-click report for the aimed animal');
                check(data.ageLastSetMood === 22 && data.lastMood === 344,
                    'Sending a preview must keep the daily production cache intact');
                received(request);
                check(sent.length === 1, 'Rate-limit repeated requests in the same tick');
                logOut({player: viewer});
                """, "Animal mood packet checks", 1, null);
        System.out.println("PASS: husbandry scanner reports current conditions and cached production mood");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
