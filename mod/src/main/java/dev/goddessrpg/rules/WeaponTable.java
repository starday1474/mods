package dev.goddessrpg.rules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Which proficiency field a weapon trains and which weapon groups it belongs to, from
 * {@code data/goddessrpg/weapon_fields/*.json}. An entry is an Epic Fight weapon category ({@code "sword"}), an item tag
 * ({@code "#simplyswords:swords"}) or an item id ({@code "wom:solar"}); an item beats a tag, a tag beats a category.
 */
public record WeaponTable(Map<String, List<String>> fields, Map<String, List<String>> groups) {
    /** Field name for "a known weapon type that trains nothing". */
    public static final String NONE = "none";
    public static final WeaponTable EMPTY = new WeaponTable(Map.of(), Map.of());

    private static final Codec<Map<String, List<String>>> LISTS =
            Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf());
    public static final Codec<WeaponTable> CODEC = RecordCodecBuilder.create(i -> i.group(
            LISTS.optionalFieldOf("fields", Map.of()).forGetter(WeaponTable::fields),
            LISTS.optionalFieldOf("groups", Map.of()).forGetter(WeaponTable::groups)
    ).apply(i, WeaponTable::new));

    /** Both tables' entries, this one's first. */
    public WeaponTable merge(WeaponTable other) {
        return new WeaponTable(join(fields, other.fields), join(groups, other.groups));
    }

    private static Map<String, List<String>> join(Map<String, List<String>> a, Map<String, List<String>> b) {
        Map<String, List<String>> out = new LinkedHashMap<>(a);
        b.forEach((k, v) -> out.merge(k, v, (x, y) -> {
            List<String> l = new ArrayList<>(x);
            l.addAll(y);
            return List.copyOf(l);
        }));
        return out;
    }

    /** Unknown field names and entries listed under two fields. */
    public List<String> errors() {
        List<String> out = new ArrayList<>();
        Map<String, String> seen = new HashMap<>();
        fields.forEach((field, entries) -> {
            if (!field.equals(NONE) && parse(field).isEmpty()) {
                out.add("unknown field " + field);
            }
            for (String e : entries) {
                String before = seen.put(e, field);
                if (before != null && !before.equals(field)) {
                    out.add(e + " is under both " + before + " and " + field);
                }
            }
        });
        return out;
    }

    private static Optional<Field> parse(String name) {
        for (Field f : Field.values()) {
            if (f.name().toLowerCase(Locale.ROOT).equals(name)) {
                return Optional.of(f);
            }
        }
        return Optional.empty();
    }

    public static boolean isTag(String entry) {
        return entry.startsWith("#");
    }

    public static boolean isItem(String entry) {
        return !isTag(entry) && entry.contains(":");
    }

    /** The field name an item or tag entry gives; {@code hasTag} is asked with the id, without {@code #}. */
    public Optional<String> byItem(String itemId, Predicate<String> hasTag) {
        for (var e : fields.entrySet()) {
            if (e.getValue().contains(itemId)) {
                return Optional.of(e.getKey());
            }
        }
        for (var e : fields.entrySet()) {
            for (String s : e.getValue()) {
                if (isTag(s) && hasTag.test(s.substring(1))) {
                    return Optional.of(e.getKey());
                }
            }
        }
        return Optional.empty();
    }

    /** The field name an Epic Fight category gives; empty when the table does not know the category. */
    public Optional<String> byCategory(String category) {
        String c = category.toLowerCase(Locale.ROOT);
        return fields.entrySet().stream().filter(e -> e.getValue().contains(c)).map(Map.Entry::getKey).findFirst();
    }

    /** {@link #NONE} and unknown names train nothing. */
    public static Optional<Field> toField(String name) {
        return parse(name);
    }

    public boolean inGroup(String group, String itemId, String category, Predicate<String> hasTag) {
        String c = category.toLowerCase(Locale.ROOT);
        for (String s : groups.getOrDefault(group, List.of())) {
            if (s.equals(itemId) || s.equals(c) || isTag(s) && hasTag.test(s.substring(1))) {
                return true;
            }
        }
        return false;
    }
}
