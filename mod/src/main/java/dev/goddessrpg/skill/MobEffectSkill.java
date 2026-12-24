package dev.goddessrpg.skill;

import dev.goddessrpg.compat.Allies;
import dev.goddessrpg.rules.SkillDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;

/** The {@code mob_effect} skill effect: any mod's potion effect, by id, on self, allies, enemies or targets hit. */
public final class MobEffectSkill {
    private MobEffectSkill() {}

    public static final String TYPE = "mob_effect";
    public static final Set<String> TARGETS = Set.of("self", "allies", "enemies", "hit");
    private static final double DEFAULT_RADIUS = 8;

    public static Optional<Holder.Reference<MobEffect>> resolve(SkillDef.Effect e) {
        return e.text("effect").map(ResourceLocation::tryParse).flatMap(BuiltInRegistries.MOB_EFFECT::getHolder);
    }

    public static String target(SkillDef.Effect e) {
        return e.text("target").orElse("self");
    }

    static double radius(SkillDef.Effect e) {
        return e.param("radius", DEFAULT_RADIUS);
    }

    static MobEffectInstance instance(Holder<MobEffect> effect, SkillDef.Effect e) {
        return new MobEffectInstance(effect, Math.max(1, (int) Math.round(e.param("duration_sec", 0) * 20.0)),
                (int) e.param("amplifier", 0));
    }

    /** Applies to everyone but {@code hit} targets, which {@link SkillEffects} handles as the hits land. */
    static void applyArea(ServerPlayer caster, SkillDef.Effect e, MobEffectInstance effect) {
        List<? extends LivingEntity> targets = switch (target(e)) {
            case "allies" -> alliesNear(caster, caster.serverLevel().players(), radius(e));
            case "enemies" -> enemiesNear(caster, radius(e));
            default -> List.of(caster);
        };
        for (LivingEntity t : targets) {
            give(caster, t, effect);
        }
    }

    static void give(ServerPlayer caster, LivingEntity target, MobEffectInstance effect) {
        MobEffect type = effect.getEffect().value();
        if (type.isInstantenous()) {
            type.applyInstantenousEffect(caster, caster, target, effect.getAmplifier(), 1.0);
        } else {
            target.addEffect(new MobEffectInstance(effect), caster);
        }
    }

    /** The caster and every living ally among {@code players} within {@code radius} blocks. */
    public static List<ServerPlayer> alliesNear(ServerPlayer caster, List<ServerPlayer> players, double radius) {
        List<ServerPlayer> out = new ArrayList<>();
        out.add(caster);
        for (ServerPlayer p : players) {
            if (p != caster && p.isAlive() && !p.isSpectator() && p.level() == caster.level()
                    && p.distanceToSqr(caster) <= radius * radius && Allies.allied(caster, p)) {
                out.add(p);
            }
        }
        return out;
    }

    /** Monsters, and other mobs that are after the caster or an ally, within {@code radius}; never an ally's pet. */
    public static List<Mob> enemiesNear(ServerPlayer caster, double radius) {
        return caster.level().getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(radius),
                m -> m.distanceToSqr(caster) <= radius * radius && isEnemy(caster, m));
    }

    /** A living monster, or another mob that is after the caster or an ally; never an ally's pet. */
    public static boolean isEnemy(ServerPlayer caster, Mob m) {
        return m.isAlive() && !m.isAlliedTo(caster) && !(m instanceof OwnableEntity o && friend(caster, o.getOwner()))
                && (m instanceof Enemy || friend(caster, m.getTarget()));
    }

    private static boolean friend(ServerPlayer caster, LivingEntity other) {
        return other instanceof ServerPlayer p && Allies.allied(caster, p);
    }
}
