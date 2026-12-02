package dev.sunlit.bettersunlit.client;

import dev.sunlit.bettersunlit.client.SlimeMoodVisuals.Mood;
import dev.sunlit.bettersunlit.inline.EntryMixinPlugin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.UUID;

public final class AnimalMoodOverlayTests {
    public static void main(String[] args) {
        var mixin = "dev.sunlit.fishvisuals.mixin.AnimalMoodReplyMixin";
        var plugin = new EntryMixinPlugin();
        check(plugin.canApplyGate("dev.latvian.mods.kubejs.net.SendDataFromServerMessage", mixin),
                "The installed KubeJS reply handler must enable the mixin");

        check(AnimalMoodOverlay.moodFor(63) == Mood.FURIOUS && AnimalMoodOverlay.moodFor(64) == Mood.SAD,
                "Low mood uses the livestock upset boundary");
        check(AnimalMoodOverlay.moodFor(160) == Mood.SAD && AnimalMoodOverlay.moodFor(160.5) == Mood.NEUTRAL,
                "Preserve fractional scores at the content boundary");
        check(AnimalMoodOverlay.moodFor(224) == Mood.NEUTRAL && AnimalMoodOverlay.moodFor(344) == Mood.HAPPY,
                "Boosted mood can exceed the ordinary daily maximum");

        CompoundTag response = new CompoundTag();
        var uuid = UUID.fromString("d790ca74-cc90-4e8b-9669-4b4c47e2f8ce");
        ListTag animals = new ListTag();
        animals.add(animal(3, uuid.toString(), 161.2));
        animals.add(animal(4, uuid.toString(), Double.NaN));
        animals.add(animal(9, "invalid", 256));
        response.m_128365_("animals", animals);
        var lines = new ListTag();
        lines.add(StringTag.m_129297_("{\"translate\":\"better_sunlit.husbandry.mood.current\",\"with\":[\"161.2\"]}"));
        lines.add(StringTag.m_129297_("{bad"));
        response.m_128365_("detail", lines);
        response.m_128405_("focus", 3);

        var data = AnimalMoodOverlay.decode(response, 120);
        check(data.animals().size() == 1 && data.animals().get(3).uuid().equals(uuid)
                && data.animals().get(3).mood() == 161.2, "Only valid scores and identities must decode");
        check(data.focus() == 3 && data.detail().size() == 1 && data.receivedAt() == 120,
                "Keep the authoritative focus line and response time");
        System.out.println("PASS: animal mood preview heart thresholds and reply payloads");
    }

    private static CompoundTag animal(int id, String uuid, double mood) {
        var animal = new CompoundTag();
        animal.m_128405_("id", id);
        animal.m_128359_("uuid", uuid);
        animal.m_128347_("mood", mood);
        return animal;
    }

    private static void check(boolean condition, String failure) {
        if (!condition) throw new AssertionError(failure);
    }
}
