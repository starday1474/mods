package dev.goddessrpg.spell.entity;

import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Trait;
import dev.goddessrpg.rules.SpellTuning.FormStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Bolt, orb and spear: a flight that ends at the first enemy or block, where an orb bursts. Pierce goes on
 * through foes, homing bends the flight, explode and chain happen at every contact. */
public final class SpellProjectile extends Projectile implements SpellEntity {
    private static final EntityDataAccessor<Byte> FORM =
            SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> ELEMENTS =
            SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.BYTE);

    /** Cosine of how far off its course a homing spell notices foes: 60 degrees. */
    private static final double NOTICE = 0.5;

    /** No trail this close to the caster's eyes: it would hide what they aim at. */
    private static final double CLEAR_VIEW = 4;

    @Nullable
    private SpellHit hit;
    private double rangeLeft;
    private int piercesLeft;
    /** Foes that took the main damage already. */
    private final Set<Entity> struck = new HashSet<>();
    /** The foe a homing spell follows. */
    @Nullable
    private LivingEntity prey;

    public SpellProjectile(EntityType<? extends SpellProjectile> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    static SpellProjectile create(SpellHit hit, FormStats form) {
        var p = hit.caster();
        SpellProjectile spell = new SpellProjectile(SpellEntities.PROJECTILE.get(), p.level());
        spell.hit = hit;
        spell.rangeLeft = form.range();
        spell.piercesLeft = hit.has(Trait.PIERCE) ? hit.effects().pierceFoes() : 0;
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
        if (hit.has(Trait.HOMING)) {
            motion = steer(from, motion);
        }
        double step = Math.min(motion.length(), rangeLeft);
        rangeLeft -= step;
        Vec3 to = from.add(motion.normalize().scale(step));
        BlockHitResult block = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        boolean wall = block.getType() != HitResult.Type.MISS;
        if (wall) {
            // just short of the block, so that a burst is not already inside it
            to = block.getLocation().subtract(motion.normalize().scale(0.05));
        }
        // a fast spell can meet several foes in one tick
        for (EntityHitResult foe; (foe = nextFoe(from, to)) != null; from = foe.getLocation()) {
            setPos(foe.getLocation());
            impact(foe.getEntity());
            if (piercesLeft-- <= 0) {
                discard();
                return;
            }
        }
        setPos(to);
        if (wall || rangeLeft <= 0) {
            impact(null);
            discard();
        }
    }

    @Nullable
    private EntityHitResult nextFoe(Vec3 from, Vec3 to) {
        return ProjectileUtil.getEntityHitResult(level(), this, from, to, new AABB(from, to).inflate(1),
                e -> hit.canHit(e) && !struck.contains(SpellHit.owner(e)), (float) hit.form().width());
    }

    /** Turns towards the foe it follows; one that is passed is given up, or the spell would circle it. */
    private Vec3 steer(Vec3 from, Vec3 motion) {
        Vec3 heading = motion.normalize();
        if (prey != null && (!hit.canHit(prey) || struck.contains(prey) || towards(from, prey).dot(heading) < 0)) {
            prey = null;
        }
        if (prey == null) {
            prey = hit.enemiesIn(from, hit.effects().homingRange()).stream()
                    .filter(m -> !struck.contains(m) && towards(from, m).dot(heading) > NOTICE)
                    .max(Comparator.comparingDouble(m -> towards(from, m).dot(heading) - from.distanceTo(m.position()) / 40))
                    .orElse(null);
        }
        if (prey == null) {
            return motion;
        }
        Vec3 wanted = towards(from, prey);
        double angle = Math.acos(Math.clamp(wanted.dot(heading), -1, 1));
        double most = Math.toRadians(hit.effects().homingTurnDeg());
        if (angle < 1e-3) {
            return motion;
        }
        // rotate within the plane of both directions
        double part = Math.min(1, most / angle);
        Vec3 turned = heading.scale(Math.sin((1 - part) * angle)).add(wanted.scale(Math.sin(part * angle)))
                .normalize().scale(motion.length());
        setDeltaMovement(turned);
        ProjectileUtil.rotateTowardsMovement(this, 1F);
        hasImpulse = true; // tells the clients now, not at the next regular update
        return turned;
    }

    private static Vec3 towards(Vec3 from, LivingEntity foe) {
        return foe.getBoundingBox().getCenter().subtract(from).normalize();
    }

    /** Everything one contact does, where the spell is now. No foe takes the main damage twice from one cast. */
    private void impact(@Nullable Entity foe) {
        Vec3 at = position();
        double radius = hit.radius();
        List<LivingEntity> now = new ArrayList<>();
        if (foe != null && SpellHit.owner(foe) instanceof LivingEntity body) {
            now.add(body);
            hit.strike(this, foe, hit.damage(), SpellHit.SPELL);
        }
        if (radius > 0) {
            for (LivingEntity other : hit.enemiesIn(at, radius)) {
                if (!now.contains(other) && !struck.contains(other)) {
                    now.add(other);
                    hit.strike(this, other, hit.damage(), SpellHit.SPELL);
                }
            }
        }
        struck.addAll(now);
        double spread = Math.max(0.15, radius / 2.5);
        for (Element e : elements()) {
            ((ServerLevel) level()).sendParticles(SpellEntity.particle(e), at.x, at.y, at.z,
                    radius > 0 ? 40 : 14, spread, spread, spread, 0.05);
        }
        hit.blast(this, at);
        hit.chain(this, now, hit.damage());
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
