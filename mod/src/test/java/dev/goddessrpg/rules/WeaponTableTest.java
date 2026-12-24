package dev.goddessrpg.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class WeaponTableTest {
    private static WeaponTable load(String name) throws Exception {
        try (var in = WeaponTableTest.class.getResourceAsStream("/data/goddessrpg/weapon_fields/" + name + ".json")) {
            return WeaponTable.CODEC.parse(JsonOps.INSTANCE,
                    JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))).getOrThrow();
        }
    }

    private static Optional<Field> field(WeaponTable t, String category) {
        return t.byCategory(category).flatMap(WeaponTable::toField);
    }

    @Test
    void shippedFilesCoverEpicFightAndWeaponsOfMiracles() throws Exception {
        WeaponTable t = load("epicfight").merge(load("wom"));
        assertEquals(List.of(), t.errors());
        for (String c : new String[] {"SWORD", "longsword", "greatsword", "tachi", "uchigatana", "dagger", "axe", "spear",
                "trident", "fist", "hoe", "ANTITHEUS", "napoleon", "torment"}) {
            assertEquals(Optional.of(Field.SWORD), field(t, c), c);
        }
        for (String c : new String[] {"bow", "crossbow", "ENDERBLASTER"}) {
            assertEquals(Optional.of(Field.ARCHERY), field(t, c), c);
        }
        for (String c : new String[] {"shield", "not_weapon", "pickaxe"}) {
            assertTrue(t.byCategory(c).isPresent() && field(t, c).isEmpty(), c);
        }
        assertTrue(t.byCategory("unheard_of").isEmpty());
        assertTrue(t.inGroup("sword", "x:y", "TACHI", s -> false));
        assertFalse(t.inGroup("sword", "x:y", "axe", s -> false));
    }

    @Test
    void itemBeatsTagAndNoneExcludes() {
        WeaponTable t = new WeaponTable(Map.of("sword", List.of("#m:magic"), "elemental", List.of("m:wand"),
                "none", List.of("m:toy")), Map.of("wands", List.of("#m:magic")));
        assertEquals(Optional.of("elemental"), t.byItem("m:wand", "m:magic"::equals));
        assertEquals(Optional.of("sword"), t.byItem("m:other", "m:magic"::equals));
        assertEquals(Optional.empty(), t.byItem("m:toy", s -> false).flatMap(WeaponTable::toField));
        assertEquals(Optional.empty(), t.byItem("m:other", s -> false));
        assertTrue(t.inGroup("wands", "m:other", "", "m:magic"::equals));
    }

    @Test
    void mistakesAreReported() {
        assertEquals(2, new WeaponTable(Map.of("sword", List.of("a"), "swrd", List.of("a")), Map.of()).errors().size());
    }
}
