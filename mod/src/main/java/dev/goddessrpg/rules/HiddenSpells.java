package dev.goddessrpg.rules;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Which shapes are hidden spells, from {@code data/goddessrpg/hidden_spells/<id>.json}: shape to id, and what each does
 * beyond its parts.
 */
public record HiddenSpells(Map<Shape, String> byShape, Map<Shape, Boost> boosts) {
    public static final HiddenSpells NONE = new HiddenSpells(Map.of());

    /** Added to the numbers of the form and its traits: more foes pierced, a wider burst or area, blast and chain. */
    public record Boost(int pierceFoes, double radius, double blastRadius, double arcRange) {
        public static final Boost NONE = new Boost(0, 0, 0, 0);

        static final Codec<Boost> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 100).optionalFieldOf("pierce_foes", 0).forGetter(Boost::pierceFoes),
                Codec.doubleRange(0, 16).optionalFieldOf("radius", 0.0).forGetter(Boost::radius),
                Codec.doubleRange(0, 16).optionalFieldOf("blast_radius", 0.0).forGetter(Boost::blastRadius),
                Codec.doubleRange(0, 32).optionalFieldOf("arc_range", 0.0).forGetter(Boost::arcRange)
        ).apply(i, Boost::new));
    }

    public HiddenSpells {
        byShape = Map.copyOf(byShape);
        boosts = Map.copyOf(boosts);
    }

    public HiddenSpells(Map<Shape, String> byShape) {
        this(byShape, Map.of());
    }

    public Optional<String> idOf(Shape shape) {
        return Optional.ofNullable(byShape.get(shape));
    }

    public Boost boostOf(Shape shape) {
        return boosts.getOrDefault(shape, Boost.NONE);
    }

    private record Entry(String id, Shape shape, Boost boost) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Shape.CODEC.fieldOf("shape").forGetter(Entry::shape),
                Boost.CODEC.fieldOf("boost").forGetter(Entry::boost)
        ).apply(i, Entry::new));
    }

    /** For sending the whole list to clients. */
    public static final Codec<HiddenSpells> CODEC = Entry.CODEC.listOf().xmap(l -> {
        Map<Shape, String> ids = new HashMap<>();
        Map<Shape, Boost> boosts = new HashMap<>();
        l.forEach(e -> {
            ids.put(e.shape(), e.id());
            boosts.put(e.shape(), e.boost());
        });
        return new HiddenSpells(ids, boosts);
    }, h -> h.byShape().entrySet().stream().map(e -> new Entry(e.getValue(), e.getKey(), h.boostOf(e.getKey()))).toList());

    private record File(Shape shape, Boost boost) {
        static final Codec<File> CODEC = RecordCodecBuilder.create(i -> i.group(
                MapCodec.assumeMapUnsafe(Shape.CODEC).forGetter(File::shape),
                Boost.CODEC.optionalFieldOf("boost", Boost.NONE).forGetter(File::boost)
        ).apply(i, File::new));
    }

    /** Broken files and a second file for the same shape are reported and left out; ids are taken in name order. */
    public static HiddenSpells parse(Map<String, JsonElement> files, Consumer<String> errors) {
        Map<Shape, String> ids = new HashMap<>();
        Map<Shape, Boost> boosts = new HashMap<>();
        files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(f ->
                File.CODEC.parse(JsonOps.INSTANCE, f.getValue())
                        .ifError(err -> errors.accept(f.getKey() + ": " + err.message()))
                        .ifSuccess(file -> {
                            String first = ids.putIfAbsent(file.shape(), f.getKey());
                            if (first != null) {
                                errors.accept(f.getKey() + ": same combination as " + first);
                            } else {
                                boosts.put(file.shape(), file.boost());
                            }
                        }));
        return new HiddenSpells(ids, boosts);
    }
}
