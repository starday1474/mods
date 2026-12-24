package dev.goddessrpg.spell.entity;

import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellTuning.FormStats;
import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Bolt, orb and spear: a straight flight that ends at the first enemy or block. An orb bursts there. */
public final class SpellProjectile extends Projectile implements SpellEntity {
    private static final EntityDataAccessor<Byte> FORM =
            SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> ELEMENTS =
            SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.BYTE);

    /** No trail this close to the caster's eyes: it would hide what they aim at. */
    private static final double CLEAR_VIEW = 4;

    @Nullable
    private SpellHit hit;
    private double rangeLeft;

    public SpellProjectile(EntityType<? extends SpellProjectile> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    static SpellProjectile create(SpellHit hit, FormStats form) {
        var p = hit.caster();
        SpellProjectile spell = new SpellProjectile(SpellEntities.PROJECTILE.get(), p.level());
        spell.hit = hit;
        spell.rangeLeft = form.range();
        spell.setOwner(p);
        spell.entityData.set(FORM, (byte) hit.recipe().shape().form().ordinal());
        spell.entityData.set(ELEMENTS, SpellEntity.elementBits(hit.recipe().shape()));
        // from the eye, so that nothing close by is skipped and it goes exactly where the crosshair is
        spell.setPos(p.getEyePosition());
        Vec3 motion = p.getLookAngle().scale(form.speed());
        spell.setDeltaMovement(motion);
        ProjectileUtil.rotateTowardsMovement(spell, 1F);
        return spell;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(FORM, (byte) 0);
        builder.define(ELEMENTS, (byte) 1);
    }

    @Override
    @Nullable
    public SpellHit hit() {
        return hit;
    }

    public Form form() {
        return Form.values()[Math.floorMod(entityData.get(FORM), Form.values().length)];
    }

    public List<Element> elements() {
        return SpellEntity.elements(entityData.get(ELEMENTS));
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 from = position();
        Vec3 motion = getDeltaMovement();
        if (level().isClientSide) {
            trail(from, motion);
            setPos(from.add(motion));
            return;
        }
        if (hit == null || hit.caster().isRemoved() || rangeLeft <= 0 || motion.lengthSqr() < 1e-6) {
            discard();
            return;
        }
        double step = Math.min(motion.length(), rangeLeft);
        rangeLeft -= step;
        Vec3 to = from.add(motion.normalize().scale(step));
        BlockHitResult block = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (block.getType() != HitResult.Type.MISS) {
            to = block.getLocation();
        }
        EntityHitResult foe = ProjectileUtil.getEntityHitResult(level(), this, from, to,
                getBoundingBox().expandTowards(to.subtract(from)).inflate(1), hit::canHit, (float) hit.form().width());
        if (foe != null) {
            impact(foe.getEntity(), foe.getLocation());
        } else if (block.getType() != HitResult.Type.MISS || rangeLeft <= 0) {
            impact(null, to);
        } else {
            setPos(to);
        }
    }

    private void impact(@Nullable Entity foe, Vec3 at) {
        setPos(at);
        if (foe != null) {
            hit.strike(this, foe, hit.damage(), SpellHit.SPELL);
        }
        double radius = hit.form().radius();
        if (radius > 0) {
            for (var other : hit.enemiesIn(at, radius)) {
                if (foe == null || other != SpellHit.owner(foe)) {
                    hit.strike(this, other, hit.damage(), SpellHit.SPELL);
                }
            }
        }
        double spread = Math.max(0.15, radius / 2.5);
        for (Element e : elements()) {
            ((ServerLevel) level()).sendParticles(SpellEntity.particle(e), at.x, at.y, at.z,
                    radius > 0 ? 40 : 14, spread, spread, spread, 0.05);
        }
        discard();
    }

    private void trail(Vec3 from, Vec3 motion) {
        List<Element> elements = elements();
        boolean orb = form() == Form.ORB;
        int count = orb ? 6 : (int) Math.ceil(motion.length() * (form() == Form.SPEAR ? 5 : 3));
        double spread = orb ? 0.35 : 0.04;
        for (int i = 0; i < count; i++) {
            Vec3 at = from.add(motion.scale((double) i / count));
            if (getOwner() != null && at.distanceToSqr(getOwner().getEyePosition()) < CLEAR_VIEW * CLEAR_VIEW) {
                continue;
            }
            level().addParticle(SpellEntity.particle(elements.get(i % elements.size())), at.x + random.nextGaussian() * spread,
                    at.y + random.nextGaussian() * spread, at.z + random.nextGaussian() * spread, 0, 0, 0);
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
