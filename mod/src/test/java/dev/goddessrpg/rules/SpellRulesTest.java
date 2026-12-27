package dev.goddessrpg.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.goddessrpg.rules.ManaRules.ManaTuning;
import dev.goddessrpg.rules.SpellRecipe.Cast;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import dev.goddessrpg.rules.SpellRecipe.Trait;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SpellRulesTest {
    private static final SpellTuning T = SpellTuning.DEFAULT;
    private static final Shape THUNDER_SPEAR =
            new Shape(Form.SPEAR, List.of(Element.LIGHTNING), List.of(Trait.PIERCE, Trait.CHAIN));

    private static SpellRules.Stats eval(Shape s, Cast c) {
        return SpellRules.evaluate(T, HiddenSpells.NONE, new SpellRecipe(s, c));
    }

    private static Shape plain(Form f, Element e) {
        return new Shape(f, List.of(e), List.of());
    }

    private static JsonElement json(String s) {
        return JsonParser.parseString(s.replace('\'', '"'));
    }

    @Test
    void listsEveryShapeOnce() {
        var all = SpellRules.allShapes();
        assertEquals(4 * 6 * 11, all.size());
        assertEquals(all.size(), new HashSet<>(all).size());
    }

    @Test
    void knownSpellByHand() {
        // bolt 5 x fire 1.0 x chant 1; no trait, so costs stay as in the file
        var s = eval(plain(Form.BOLT, Element.FIRE), Cast.CHANT);
        assertEquals(5.0, s.damage(), 1e-9);
        assertEquals(6.0, s.mana(), 1e-9);
        assertEquals(0.4, s.castSec(), 1e-9);
        assertEquals(1.0, s.cooldownSec(), 1e-9);
        assertEquals(1, s.circle());
        // worth 5 x .85 x 1.2 = 5.1; cost 6 + 2 x 1.4 = 8.8
        assertEquals(5.1 / 8.8 / 0.58, s.strength(), 1e-9);
    }

    @Test
    void everyOrdinarySpellStaysWithinTheLimitAndIsWorthUsing() {
        for (Shape shape : SpellRules.allShapes()) {
            for (Cast c : Cast.values()) {
                var s = eval(shape, c);
                String what = shape + " " + c + " " + s;
                assertTrue(s.strength() <= T.balance().limit() + 1e-9, what);
                assertTrue(s.strength() >= 0.6, "trap choice: " + what);
                assertEquals(c == Cast.INSTANT, s.castSec() == 0, what);
            }
        }
    }

    @Test
    void everySpellFitsTheManaOfTheCircleThatOpensIt() {
        ManaTuning mana = ManaTuning.DEFAULT;
        var hidden = new HiddenSpells(SpellRules.hiddenCandidates(T).stream()
                .collect(Collectors.toMap(s -> s, Shape::toString)));
        for (Shape shape : SpellRules.allShapes()) {
            int level = (SpellRules.requiredCircle(T, shape) - 1) * T.circle().levelsPerCircle();
            double max = mana.baseMax().get(RpgClass.REAR_DEALER) + level * mana.perSecondFieldLevel();
            for (Cast c : Cast.values()) {
                for (HiddenSpells h : List.of(HiddenSpells.NONE, hidden)) {
                    var s = SpellRules.evaluate(T, h, new SpellRecipe(shape, c));
                    assertTrue(s.mana() <= max, shape + " " + c + " " + s + " max " + max);
                }
            }
        }
    }

    @Test
    void hiddenSpellsBreakTheLimitAndCostMoreThanTheirParts() {
        var candidates = SpellRules.hiddenCandidates(T);
        assertTrue(candidates.contains(THUNDER_SPEAR), candidates.toString());
        for (Shape shape : candidates) {
            var hidden = new HiddenSpells(Map.of(shape, "x"));
            for (Cast c : Cast.values()) {
                var s = SpellRules.evaluate(T, hidden, new SpellRecipe(shape, c));
                assertEquals("x", s.hidden().orElseThrow());
                assertTrue(s.strength() > T.balance().limit(), shape + " " + c + " " + s);
                assertTrue(s.damage() > eval(shape, c).damage());
            }
        }
        assertTrue(eval(THUNDER_SPEAR, Cast.CHANT).hidden().isEmpty());
    }

    @Test
    void circles() {
        assertEquals(1, SpellRules.circleAt(T, 0));
        assertEquals(1, SpellRules.circleAt(T, 5));
        assertEquals(2, SpellRules.circleAt(T, 6));
        assertEquals(9, SpellRules.circleAt(T, 48));
        assertEquals(9, SpellRules.circleAt(T, 60));
        List<Element> one = List.of(Element.ICE);
        List<Element> two = List.of(Element.ICE, Element.FIRE);
        assertEquals(1, SpellRules.requiredCircle(T, new Shape(Form.ORB, one, List.of())));
        assertEquals(2, SpellRules.requiredCircle(T, new Shape(Form.ORB, one, List.of(Trait.CHAIN))));
        assertEquals(4, SpellRules.requiredCircle(T, THUNDER_SPEAR));
        assertEquals(5, SpellRules.requiredCircle(T, new Shape(Form.ORB, two, List.of())));
    }

    @Test
    void damageGrowsWithProficiency() {
        var s = eval(plain(Form.SPEAR, Element.FIRE), Cast.CHANT);
        assertEquals(s.damage(), SpellRules.damageAt(T, s, 0), 1e-9);
        assertEquals(s.damage() * 2.5, SpellRules.damageAt(T, s, 50), 1e-9);
    }

    @Test
    void orderOfPartsDoesNotMatter() {
        assertEquals(THUNDER_SPEAR, new Shape(Form.SPEAR, List.of(Element.LIGHTNING), List.of(Trait.CHAIN, Trait.PIERCE)));
    }

    @Test
    void impossibleRecipesAreRejected() {
        String cast = ",'cast':'chant'}";
        for (String bad : List.of(
                "{'shape':{'form':'bolt','elements':[]}" + cast,
                "{'shape':{'form':'bolt','elements':['fire','fire']}" + cast,
                "{'shape':{'form':'bolt','elements':['fire','ice','lightning']}" + cast,
                "{'shape':{'form':'bolt','elements':['fire'],'traits':['chain','chain']}" + cast,
                "{'shape':{'form':'bolt','elements':['fire'],'traits':['chain','pierce','homing']}" + cast,
                "{'shape':{'form':'moon','elements':['fire']}" + cast)) {
            assertTrue(SpellRecipe.CODEC.parse(JsonOps.INSTANCE, json(bad)).isError(), bad);
        }
        var good = new SpellRecipe(THUNDER_SPEAR, Cast.CHARGE);
        var saved = SpellRecipe.CODEC.encodeStart(JsonOps.INSTANCE, good).getOrThrow();
        assertEquals(good, SpellRecipe.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
    }

    @Test
    void brokenAndRepeatedHiddenFilesAreReported() {
        List<String> errors = new ArrayList<>();
        var h = HiddenSpells.parse(Map.of(
                "b_again", json("{'form':'spear','elements':['lightning'],'traits':['chain','pierce']}"),
                "a_first", json("{'form':'spear','elements':['lightning'],'traits':['pierce','chain']}"),
                "c_broken", json("{'form':'spear','elements':['mud']}")), errors::add);
        assertEquals(Map.of(THUNDER_SPEAR, "a_first"), h.byShape());
        assertEquals(2, errors.size(), errors.toString());
    }

    @Test
    void hiddenSpellsMayBoostWhatTheirPartsDo() {
        List<String> errors = new ArrayList<>();
        String shape = "{'form':'spear','elements':['lightning'],'traits':['pierce','chain']";
        var h = HiddenSpells.parse(Map.of("x", json(shape + ",'boost':{'pierce_foes':5}}")), errors::add);
        assertEquals(new HiddenSpells.Boost(5, 0, 0, 0), h.boostOf(THUNDER_SPEAR));
        assertEquals(T.traitEffects().pierceFoes() + 5, T.traitEffects().boosted(h.boostOf(THUNDER_SPEAR)).pierceFoes());
        assertEquals(HiddenSpells.Boost.NONE, HiddenSpells.parse(Map.of("x", json(shape + "}")), errors::add).boostOf(THUNDER_SPEAR));
        assertEquals(List.of(), errors);
        HiddenSpells.parse(Map.of("x", json(shape + ",'boost':{'pierce_foes':'many'}}")), errors::add);
        assertEquals(1, errors.size());
    }

    @Test
    void tuningWithAMissingPartOrUnknownSynergyIsRejected() {
        var j = SpellTuning.CODEC.encodeStart(JsonOps.INSTANCE, T).getOrThrow().getAsJsonObject();
        assertEquals(T, SpellTuning.CODEC.parse(JsonOps.INSTANCE, j).getOrThrow());
        var missing = j.deepCopy();
        missing.getAsJsonObject("forms").remove("orb");
        assertTrue(SpellTuning.CODEC.parse(JsonOps.INSTANCE, missing).isError());
        var typo = j.deepCopy();
        typo.getAsJsonArray("synergies").add(json("{'needs':['fier'],'damage':2.0}"));
        assertTrue(SpellTuning.CODEC.parse(JsonOps.INSTANCE, typo).isError());
    }

    /** Shipped hidden spells must be real outliers; also writes the candidate list to build/reports/spells.tsv. */
    @Test
    void shippedHiddenSpellsAreCandidates() throws Exception {
        var candidates = SpellRules.hiddenCandidates(T);
        assertFalse(candidates.isEmpty());
        StringBuilder out = new StringBuilder("shape\tcast\traw\tdamage\tmana\tcast_sec\tcooldown\tcircle\tstrength\n");
        for (Shape shape : SpellRules.allShapes()) {
            for (Cast c : Cast.values()) {
                var s = eval(shape, c);
                out.append(shape).append('\t').append(c).append('\t').append(SpellRules.rawStrength(T, shape)).append('\t')
                        .append(s.damage()).append('\t').append(s.mana()).append('\t').append(s.castSec()).append('\t')
                        .append(s.cooldownSec()).append('\t').append(s.circle()).append('\t').append(s.strength()).append('\n');
            }
        }
        Path report = Path.of("build/reports/spells.tsv");
        Files.createDirectories(report.getParent());
        Files.writeString(report, out);

        Path dir = Path.of("src/main/resources/data/goddessrpg/hidden_spells");
        if (Files.isDirectory(dir)) {
            Map<String, JsonElement> files = new java.util.TreeMap<>();
            try (var list = Files.list(dir)) {
                for (Path p : list.toList()) {
                    files.put(p.getFileName().toString(), JsonParser.parseString(Files.readString(p)));
                }
            }
            List<String> errors = new ArrayList<>();
            HiddenSpells.parse(files, errors::add).byShape().forEach((shape, id) -> assertTrue(candidates.contains(shape), id));
            assertEquals(List.of(), errors);
        }
    }
}
