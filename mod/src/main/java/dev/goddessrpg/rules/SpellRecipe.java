package dev.goddessrpg.rules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JavaOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** A player-made spell: what it looks like ({@link Shape}) and how it is cast. */
public record SpellRecipe(Shape shape, Cast cast) {
    public static final int MAX_ELEMENTS = 2;
    public static final int MAX_TRAITS = 2;

    public enum Form { BOLT, ORB, SPEAR, FIELD }

    public enum Element { FIRE, ICE, LIGHTNING }

    public enum Trait { PIERCE, HOMING, EXPLODE, CHAIN }

    public enum Cast { INSTANT, CHANT, CHARGE }

    public static <E extends Enum<E>> Codec<E> codec(Class<E> type) {
        return Codec.STRING.comapFlatMap(s -> {
            for (E e : type.getEnumConstants()) {
                if (id(e).equals(s)) {
                    return DataResult.success(e);
                }
            }
            return DataResult.error(() -> "Unknown " + type.getSimpleName() + ": " + s);
        }, SpellRecipe::id);
    }

    private static final String KEY = "spell/";

    /** Whether a skill slot's content is a player-made spell rather than a skill id. */
    public static boolean isKey(String slot) {
        return slot.startsWith(KEY);
    }

    /** The recipe as one word, such as {@code spell/chant/spear/ice/pierce+chain}; saved and put into skill slots. */
    public String key() {
        return KEY + id(cast) + "/" + shape.key().substring(KEY.length());
    }

    /** The recipe behind a {@link #key()}; empty for anything that is not exactly one. */
    public static Optional<SpellRecipe> parse(String key) {
        String[] p = key.split("/", -1);
        if (p.length != 5) {
            return Optional.empty();
        }
        var cast = codec(Cast.class).parse(JavaOps.INSTANCE, p[1]);
        var form = codec(Form.class).parse(JavaOps.INSTANCE, p[2]);
        var elements = codec(Element.class).listOf().parse(JavaOps.INSTANCE, split(p[3]));
        var traits = codec(Trait.class).listOf().parse(JavaOps.INSTANCE, split(p[4]));
        if (cast.isError() || form.isError() || elements.isError() || traits.isError()) {
            return Optional.empty();
        }
        return new Shape(form.getOrThrow(), elements.getOrThrow(), traits.getOrThrow()).validate().result()
                .map(s -> new SpellRecipe(s, cast.getOrThrow())).filter(r -> r.key().equals(key));
    }

    private static List<String> split(String parts) {
        return parts.isEmpty() ? List.of() : List.of(parts.split("\\+", -1));
    }

    public static String id(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    /**
     * Form, elements and traits; hidden spells are found by this alone. Lists are kept in enum order, so the order the
     * player picked them in does not matter.
     */
    public record Shape(Form form, List<Element> elements, List<Trait> traits) {
        public Shape {
            elements = elements.stream().sorted().toList();
            traits = traits.stream().sorted().toList();
        }

        /** Same for every way of casting it; the cooldown is kept under this name. */
        public String key() {
            return KEY + id(form) + "/" + join(elements) + "/" + join(traits);
        }

        private static String join(List<? extends Enum<?>> parts) {
            return parts.stream().map(SpellRecipe::id).collect(java.util.stream.Collectors.joining("+"));
        }

        private DataResult<Shape> validate() {
            if (elements.isEmpty() || elements.size() > MAX_ELEMENTS) {
                return DataResult.error(() -> "A spell needs 1 to " + MAX_ELEMENTS + " elements: " + elements);
            }
            if (traits.size() > MAX_TRAITS) {
                return DataResult.error(() -> "A spell has at most " + MAX_TRAITS + " traits: " + traits);
            }
            if (new HashSet<>(elements).size() != elements.size() || new HashSet<>(traits).size() != traits.size()) {
                return DataResult.error(() -> "The same part twice: " + elements + traits);
            }
            return DataResult.success(this);
        }

        public static final Codec<Shape> CODEC = RecordCodecBuilder.<Shape>create(i -> i.group(
                codec(Form.class).fieldOf("form").forGetter(Shape::form),
                codec(Element.class).listOf().fieldOf("elements").forGetter(Shape::elements),
                codec(Trait.class).listOf().optionalFieldOf("traits", List.of()).forGetter(Shape::traits)
        ).apply(i, Shape::new)).validate(Shape::validate);
    }

    /** Rejects impossible recipes, so anything read through it is safe to evaluate. */
    public static final Codec<SpellRecipe> CODEC = RecordCodecBuilder.create(i -> i.group(
            // lazy: Shape's own set-up calls back into this class, so it may not be ready here
            Codec.lazyInitialized(() -> Shape.CODEC).fieldOf("shape").forGetter(SpellRecipe::shape),
            codec(Cast.class).fieldOf("cast").forGetter(SpellRecipe::cast)
    ).apply(i, SpellRecipe::new));
}
