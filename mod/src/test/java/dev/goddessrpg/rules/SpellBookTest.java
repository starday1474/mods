package dev.goddessrpg.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.goddessrpg.rules.SpellRecipe.Cast;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SpellBookTest {
    private static final SpellRecipe BOLT = new SpellRecipe(new Shape(Form.BOLT, List.of(Element.FIRE), List.of()), Cast.CHANT);
    private static final SpellRecipe ORB = new SpellRecipe(new Shape(Form.ORB, List.of(Element.ICE), List.of()), Cast.CHARGE);

    @Test
    void everyRecipeSurvivesItsKey() {
        Set<String> keys = new HashSet<>();
        for (Shape s : SpellRules.allShapes()) {
            for (Cast c : Cast.values()) {
                SpellRecipe r = new SpellRecipe(s, c);
                assertEquals(Optional.of(r), SpellRecipe.parse(r.key()), r.key());
                assertTrue(SpellRecipe.isKey(r.key()));
                assertFalse(SpellRecipe.isKey(s.key().substring(1)));
                keys.add(r.key());
            }
        }
        assertEquals(792, keys.size());
    }

    @Test
    void anythingElseIsNoKey() {
        for (String bad : List.of("", "spell/", "goblin_punch", "spell/chant/bolt/fire", "spell/chant/bolt//", "spell/chant/bolt/mud/",
                "spell/chant/bolt/ice+fire/", "spell/chant/bolt/fire+fire/", "spell/chant/bolt/fire+ice+lightning/",
                "spell/chant/bolt/fire/chain+", "spell/chant/bolt/fire/chain+pierce", "spell/chant/bolt/fire//", "SPELL/chant/bolt/fire/")) {
            assertEquals(Optional.empty(), SpellRecipe.parse(bad), bad);
        }
    }

    @Test
    void makingTheSameSpellAgainRenamesIt() {
        SpellBook b = SpellBook.EMPTY.with(BOLT, "a").with(ORB, "").with(BOLT, "b");
        assertEquals(List.of(new SpellBook.Saved(BOLT, "b"), new SpellBook.Saved(ORB, "")), b.saved());
        assertEquals(List.of(new SpellBook.Saved(ORB, "")), b.without(BOLT.key()).saved());
    }

    @Test
    void namesAreCleaned() {
        assertEquals("c얼음창", SpellBook.cleanName("  \u00a7c얼음\n창 "));
        assertEquals("가".repeat(16), SpellBook.cleanName("가".repeat(40)));
        assertEquals("", SpellBook.cleanName(" \t "));
    }

    @Test
    void savesAndDropsOnlyWhatNoLongerExists() {
        SpellBook b = SpellBook.EMPTY.with(BOLT, "x").with(ORB, "").withDiscovered("little_sun");
        var json = SpellBook.CODEC.encodeStart(JsonOps.INSTANCE, b).getOrThrow();
        assertEquals(b, SpellBook.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        var old = JsonParser.parseString("{\"saved\":[{\"recipe\":\"spell/chant/moon/fire/\"},{\"recipe\":\""
                + BOLT.key() + "\",\"name\":\"x\"}]}");
        assertEquals(SpellBook.EMPTY.with(BOLT, "x"), SpellBook.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow());
    }

    @Test
    void hiddenSpellsAreAMysteryUntilFound() {
        var hidden = new HiddenSpells(Map.of(BOLT.shape(), "x"), Map.of(BOLT.shape(), new HiddenSpells.Boost(1, 2, 3, 4)));
        assertTrue(SpellBook.EMPTY.mystery(hidden, BOLT.shape()));
        assertFalse(SpellBook.EMPTY.mystery(hidden, ORB.shape()));
        assertFalse(SpellBook.EMPTY.withDiscovered("x").mystery(hidden, BOLT.shape()));
        var json = HiddenSpells.CODEC.encodeStart(JsonOps.INSTANCE, hidden).getOrThrow();
        assertEquals(hidden, HiddenSpells.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
    }
}
