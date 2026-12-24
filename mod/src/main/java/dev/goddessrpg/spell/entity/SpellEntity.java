package dev.goddessrpg.spell.entity;

import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import org.jetbrains.annotations.Nullable;

/** A spell out in the world: the direct source of its damage. */
public interface SpellEntity {
    /** Server side only; null on clients. */
    @Nullable
    SpellHit hit();

    static byte elementBits(Shape shape) {
        int bits = 0;
        for (Element e : shape.elements()) {
            bits |= 1 << e.ordinal();
        }
        return (byte) bits;
    }

    static List<Element> elements(byte bits) {
        List<Element> out = new ArrayList<>();
        for (Element e : Element.values()) {
            if ((bits >> e.ordinal() & 1) == 1) {
                out.add(e);
            }
        }
        return out;
    }

    static SimpleParticleType particle(Element e) {
        return switch (e) {
            case FIRE -> ParticleTypes.FLAME;
            case ICE -> ParticleTypes.SNOWFLAKE;
            case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK;
        };
    }
}
