package dev.goddessrpg.compat.epicfight;

import dev.goddessrpg.item.GreatbowItem;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Short-lived server arrows. Vanilla arrow tracking supplies the client model and trajectory. */
public final class GreatbowArrow extends Arrow {
    public static final int FLIGHT_TICKS = 11;
    public static final float SPEED = 3.2F;

    private final GreatbowItem bow;
    private final float damage;
    private final boolean[] volleyXpGranted;
    private final int maxHits;
    private final Set<Integer> hitEntities = new HashSet<>();

    private GreatbowArrow(ServerPlayer player, GreatbowItem bow, float damage, boolean[] volleyXpGranted, int maxHits) {
        super(player.serverLevel(), player, new ItemStack(Items.ARROW), null);
        this.bow = bow;
        this.damage = damage;
        this.volleyXpGranted = volleyXpGranted;
        this.maxHits = maxHits;
        pickup = Pickup.DISALLOWED;
    }

    public boolean consumeXpGrant() {
        if (volleyXpGranted[0]) return false;
        volleyXpGranted[0] = true;
        return true;
    }

    public static void volley(ServerPlayer player, GreatbowItem bow, int charge, int count) {
        volley(player, bow, "archer_charge_shot", charge, 0, count);
    }

    public static void volley(ServerPlayer player, GreatbowItem bow, String move, int charge, int streak, int count) {
        var level = player.serverLevel();
        float yaw = player.getYRot();
        player.setYBodyRot(yaw);
        player.setYHeadRot(yaw);
        var forward = player.getLookAngle();
        var right = Vec3.directionFromRotation(0, yaw + 90);
        boolean[] volleyXpGranted = new boolean[]{false};
        float arrowDamage = BowPractice.damage(move, charge, streak);
        int maxHits = "archer_pierce_stance".equals(move) ? 4 : 1;
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians(BowPractice.spreadAngleDegrees(i, count));
            var dir = forward.scale(Math.cos(angle)).add(right.scale(Math.sin(angle)));
            var arrow = new GreatbowArrow(player, bow, arrowDamage, volleyXpGranted, maxHits);
            // The piercing shot flies dead straight, along the light it leaves behind.
            if (maxHits > 1) arrow.setNoGravity(true);
            arrow.shoot(dir.x, dir.y, dir.z, SPEED, 0);
            level.addFreshEntity(arrow);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1, 0.95F + charge * 0.05F);
    }

    @Override protected boolean canHitEntity(Entity target) {
        return target instanceof LivingEntity && target instanceof Enemy && getOwner() instanceof ServerPlayer owner
                && !owner.isAlliedTo(target) && !hitEntities.contains(target.getId()) && super.canHitEntity(target);
    }

    @Override protected void onHitEntity(EntityHitResult hit) {
        if (getOwner() instanceof ServerPlayer player && hit.getEntity() instanceof LivingEntity target
                && canHitEntity(target)) {
            target.invulnerableTime = 0;
            if (target.hurt(damageSources().arrow(this, player), damage)) {
                bow.onArrowHit(target);
                hitEntities.add(target.getId());
            } else {
                discard();
                return;
            }
        }
        if (hitEntities.size() >= maxHits) discard();
    }

    @Override protected void onHitBlock(BlockHitResult hit) { discard(); }
    @Override public boolean shouldBeSaved() { return false; }

    @Override public void tick() {
        if (tickCount >= FLIGHT_TICKS) {
            discard();
            return;
        }
        super.tick();
        if (!isRemoved() && getOwner() instanceof ServerPlayer player) {
            player.serverLevel().sendParticles(bow.particle(), getX(), getY(), getZ(), 1, .02, .02, .02, 0);
        }
    }
}
