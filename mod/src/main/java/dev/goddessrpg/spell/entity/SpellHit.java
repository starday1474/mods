package dev.goddessrpg.spell.entity;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellTuning;
import dev.goddessrpg.rules.SpellTuning.FormStats;
import dev.goddessrpg.skill.MobEffectSkill;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.entity.PartEntity;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.damagesource.StunType;

/** One released spell, shared by everything it puts into the world: who cast it, whom it may hit and what a hit does. */
public final class SpellHit {
    /** Armour applies. Both count as magic for other mods; the area kind does not knock back, or foes would leave it. */
    public static final ResourceKey<DamageType> SPELL = key("spell");
    public static final ResourceKey<DamageType> SPELL_FIELD = key("spell_field");

    /** Server time until which a foe cannot be stunned again. */
    private static final Map<LivingEntity, Long> STUN_IMMUNE = new WeakHashMap<>();

    private final ServerPlayer caster;
    private final SpellRecipe recipe;
    private final double damage;
    private final double mana;
    private boolean xpTaken;

    /** {@code damage}: of one direct hit; {@code mana}: what it cost, which decides the proficiency it earns. */
    public SpellHit(ServerPlayer caster, SpellRecipe recipe, double damage, double mana) {
        this.caster = caster;
        this.recipe = recipe;
        this.damage = damage;
        this.mana = mana;
    }

    private static ResourceKey<DamageType> key(String id) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, id));
    }

    /** Puts the spell into the world in front of its caster. */
    public static void launch(SpellHit hit) {
        ServerPlayer p = hit.caster;
        FormStats form = hit.form();
        Entity spell = hit.recipe.shape().form() == Form.FIELD
                ? SpellField.create(hit, form) : SpellProjectile.create(hit, form);
        p.serverLevel().addFreshEntity(spell);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL,
                SoundSource.PLAYERS, 0.7F, 1.3F);
    }

    public ServerPlayer caster() {
        return caster;
    }

    public SpellRecipe recipe() {
        return recipe;
    }

    public double damage() {
        return damage;
    }

    FormStats form() {
        return RpgDataLoader.spellTuning().forms().get(recipe.shape().form());
    }

    /** Proficiency for this cast as a share of an ordinary hit, once: a costlier spell teaches more. */
    public Optional<Double> takeXp() {
        if (xpTaken) {
            return Optional.empty();
        }
        xpTaken = true;
        return Optional.of(Math.max(1, mana / RpgDataLoader.spellTuning().forms().get(Form.BOLT).mana()));
    }

    /** Enemies of the caster; never players, pets of friends or peaceful animals. A boss's body part counts as the boss. */
    public boolean canHit(Entity target) {
        return owner(target) instanceof Mob m && MobEffectSkill.isEnemy(caster, m);
    }

    static Entity owner(Entity target) {
        return target instanceof PartEntity<?> part ? part.getParent() : target;
    }

    /** Enemies whose body reaches into the ball. */
    List<Mob> enemiesIn(Vec3 center, double radius) {
        return caster.serverLevel().getEntitiesOfClass(Mob.class, AABB.ofSize(center, radius * 2, radius * 2, radius * 2),
                m -> canHit(m) && m.getBoundingBox().distanceToSqr(center) <= radius * radius);
    }

    /**
     * Damage plus what the elements do. Leaves the target's hurt cooldown as it was, so that pulses and several spells
     * all count and never swallow a friend's sword hit.
     */
    boolean strike(Entity direct, Entity target, double amount, ResourceKey<DamageType> type) {
        if (!canHit(target) || !(owner(target) instanceof LivingEntity living)) {
            return false;
        }
        int before = living.invulnerableTime;
        living.invulnerableTime = 0;
        boolean hurt = target.hurt(new DamageSource(caster.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(type), direct, caster), (float) amount);
        living.invulnerableTime = before;
        if (hurt && living.isAlive()) {
            for (Element e : recipe.shape().elements()) {
                applyStatus(living, e);
            }
        }
        return hurt;
    }

    private void applyStatus(LivingEntity target, Element element) {
        SpellTuning.Status s = RpgDataLoader.spellTuning().status();
        switch (element) {
            case FIRE -> target.igniteForSeconds((float) s.burnSec());
            case ICE -> target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    ticks(s.slowSec()), s.slowLevel() - 1), caster);
            case LIGHTNING -> stun(target, s);
        }
    }

    /** Bosses shrug it off; others flinch the Epic Fight way, or stand rooted when Epic Fight does not know them. */
    private void stun(LivingEntity target, SpellTuning.Status s) {
        long now = caster.server.overworld().getGameTime();
        if (target.getType().is(Tags.EntityTypes.BOSSES) || STUN_IMMUNE.getOrDefault(target, 0L) > now) {
            return;
        }
        STUN_IMMUNE.put(target, now + ticks(s.stunSec() + s.stunImmuneSec()));
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        if (patch == null || !patch.applyStun(StunType.SHORT, (float) s.stunSec())) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks(s.stunSec()), 6), caster);
        }
    }

    private static int ticks(double sec) {
        return Math.max(1, (int) Math.round(sec * 20));
    }
}
