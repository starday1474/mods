package dev.goddessrpg.spell.entity;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.rules.HiddenSpells.Boost;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Trait;
import dev.goddessrpg.rules.SpellTuning;
import dev.goddessrpg.rules.SpellTuning.FormStats;
import dev.goddessrpg.rules.SpellTuning.TraitEffects;
import dev.goddessrpg.skill.MobEffectSkill;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;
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
    private final TraitEffects effects;
    private final double radius;
    private boolean xpTaken;

    /** {@code damage}: of one direct hit; {@code mana}: what it cost, which decides the proficiency it earns. */
    public SpellHit(ServerPlayer caster, SpellRecipe recipe, double damage, double mana) {
        this.caster = caster;
        this.recipe = recipe;
        this.damage = damage;
        this.mana = mana;
        Boost boost = RpgDataLoader.hiddenSpells().boostOf(recipe.shape());
        this.effects = RpgDataLoader.spellTuning().traitEffects().boosted(boost);
        this.radius = form().radius() > 0 ? form().radius() + boost.radius() : 0;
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

    /** Trait numbers of this spell, a hidden spell's own included. */
    TraitEffects effects() {
        return effects;
    }

    public boolean has(Trait trait) {
        return recipe.shape().traits().contains(trait);
    }

    /** Of the burst or area; 0 for a spell that only touches one foe. */
    double radius() {
        return radius;
    }

    /** The blast adds its area to the burst's, so it always reaches past it. */
    double blastRadius() {
        return Math.hypot(effects.blastRadius(), radius);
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

    /** Enemies whose body reaches into the ball and who are not behind a wall. */
    List<LivingEntity> enemiesIn(Vec3 center, double radius) {
        return new ArrayList<>(caster.serverLevel().getEntitiesOfClass(Mob.class,
                AABB.ofSize(center, radius * 2, radius * 2, radius * 2),
                m -> canHit(m) && m.getBoundingBox().distanceToSqr(center) <= radius * radius && open(center, m)));
    }

    /** Whether no block stands between the point and the foe's middle or eyes. */
    boolean open(Vec3 from, Entity foe) {
        return clear(from, foe.getBoundingBox().getCenter()) || clear(from, foe.getEyePosition());
    }

    private boolean clear(Vec3 from, Vec3 to) {
        return caster.serverLevel().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                caster)).getType() == HitResult.Type.MISS;
    }

    /** Explode: everyone near takes a share of the damage, the foe that was hit included. Once per impact. */
    void blast(Entity direct, Vec3 at) {
        if (!has(Trait.EXPLODE)) {
            return;
        }
        double r = blastRadius();
        for (LivingEntity foe : enemiesIn(at, r)) {
            strike(direct, foe, damage * effects.blastDamage(), SPELL_FIELD);
        }
        ServerLevel level = caster.serverLevel();
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 1 + (int) r, r / 4, r / 8, r / 4, 0);
        for (Element e : recipe.shape().elements()) {
            level.sendParticles(SpellEntity.particle(e), at.x, at.y + 0.3, at.z, 30, r / 3, r / 4, r / 3, 0.12);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.6F, 1.5F);
    }

    /**
     * Chain: from every foe just struck the spell jumps on, to the nearest foe each time, first to those not struck yet.
     * A foe takes at most one jump per impact, so a crowd never multiplies the damage.
     */
    void chain(Entity direct, Collection<LivingEntity> struck, double baseDamage) {
        if (!has(Trait.CHAIN)) {
            return;
        }
        var trait = RpgDataLoader.spellTuning().traits().get(Trait.CHAIN);
        Set<LivingEntity> reached = new HashSet<>();
        for (LivingEntity first : struck) {
            LivingEntity from = first;
            for (int i = 0; i < trait.arcs(); i++) {
                LivingEntity next = nextInChain(from, struck, reached);
                if (next == null) {
                    break;
                }
                reached.add(next);
                drawArc(from.getBoundingBox().getCenter(), next.getBoundingBox().getCenter());
                strike(direct, next, baseDamage * trait.arcDamage(), SPELL_FIELD);
                from = next;
            }
        }
    }

    @Nullable
    private LivingEntity nextInChain(LivingEntity from, Collection<LivingEntity> struck, Set<LivingEntity> reached) {
        Vec3 at = from.getBoundingBox().getCenter();
        List<LivingEntity> near = enemiesIn(at, effects.arcRange());
        near.removeIf(m -> m == from || reached.contains(m));
        return near.stream().min(Comparator.<LivingEntity, Boolean>comparing(struck::contains)
                .thenComparingDouble(m -> m.distanceToSqr(from))).orElse(null);
    }

    private void drawArc(Vec3 from, Vec3 to) {
        List<Element> elements = recipe.shape().elements();
        int points = Math.max(2, (int) (from.distanceTo(to) * 2));
        for (int i = 1; i < points; i++) {
            Vec3 at = from.lerp(to, (double) i / points);
            caster.serverLevel().sendParticles(SpellEntity.particle(elements.get(i % elements.size())),
                    at.x, at.y, at.z, 1, 0.08, 0.08, 0.08, 0);
        }
    }

    /** A piercing area ignores part of the armour; a piercing flight goes through foes instead. */
    public static void onIncomingDamage(LivingIncomingDamageEvent e) {
        if (e.getSource().getDirectEntity() instanceof SpellField field && field.hit() != null
                && field.hit().has(Trait.PIERCE)) {
            float kept = (float) (1 - field.hit().effects.armorIgnored());
            e.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * kept);
        }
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
