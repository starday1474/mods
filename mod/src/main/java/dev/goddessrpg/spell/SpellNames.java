package dev.goddessrpg.spell;

import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.HiddenSpells;
import dev.goddessrpg.rules.SpellBook;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** What spells are called; the same on both sides. */
public final class SpellNames {
    private SpellNames() {}

    /** The name of whatever a skill slot holds: a skill, or a spell the player made. */
    public static Component slot(RpgPlayerData data, HiddenSpells hidden, String id) {
        return SpellRecipe.isKey(id)
                ? SpellRecipe.parse(id).map(r -> of(data.spells(), hidden, r)).orElse(Component.literal("?"))
                : Component.translatable("goddessrpg.skill." + id);
    }

    /** The player's own name for it, else that of the hidden spell they found, else its parts. */
    public static Component of(SpellBook book, HiddenSpells hidden, SpellRecipe recipe) {
        String own = book.find(recipe.key()).map(SpellBook.Saved::name).orElse("");
        if (!own.isEmpty()) {
            return Component.literal(own);
        }
        return hidden.idOf(recipe.shape()).filter(book.discovered()::contains).map(SpellNames::hidden)
                .orElseGet(() -> parts(recipe.shape()));
    }

    public static Component hidden(String id) {
        return Component.translatable("goddessrpg.hidden_spell." + id);
    }

    public static Component hint(String id) {
        return Component.translatable("goddessrpg.hidden_spell." + id + ".hint");
    }

    public static Component part(Enum<?> part) {
        return Component.translatable("goddessrpg.spell." + SpellRecipe.id(part));
    }

    /** Such as "ice pierce spear". */
    public static Component parts(Shape s) {
        MutableComponent out = joined(s.elements()).append(" ");
        if (!s.traits().isEmpty()) {
            out.append(joined(s.traits())).append(" ");
        }
        return out.append(part(s.form()));
    }

    private static MutableComponent joined(List<? extends Enum<?>> parts) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            out.append(i == 0 ? Component.empty() : Component.literal("·")).append(part(parts.get(i)));
        }
        return out;
    }

    public static int color(Element e) {
        return switch (e) {
            case FIRE -> 0xFFFF9050;
            case ICE -> 0xFF90D8FF;
            case LIGHTNING -> 0xFFFFE860;
        };
    }
}
