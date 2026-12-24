package dev.goddessrpg.skill.client;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.compat.epicfight.GreatbowArrow;
import dev.goddessrpg.compat.epicfight.PierceShot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Light of the piercing shot: gathering rings, a beam wound by two spirals, shock rings, skid dust and a short shake. */
@EventBusSubscriber(modid = GoddessRpg.MODID, value = Dist.CLIENT)
public final class PierceEffects {
    /** Main and second colour per bow, in {@code GreatbowItem.Type} order. */
    private static final int[][] COLORS = {
            {0xE8C878, 0xFFF3D0}, {0xB8C8DC, 0xF6D98A}, {0x9CDC6C, 0xFFB04A}, {0xFF7A1C, 0xFFD85A}, {0xE0463C, 0xFFE0B8},
            {0x7AD4FF, 0xFFFFFF}, {0xF07CC0, 0xB070E0}, {0xFFD83C, 0x6FE0C0}, {0x7C74E8, 0xC4E8FF}, {0xFFB428, 0xFF6A24},
            {0xF0708C, 0x5CE0D0}, {0xA848F0, 0x3A2050}, {0x64B4FF, 0x8FF1D7}};
    private static final int[] PRACTICE = {0xDDE8FF, 0xFFFFFF};
    private static final int WHITE = 0xFFFFFF;
    private static final int MAX_ACTIVE = 8;
    private static final double VIEW_RANGE = 64;
    private static final int SHAKE_TICKS = 9;
    private static final int SKID_TICKS = 7;

    private static final List<Active> ACTIVE = new ArrayList<>();
    private static int shake;

    private static final class Active {
        final PierceShot shot;
        final int main, second;
        Vec3 from, dir, right, up;
        double travelled, length;
        boolean blocked;
        int age;

        Active(PierceShot shot) {
            this.shot = shot;
            int[] c = shot.bow() >= 0 && shot.bow() < COLORS.length ? COLORS[shot.bow()] : PRACTICE;
            main = c[0];
            second = c[1];
        }

        void aim(Vec3 direction) {
            dir = direction;
            right = dir.cross(new Vec3(0, 1, 0));
            right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
            up = right.cross(dir);
        }

        Vec3 around(Vec3 centre, double angle, double radius) {
            return centre.add(right.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
        }
    }

    /** A coloured spark that glows by itself, so the shot stays bright at night and in caves. */
    private static void light(ClientLevel level, int rgb, Vec3 at, Vec3 speed, float size, int life) {
        var mc = Minecraft.getInstance();
        if (mc.options.particles().get() == ParticleStatus.MINIMAL && level.random.nextInt(4) != 0
                || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > VIEW_RANGE * VIEW_RANGE) return;
        var particle = mc.particleEngine.createParticle(ParticleTypes.END_ROD, at.x, at.y, at.z, speed.x, speed.y, speed.z);
        if (particle instanceof SimpleAnimatedParticle spark) {
            spark.setColor(rgb);
            spark.setFadeColor(rgb);
            spark.scale(size);
            spark.setLifetime(life);
        }
    }

    public static void start(PierceShot shot) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        Entity archer = level.getEntity(shot.entity());
        if (archer == null) return;
        ACTIVE.removeIf(a -> a.shot.entity() == shot.entity() && a.shot.chargeTicks() > 0);
        if (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.removeFirst();
        var active = new Active(shot);
        ACTIVE.add(active);
        if (shot.chargeTicks() > 0) {
            sound(level, archer, SoundEvents.RESPAWN_ANCHOR_CHARGE, .7F, 1.35F);
            return;
        }
        active.aim(shot.direction());
        active.from = archer.getEyePosition().add(0, -.1, 0);
        Vec3 end = active.from.add(active.dir.scale(GreatbowArrow.SPEED * GreatbowArrow.FLIGHT_TICKS));
        var wall = level.clip(new ClipContext(active.from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, archer));
        active.blocked = wall.getType() != HitResult.Type.MISS;
        active.length = active.from.distanceTo(wall.getLocation());
        active.travelled = .8;
        sound(level, archer, SoundEvents.WARDEN_SONIC_BOOM, .8F, 1.4F);
        sound(level, archer, SoundEvents.TRIDENT_RIPTIDE_3.value(), 1, .8F);
        Vec3 muzzle = active.from.add(active.dir.scale(1.3));
        light(level, WHITE, muzzle, Vec3.ZERO, 4, 4);
        ring(level, active, active.main, muzzle, .5, 32, .3);
        ring(level, active, active.second, muzzle, .4, 24, .19);
        ring(level, active, WHITE, muzzle, .3, 16, .1);
        if (archer == Minecraft.getInstance().player) shake = SHAKE_TICKS;
    }

    private static void sound(ClientLevel level, Entity at, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    private static void add(ClientLevel level, ParticleOptions particle, Vec3 at, Vec3 speed) {
        level.addParticle(particle, at.x, at.y, at.z, speed.x, speed.y, speed.z);
    }

    private static void ring(ClientLevel level, Active a, int rgb, Vec3 centre, double radius, int points,
                             double speed) {
        for (int i = 0; i < points; i++) {
            Vec3 at = a.around(centre, 2 * Math.PI * i / points, radius);
            light(level, rgb, at, at.subtract(centre).normalize().scale(speed), 1.4F, 14);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            shake = 0;
            return;
        }
        if (mc.isPaused()) return;
        if (shake > 0) shake--;
        ACTIVE.removeIf(a -> {
            Entity archer = mc.level.getEntity(a.shot.entity());
            if (archer == null || !archer.isAlive()) return true;
            a.age++;
            return a.shot.chargeTicks() > 0 ? gather(mc.level, a, archer) : fly(mc.level, a, archer);
        });
    }

    /** Light drawn into the bow while a ring opens under the archer. */
    private static boolean gather(ClientLevel level, Active a, Entity archer) {
        double done = Math.min(1, (double) a.age / a.shot.chargeTicks());
        a.aim(archer.getViewVector(1));
        Vec3 bow = archer.getEyePosition().add(0, -.45, 0).add(a.dir.scale(.9));
        double radius = .2 + 1.9 * (1 - done) * (1 - done);
        for (int i = 0; i < 6; i++) {
            Vec3 at = a.around(bow, a.age * .4 + i * Math.PI / 3, radius);
            light(level, i % 2 == 0 ? a.main : a.second, at, bow.subtract(at).scale(.12), 1.1F, 9);
        }
        if (done > .5) light(level, WHITE, bow, Vec3.ZERO, 1.5F + 2 * (float) done, 3);
        if (a.age % 2 == 0) {
            double ground = .4 + 1.5 * done;
            for (int i = 0; i < 16; i++) {
                double angle = i * Math.PI / 8 + a.age * .1;
                light(level, i % 4 == 0 ? a.second : a.main,
                        archer.position().add(Math.cos(angle) * ground, .12, Math.sin(angle) * ground), new Vec3(0, .02, 0), 1, 8);
            }
        }
        return a.age >= a.shot.chargeTicks() + 3;
    }

    /** The beam grows at the arrow's own speed and stops at the first wall. */
    private static boolean fly(ClientLevel level, Active a, Entity archer) {
        if (a.age <= SKID_TICKS && archer.onGround()) {
            var ground = level.getBlockState(archer.getOnPos());
            if (!ground.isAir()) {
                for (int i = 0; i < 5; i++) {
                    add(level, new BlockParticleOption(ParticleTypes.BLOCK, ground),
                            archer.position().add((level.random.nextDouble() - .5) * .8, .1, (level.random.nextDouble() - .5) * .8),
                            new Vec3(a.dir.x * .25, .12, a.dir.z * .25));
                }
            }
        }
        double end = Math.min(a.length, a.travelled + GreatbowArrow.SPEED * Math.pow(.99, a.age - 1));
        for (double d = a.travelled; d < end; d += .32) {
            Vec3 at = a.from.add(a.dir.scale(d));
            light(level, WHITE, at, Vec3.ZERO, 2.2F, 9);
            for (int arm = 0; arm < 2; arm++) {
                double angle = d * 1.5 + arm * Math.PI;
                Vec3 out = a.around(Vec3.ZERO, angle, 1);
                light(level, arm == 0 ? a.main : a.second, at.add(out.scale(.55)), out.scale(.03), 1.5F, 16);
            }
        }
        if (a.travelled < a.length && a.age % 2 == 0) ring(level, a, a.main, a.from.add(a.dir.scale(end)), .6, 20, .14);
        boolean arrived = a.travelled < a.length && end >= a.length;
        a.travelled = Math.max(a.travelled, end);
        if (arrived && a.blocked) {
            Vec3 at = a.from.add(a.dir.scale(a.length - .2));
            add(level, ParticleTypes.EXPLOSION, at, Vec3.ZERO);
            ring(level, a, a.second, at, .4, 24, .25);
        }
        return a.age >= GreatbowArrow.FLIGHT_TICKS;
    }

    /** Follows the game's "distortion effects" setting, so 0% turns it off. The aim itself does not move. */
    @SubscribeEvent
    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        if (shake <= 0) return;
        double left = shake - event.getPartialTick();
        if (left <= 0) return;
        double power = left / SHAKE_TICKS * Minecraft.getInstance().options.screenEffectScale().get();
        event.setPitch(event.getPitch() - (float) (1.3 * power * Math.abs(Math.cos(left * 1.9))));
        event.setRoll(event.getRoll() + (float) (1.6 * power * Math.sin(left * 2.4)));
    }
}
