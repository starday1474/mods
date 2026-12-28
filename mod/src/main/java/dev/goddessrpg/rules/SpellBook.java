package dev.goddessrpg.rules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** A player's own spells, in the order they were made, and the ids of the hidden spells they have found. Immutable. */
public record SpellBook(List<Saved> saved, Set<String> discovered) {
    public static final int MAX_SAVED = 12;
    public static final int MAX_NAME = 16;
    public static final SpellBook EMPTY = new SpellBook(List.of(), Set.of());

    /** {@code name}: what the player called it, empty when they did not. */
    public record Saved(SpellRecipe recipe, String name) {}

    private record Raw(String recipe, String name) {
        static final Codec<Raw> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("recipe").forGetter(Raw::recipe),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Raw::name)
        ).apply(i, Raw::new));
    }

    /**
     * Recipes are kept as their key. One that no longer exists (a part was removed from the mod) is dropped by itself;
     * failing would take the player's whole character with it.
     */
    public static final Codec<SpellBook> CODEC = RecordCodecBuilder.create(i -> i.group(
            Raw.CODEC.listOf().optionalFieldOf("saved", List.of()).xmap(
                    raws -> raws.stream().flatMap(r -> SpellRecipe.parse(r.recipe()).map(x -> new Saved(x, r.name())).stream()).toList(),
                    saved -> saved.stream().map(s -> new Raw(s.recipe().key(), s.name())).toList())
                    .forGetter(SpellBook::saved),
            Codec.STRING.listOf().optionalFieldOf("discovered", List.of()).xmap(Set::copyOf, s -> s.stream().sorted().toList())
                    .forGetter(SpellBook::discovered)
    ).apply(i, SpellBook::new));

    public SpellBook {
        saved = List.copyOf(saved);
        discovered = Set.copyOf(discovered);
    }

    public Optional<Saved> find(String key) {
        return saved.stream().filter(s -> s.recipe().key().equals(key)).findFirst();
    }

    /** Adds the spell, or renames it when it is there already. */
    public SpellBook with(SpellRecipe recipe, String name) {
        List<Saved> next = new ArrayList<>(saved);
        Saved made = new Saved(recipe, cleanName(name));
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i).recipe().equals(recipe)) {
                next.set(i, made);
                return new SpellBook(next, discovered);
            }
        }
        next.add(made);
        return new SpellBook(next, discovered);
    }

    public SpellBook without(String key) {
        return new SpellBook(saved.stream().filter(s -> !s.recipe().key().equals(key)).toList(), discovered);
    }

    public SpellBook withDiscovered(String id) {
        Set<String> next = new HashSet<>(discovered);
        next.add(id);
        return new SpellBook(saved, next);
    }

    /** Whether this is a hidden spell the player has not found yet: its numbers and name must not be shown. */
    public boolean mystery(HiddenSpells hidden, SpellRecipe.Shape shape) {
        return hidden.idOf(shape).filter(id -> !discovered.contains(id)).isPresent();
    }

    /** One line without formatting codes or control characters, at most {@link #MAX_NAME} characters. */
    public static String cleanName(String name) {
        String s = name.codePoints().filter(c -> c != 0xA7 && !Character.isISOControl(c))
                .limit(MAX_NAME * 4L).collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString().strip();
        int n = s.codePointCount(0, s.length());
        return n <= MAX_NAME ? s : s.substring(0, s.offsetByCodePoints(0, MAX_NAME)).strip();
    }
}
