package dev.goddessrpg.spell.client;

import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.HiddenSpells;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRules;
import dev.goddessrpg.rules.SpellTuning;
import java.util.Optional;

/**
 * Client-side copy of the spell numbers the server sent, for any screen that shows spells. Has no client-only imports,
 * but is only ever filled on the client; reset on logout.
 */
public final class ClientSpells {
    private ClientSpells() {}

    private static volatile SpellTuning tuning = SpellTuning.DEFAULT;
    private static volatile HiddenSpells hidden = HiddenSpells.NONE;

    public static void apply(SpellTuning t, HiddenSpells h) {
        tuning = t;
        hidden = h;
    }

    public static void reset() {
        apply(SpellTuning.DEFAULT, HiddenSpells.NONE);
    }

    public static SpellTuning tuning() {
        return tuning;
    }

    public static HiddenSpells hidden() {
        return hidden;
    }

    public static int circle(RpgPlayerData d) {
        return SpellRules.circleAt(tuning, d.levelOf(Field.ELEMENTAL));
    }

    /** Damage at the player's level, costs and circle; empty (show ???) for a hidden spell they have not found. */
    public static Optional<SpellRules.Stats> stats(RpgPlayerData d, SpellRecipe recipe) {
        if (d.spells().mystery(hidden, recipe.shape())) {
            return Optional.empty();
        }
        var s = SpellRules.evaluate(tuning, hidden, recipe);
        return Optional.of(new SpellRules.Stats(SpellRules.damageAt(tuning, s, d.levelOf(Field.ELEMENTAL)), s.mana(),
                s.castSec(), s.cooldownSec(), s.circle(), s.strength(), s.hidden()));
    }
}
