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
        check(revised != source, "The installed calculation must expose a read-only mood");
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
                  text.gold = text.red = text.green = text.darkRed = text.gray = text.noColor = function() { return text; };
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
                check(global.getOrFetchMood(level, target, 20, player, true) === 64, 'Keep the cached production mood');
                check(messages.length === 1 && messages[0].translate === 'society.husbandry.mood.final_mood',
                    'Keep the original right-click debug text');
                check(data.ageLastSetMood === 20, 'A same-day check must keep the production cache');

                messages = [];
                data.ageLastPet = 0;
                data.ageLastFed = 0;
                level.raining = true;
                global.getAnimalIsNotCramped = function() { return false; };
                check(global.getOrFetchMood(level, target, 21, player, true) === 0, 'A new day keeps the native floor');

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
                check(global.betterSunlitPreviewAnimalMood(level, target, 24, false) === 160,
                    'Preview uses the current calculation when the day changes');
                check(messages.length === 0, 'Hovering must not send debug lines');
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
                var BlockEvents = {rightClicked: function() {}};
                var vanillaPaint;
                global.renderUiText = function(p, s, paint) { vanillaPaint = paint; };
                global.getTranslatedEntityName = function(key) { return message({translate: key}); };
                var NetworkEvents = { dataReceived: function(channel, callback) { received = callback; }};
                var PlayerEvents = { loggedOut: function(callback) { logOut = callback; }};
                """, "Scanner fixture declarations", 1, null);
        cx.evaluateString(scope, String.join("\n", withPreview), scanner, 1, null);
        String base = "server_scripts:entities/animalBase.js";
        String[] baseSource = Files.readAllLines(Path.of("minecraft/kubejs/server_scripts/entities/animalBase.js"))
                .toArray(String[]::new);
        String[] baseWithInspection = HusbandryMoodScript.apply(base, baseSource);
        check(baseWithInspection != baseSource && HusbandryMoodScript.apply(base, baseWithInspection) == baseWithInspection,
                "Hook Society's checkAnimal painter exactly once");
        cx.evaluateString(scope, String.join("\n", baseWithInspection), base, 1, null);
        Object entities = cx.evaluateString(scope, """
                check(originalScannerRegistrations === 2 && !!received, 'Register both actions');
                function mob(id, x, isAnimal) {
                  return { getId: function() { return id; }, getUuid: function() { return 'uuid-' + id; },
                    x: x, y: 0, z: 0, type: 'minecraft:cow', isAnimal: isAnimal,
                    isAlive: function() { return true; }, getPos: function() { return {}; },
                    persistentData: data };
                }
                [mob(3, 3, true), mob(4, 8, true), mob(8, 13, true), mob(9, 2, false)];
                """, "Animal fixture", 1, null);
        var nativeAnimals = new java.util.ArrayList<>((java.util.List<?>) entities);
        dev.latvian.mods.rhino.ScriptableObject.putProperty(scope, "near", Context.javaToJS(cx, nativeAnimals, scope), cx);
        cx.evaluateString(scope, """
                data.affection = 675;
                var name = global.getTranslatedEntityName('minecraft:cow');
                checkAnimal(null, level, null, data, name, 160, 6);
                var sent = [];
                level.dimension = 'minecraft:overworld';
                level.getEntitiesWithin = function() { return near; };
                global.getDay = function() { return 24; };
                global.checkEntityTag = function(entity, tag) { return tag === 'society:husbandry_animal' && entity.isAnimal; };
                var viewer = {
                  getUuid: function() { return 'viewer'; }, isFake: function() { return false; },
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
                check(sent[0].animals[0].mood === 160 && sent[0].focus === 3,
                    'Preserve the nearby mood icons and the focus entity');
                var paint = sent[0].inspection;
                check(paint.affection.text === '§c' + '❤'.repeat(6) + '§0' + '❤'.repeat(4),
                    'The heart row uses Society affection, independent of the mood score');
                check(JSON.stringify(paint) === JSON.stringify(vanillaPaint),
                    'Hover uses precisely the same text, color, and layout as a right-click');
                check(!sent[0].detail, 'No debug score or production comparison goes to the client');
                check(data.ageLastSetMood === 22 && data.lastMood === 344,
                    'Sending a preview must keep the daily production cache intact');
                received(request);
                check(sent.length === 1, 'Rate-limit repeated requests in the same tick');
                logOut({player: viewer});
                """, "Animal mood packet checks", 1, null);
        System.out.println("PASS: husbandry hover uses Society's original affection display without changing the production cache");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
