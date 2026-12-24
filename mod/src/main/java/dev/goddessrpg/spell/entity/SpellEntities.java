package dev.goddessrpg.spell.entity;

import dev.goddessrpg.GoddessRpg;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Never saved and not summonable: a spell without its caster means nothing. */
public final class SpellEntities {
    private SpellEntities() {}

    public static final DeferredRegister<EntityType<?>> REGISTER =
            DeferredRegister.create(Registries.ENTITY_TYPE, GoddessRpg.MODID);

    public static final Supplier<EntityType<SpellProjectile>> PROJECTILE = REGISTER.register("spell_projectile",
            () -> EntityType.Builder.<SpellProjectile>of(SpellProjectile::new, MobCategory.MISC).sized(0.3F, 0.3F)
                    .noSave().noSummon().fireImmune().clientTrackingRange(6).updateInterval(5).build("spell_projectile"));

    public static final Supplier<EntityType<SpellField>> FIELD = REGISTER.register("spell_field",
            () -> EntityType.Builder.<SpellField>of(SpellField::new, MobCategory.MISC).sized(1F, 0.2F)
                    .noSave().noSummon().fireImmune().clientTrackingRange(6).updateInterval(20).build("spell_field"));
}
