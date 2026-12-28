package dev.goddessrpg.spell;

import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.SpellBook;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRules;
import dev.goddessrpg.rules.SpellTuning;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

/** Making, deleting, slotting and discovering spells, decided on the server alone; clients are never trusted. */
public final class SpellService {
    private SpellService() {}

    public enum MakeResult { OK, WRONG_CLASS, LOW_CIRCLE, FULL }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(SpellService::onReleased);
    }

    /** What keeps this player from using the recipe; OK when nothing does. */
    public static MakeResult mayUse(ServerPlayer player, SpellRecipe recipe) {
        RpgPlayerData d = RpgAttachments.get(player);
        SpellTuning t = RpgDataLoader.spellTuning();
        if (!d.inquiryDone() || !d.subtype().equals(Optional.of(SpellCasting.CASTER_SUBTYPE))) {
            return MakeResult.WRONG_CLASS;
        }
        return SpellRules.circleAt(t, d.levelOf(Field.ELEMENTAL)) < SpellRules.requiredCircle(t, recipe.shape())
                ? MakeResult.LOW_CIRCLE : MakeResult.OK;
    }

    /** Saves a spell, or renames it when the player has it already. */
    public static MakeResult make(ServerPlayer player, SpellRecipe recipe, String name) {
        MakeResult may = mayUse(player, recipe);
        if (may != MakeResult.OK) {
            return may;
        }
        RpgPlayerData d = RpgAttachments.get(player);
        if (d.spells().find(recipe.key()).isEmpty() && d.spells().saved().size() >= SpellBook.MAX_SAVED) {
            return MakeResult.FULL;
        }
        RpgAttachments.set(player, d.withSpells(d.spells().with(recipe, name)));
        return MakeResult.OK;
    }

    /** Deletes a made spell and empties its slot. False when the player has no such spell. */
    public static boolean delete(ServerPlayer player, String key) {
        RpgPlayerData d = RpgAttachments.get(player);
        if (d.spells().find(key).isEmpty()) {
            return false;
        }
        int slot = d.slots().indexOf(Optional.of(key));
        if (slot >= 0) {
            d = d.withSlot(slot, Optional.empty());
        }
        RpgAttachments.set(player, d.withSpells(d.spells().without(key)));
        return true;
    }

    /** Whether a slot's content is one of the hidden spells, found or not. */
    private static boolean isHidden(Optional<String> slot) {
        return slot.filter(SpellRecipe::isKey).flatMap(SpellRecipe::parse)
                .flatMap(r -> RpgDataLoader.hiddenSpells().idOf(r.shape())).isPresent();
    }

    /** Only one slot may hold a hidden spell: the one just filled stays, any other is emptied and the player told. */
    public static RpgPlayerData keepOneHidden(ServerPlayer player, RpgPlayerData d, int slot) {
        if (!isHidden(d.slots().get(slot))) {
            return d;
        }
        for (int i = 0; i < d.slots().size(); i++) {
            if (i != slot && isHidden(d.slots().get(i))) {
                if (player.connection != null) {
                    player.displayClientMessage(Component.translatable("goddessrpg.spell.one_hidden",
                            SpellNames.slot(d, RpgDataLoader.hiddenSpells(), d.slots().get(i).get())), true);
                }
                d = d.withSlot(i, Optional.empty());
            }
        }
        return d;
    }

    /** After login and /reload: the list of hidden spells may have changed, or a saved recipe may be gone. */
    public static void tidySlots(ServerPlayer player) {
        RpgPlayerData before = RpgAttachments.get(player);
        RpgPlayerData d = before;
        for (int i = 0; i < d.slots().size(); i++) {
            Optional<String> id = d.slots().get(i);
            if (id.filter(SpellRecipe::isKey).isPresent()) {
                d = d.spells().find(id.get()).isEmpty() ? d.withSlot(i, Optional.empty()) : keepOneHidden(player, d, i);
            }
        }
        if (d != before) {
            RpgAttachments.set(player, d);
        }
    }

    /** The first time a hidden spell goes off by someone who may really use it, they have found it; everyone hears. */
    private static void onReleased(SpellReleasedEvent e) {
        ServerPlayer player = e.caster();
        RpgPlayerData d = RpgAttachments.get(player);
        Optional<String> id = e.stats().hidden();
        if (id.isEmpty() || d.spells().discovered().contains(id.get()) || mayUse(player, e.recipe()) != MakeResult.OK) {
            return; // an operator's trial of a spell above their circle finds nothing
        }
        RpgAttachments.set(player, d.withSpells(d.spells().withDiscovered(id.get())));
        player.server.getPlayerList().broadcastSystemMessage(Component.translatable("goddessrpg.spell.discovered",
                player.getDisplayName(), SpellNames.hidden(id.get()).copy().withStyle(ChatFormatting.LIGHT_PURPLE,
                        ChatFormatting.BOLD)).withStyle(ChatFormatting.GOLD), false);
    }
}
