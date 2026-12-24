package dev.goddessrpg.spell;

import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRules;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Fired on the server when a spell goes off: mana is paid and the cooldown has started. */
public final class SpellReleasedEvent extends PlayerEvent {
    private final ServerPlayer caster;
    private final SpellRecipe recipe;
    private final SpellRules.Stats stats;
    private final double damage;

    public SpellReleasedEvent(ServerPlayer caster, SpellRecipe recipe, SpellRules.Stats stats, double damage) {
        super(caster);
        this.caster = caster;
        this.recipe = recipe;
        this.stats = stats;
        this.damage = damage;
    }

    public ServerPlayer caster() {
        return caster;
    }

    public SpellRecipe recipe() {
        return recipe;
    }

    public SpellRules.Stats stats() {
        return stats;
    }

    /** One direct hit, with proficiency and charge already counted. */
    public double damage() {
        return damage;
    }
}
