package dev.goddessrpg.spell.entity;

import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellTuning.FieldTiming;
import dev.goddessrpg.rules.SpellTuning.FormStats;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** An area on the ground: a short warning, then several pulses that share the spell's damage. */
public final class SpellField extends Entity implements SpellEntity {
    private static final EntityDataAccessor<Byte> ELEMENTS =
            SynchedEntityData.defineId(SpellField.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(SpellField.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DELAY =
            SynchedEntityData.defineId(SpellField.class, EntityDataSerializers.INT);

    private static final double HEIGHT = 2.5;
    private static final double GROUND_SEARCH = 12;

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
        field.entityData.set(RADIUS, (float) form.radius());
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
        if (age >= 0 && age % timing.everyTicks() == 0) {
            pulse();
        }
        if (tickCount >= timing.totalTicks()) {
            discard();
        }
    }

    private void pulse() {
        double r = radius();
        var box = getBoundingBox().inflate(r, 0, r).setMinY(getY() - 1).setMaxY(getY() + HEIGHT);
        for (Mob m : level().getEntitiesOfClass(Mob.class, box, hit::canHit)) {
            // reaching in with the edge of the body is enough
            double reach = r + m.getBbWidth() / 2;
            if (m.position().subtract(position()).horizontalDistanceSqr() <= reach * reach) {
                hit.strike(this, m, hit.damage() / timing.pulses(), SpellHit.SPELL_FIELD);
            }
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
