package dev.goddessrpg.spell.entity;

import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Trait;
import dev.goddessrpg.rules.SpellTuning.FieldTiming;
import dev.goddessrpg.rules.SpellTuning.FormStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * An area on the ground: a short warning, then several pulses that share the spell's damage. Homing follows foes, pierce
 * ignores armour ({@link SpellHit#onIncomingDamage}), chain jumps at every pulse and explode opens it with one blast.
 */
public final class SpellField extends Entity implements SpellEntity {
    private static final EntityDataAccessor<Byte> ELEMENTS =
            SynchedEntityData.defineId(SpellField.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(SpellField.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DELAY =
            SynchedEntityData.defineId(SpellField.class, EntityDataSerializers.INT);

    private static final double HEIGHT = 2.5;
    private static final double GROUND_SEARCH = 12;
    private static final double STEP = 1.1;

    @Nullable
    private SpellHit hit;
    private FieldTiming timing;

    public SpellField(EntityType<? extends SpellField> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static SpellField create(SpellHit hit, FormStats form) {
        SpellField field = new SpellField(SpellEntities.FIELD.get(), hit.caster().level());
        field.hit = hit;
        field.timing = RpgDataLoader.spellTuning().field();
        field.entityData.set(ELEMENTS, SpellEntity.elementBits(hit.recipe().shape()));
        field.entityData.set(RADIUS, (float) hit.radius());
        field.entityData.set(DELAY, field.timing.delayTicks());
        field.setPos(ground(hit, form.range()));
        return field;
    }

    /** Under the first enemy or block the caster looks at, else as far as the spell reaches; dropped to the ground. */
    private static Vec3 ground(SpellHit hit, double range) {
        ServerPlayer p = hit.caster();
        Vec3 from = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        var block = p.level().clip(new ClipContext(from, from.add(look.scale(range)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        Vec3 to = block.getLocation();
        var foe = ProjectileUtil.getEntityHitResult(p.level(), p, from, to,
                p.getBoundingBox().expandTowards(to.subtract(from)).inflate(1), hit::canHit, 0.3F);
        // a little back from a wall, so that the search downwards starts in the open
        Vec3 top = foe != null ? SpellHit.owner(foe.getEntity()).position().add(0, 0.5, 0)
                : block.getType() == HitResult.Type.MISS ? to : to.subtract(look.scale(0.3)).add(0, 0.1, 0);
        var floor = p.level().clip(new ClipContext(top, top.subtract(0, GROUND_SEARCH, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, p));
        return floor.getLocation();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ELEMENTS, (byte) 1);
        builder.define(RADIUS, 3F);
        builder.define(DELAY, 10);
    }

    @Override
    @Nullable
    public SpellHit hit() {
        return hit;
    }

    public List<Element> elements() {
        return SpellEntity.elements(entityData.get(ELEMENTS));
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    /** False during the warning. */
    public boolean active() {
        return tickCount >= entityData.get(DELAY);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            particles();
            return;
        }
        if (hit == null || hit.caster().isRemoved()) {
            discard();
            return;
        }
        int age = tickCount - timing.delayTicks();
        if (age >= 0 && hit.has(Trait.HOMING)) {
            follow();
        }
        if (age >= 0 && age % timing.everyTicks() == 0) {
            pulse();
            if (age == 0) {
                hit.blast(this, position().add(0, 0.5, 0)); // now, while the foes are still in it
            }
        }
        if (tickCount >= timing.totalTicks()) {
            discard();
        }
    }

    private void pulse() {
        double r = radius();
        var box = getBoundingBox().inflate(r, 0, r).setMinY(getY() - 1).setMaxY(getY() + HEIGHT);
        double damage = hit.damage() / timing.pulses();
        List<LivingEntity> struck = new ArrayList<>();
        for (Mob m : level().getEntitiesOfClass(Mob.class, box, hit::canHit)) {
            // reaching in with the edge of the body is enough
            double reach = r + m.getBbWidth() / 2;
            if (m.position().subtract(position()).horizontalDistanceSqr() <= reach * reach) {
                struck.add(m);
                hit.strike(this, m, damage, SpellHit.SPELL_FIELD);
            }
        }
        hit.chain(this, struck, damage);
    }

    /** Slides towards the nearest foe along the ground; a wall or a drop higher than a step stops it. */
    private void follow() {
        Vec3 eye = position().add(0, 1, 0);
        LivingEntity prey = hit.enemiesIn(eye, hit.effects().homingRange()).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (prey == null) {
            return;
        }
        Vec3 way = prey.position().subtract(position()).multiply(1, 0, 1);
        double step = Math.min(hit.effects().homingDrift(), way.length());
        if (step < 0.01) {
            return;
        }
        Vec3 to = position().add(way.normalize().scale(step));
        var floor = level().clip(new ClipContext(to.add(0, STEP, 0), to.subtract(0, STEP, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, this));
        if (floor.getType() != HitResult.Type.MISS && !floor.isInside()) {
            setPos(floor.getLocation());
            hasImpulse = true; // tells the clients now, not at the next regular update
        }
    }

    private void particles() {
        List<Element> elements = elements();
        for (int i = 0; i < (active() ? 14 : 10); i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            // the warning draws only the rim
            double r = radius() * (active() && i % 2 == 0 ? Math.sqrt(random.nextDouble()) : 1);
            level().addParticle(SpellEntity.particle(elements.get(i % elements.size())), getX() + Math.cos(angle) * r,
                    getY() + 0.1, getZ() + Math.sin(angle) * r, 0, active() ? 0.06 : 0, 0);
        }
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
