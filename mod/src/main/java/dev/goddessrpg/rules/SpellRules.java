package dev.goddessrpg.rules;

import dev.goddessrpg.rules.SpellRecipe.Cast;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import dev.goddessrpg.rules.SpellRecipe.Trait;
import dev.goddessrpg.rules.SpellTuning.CostMult;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Damage, costs and required circle of a player-made spell.
 *
 * <p>Strength = expected worth per cost, 1 for an ordinary spell. Parts multiply, so some shapes come out far stronger
 * than what they cost. Ordinary ones then pay more until they are at the limit; hidden spells keep their strength.
 */
public final class SpellRules {
    private SpellRules() {}

    /**
     * {@code damage}: one direct hit at proficiency level 0, see {@link #damageAt}; {@code strength}: after costs were
     * settled; {@code hidden}: id of the hidden spell this is.
     */
    public record Stats(double damage, double mana, double castSec, double cooldownSec, int circle, double strength,
                        Optional<String> hidden) {}

    private record Raw(double damage, double mana, double castSec, double cooldownSec, double strength) {}

    public static Stats evaluate(SpellTuning t, HiddenSpells hiddenSpells, SpellRecipe recipe) {
        Raw r = raw(t, recipe);
        Optional<String> hidden = hiddenSpells.idOf(recipe.shape());
        double damage = r.damage();
        double manaMult = 1;
        double castMult = 1;
        double cooldownMult = 1;
        if (hidden.isPresent()) {
            damage *= t.hidden().damage();
            manaMult = t.hidden().mana();
            cooldownMult = t.hidden().cooldown();
        } else if (r.strength() > t.balance().limit()) {
            manaMult = castMult = cooldownMult = r.strength() / t.balance().limit();
        }
        double mana = roundUp(r.mana() * manaMult, 1);
        double castSec = roundUp(r.castSec() * castMult, 20);
        double cooldown = roundUp(r.cooldownSec() * cooldownMult, 20);
        double strength = r.strength() * damage / r.damage()
                * cost(t, r.mana(), r.castSec(), r.cooldownSec()) / cost(t, mana, castSec, cooldown);
        return new Stats(damage, mana, castSec, cooldown, requiredCircle(t, recipe.shape()), strength, hidden);
    }

    /** Before any balancing; a shape whose best way of casting reaches {@code hidden_from} is worth hiding. */
    public static double rawStrength(SpellTuning t, Shape shape) {
        double best = 0;
        for (Cast c : Cast.values()) {
            best = Math.max(best, raw(t, new SpellRecipe(shape, c)).strength());
        }
        return best;
    }

    /** Shapes strong enough to become hidden spells, strongest first. */
    public static List<Shape> hiddenCandidates(SpellTuning t) {
        return allShapes().stream().filter(s -> rawStrength(t, s) >= t.balance().hiddenFrom())
                .sorted(java.util.Comparator.comparingDouble((Shape s) -> -rawStrength(t, s))).toList();
    }

    public static double damageAt(SpellTuning t, Stats s, int fieldLevel) {
        return s.damage() * (1 + t.damagePerLevel() * fieldLevel);
    }

    /** 1 at level 0, then one more every {@code levels_per_circle} levels. */
    public static int circleAt(SpellTuning t, int fieldLevel) {
        return Math.clamp(1 + fieldLevel / t.circle().levelsPerCircle(), 1, t.circle().max());
    }

    public static int requiredCircle(SpellTuning t, Shape s) {
        int circle = s.elements().size() > 1 ? t.circle().secondElementAt() : 1;
        return s.traits().isEmpty() ? circle : Math.max(circle, t.circle().traitsAt().get(s.traits().size() - 1));
    }

    public static List<Shape> allShapes() {
        List<Shape> out = new ArrayList<>();
        for (Form f : Form.values()) {
            for (List<Element> e : subsets(Element.values(), 1, SpellRecipe.MAX_ELEMENTS)) {
                for (List<Trait> t : subsets(Trait.values(), 0, SpellRecipe.MAX_TRAITS)) {
                    out.add(new Shape(f, e, t));
                }
            }
        }
        return out;
    }

    private static <T> List<List<T>> subsets(T[] all, int min, int max) {
        List<List<T>> out = new ArrayList<>();
        for (int bits = 0; bits < 1 << all.length; bits++) {
            if (Integer.bitCount(bits) >= min && Integer.bitCount(bits) <= max) {
                List<T> one = new ArrayList<>();
                for (int i = 0; i < all.length; i++) {
                    if ((bits >> i & 1) == 1) {
                        one.add(all[i]);
                    }
                }
                out.add(one);
            }
        }
        return out;
    }

    private static Raw raw(SpellTuning t, SpellRecipe recipe) {
        Shape shape = recipe.shape();
        var form = t.forms().get(shape.form());
        var cast = t.casts().get(recipe.cast());
        double damage = form.damage() * cast.damage();
        double accuracy = form.accuracy();
        double targets = form.targets();
        double perHit = 1;
        List<CostMult> costs = new ArrayList<>(List.of(cast.cost()));

        double elementDamage = 0;
        double status = 1;
        for (Element e : shape.elements()) {
            elementDamage += t.elements().get(e).damage() / shape.elements().size();
            status += t.elements().get(e).statusWorth();
        }
        damage *= elementDamage;
        if (shape.elements().size() > 1) {
            costs.add(t.secondElement());
        }
        for (Trait trait : shape.traits()) {
            var s = t.traits().get(trait);
            damage *= s.damage();
            accuracy = Math.max(accuracy, s.accuracy());
            perHit += s.splash() + s.arcs() * s.arcDamage();
            costs.add(s.cost());
            if (trait == Trait.PIERCE) {
                targets += form.pierceTargets();
            }
        }
        for (var synergy : t.synergies()) {
            if (synergy.matches(shape)) {
                damage *= synergy.damage();
            }
        }
        double mana = form.mana();
        double castSec = form.castSec();
        double cooldown = form.cooldownSec();
        for (CostMult c : costs) {
            mana *= c.mana();
            castSec *= c.cast();
            cooldown *= c.cooldown();
        }
        double worth = damage * accuracy * targets * perHit * status;
        return new Raw(damage, mana, castSec, cooldown,
                worth / cost(t, mana, castSec, cooldown) / t.balance().fairWorth());
    }

    private static double cost(SpellTuning t, double mana, double castSec, double cooldownSec) {
        return mana + t.balance().manaPerSec() * (castSec + cooldownSec);
    }

    /** To whole mana or whole ticks; up, so rounding never makes a spell stronger than the limit. */
    private static double roundUp(double v, int perUnit) {
        return Math.ceil(v * perUnit - 1e-9) / perUnit;
    }
}
