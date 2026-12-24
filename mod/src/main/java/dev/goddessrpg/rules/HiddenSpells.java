package dev.goddessrpg.rules;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/** Which shapes are hidden spells: shape to id, from {@code data/goddessrpg/hidden_spells/<id>.json}. */
public record HiddenSpells(Map<Shape, String> byShape) {
    public static final HiddenSpells NONE = new HiddenSpells(Map.of());

    public HiddenSpells {
        byShape = Map.copyOf(byShape);
    }

    public Optional<String> idOf(Shape shape) {
        return Optional.ofNullable(byShape.get(shape));
    }

    /** Broken files and a second file for the same shape are reported and left out; ids are taken in name order. */
    public static HiddenSpells parse(Map<String, JsonElement> files, Consumer<String> errors) {
        Map<Shape, String> out = new HashMap<>();
        files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(f ->
                Shape.CODEC.parse(JsonOps.INSTANCE, f.getValue())
                        .resultOrPartial(err -> errors.accept(f.getKey() + ": " + err))
                        .ifPresent(shape -> {
                            String first = out.putIfAbsent(shape, f.getKey());
                            if (first != null) {
                                errors.accept(f.getKey() + ": same combination as " + first);
                            }
                        }));
        return new HiddenSpells(out);
    }
}
