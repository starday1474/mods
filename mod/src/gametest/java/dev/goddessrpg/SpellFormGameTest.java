package dev.goddessrpg;

import com.mojang.authlib.GameProfile;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.mana.ManaAttachment;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.GrowthTuning;
import dev.goddessrpg.rules.RpgClass;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRecipe.Cast;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import dev.goddessrpg.rules.StarResult;
import dev.goddessrpg.spell.SpellCasting;
import dev.goddessrpg.spell.entity.SpellHit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** Every form with every element against real mobs: does it arrive, how much does it do, what does it leave behind. */
@GameTestHolder(GoddessRpg.MODID)
public class SpellFormGameTest {
    private static final double DAMAGE = 10;

    private static ServerPlayer mage(GameTestHelper h) {
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new GameProfile(UUID.randomUUID(), "test-mage"), ClientInformation.createDefault());
        RpgAttachments.set(p, RpgPlayerData.EMPTY.withResult(RpgClass.REAR_DEALER, "elementalist",
                new StarResult(Map.of(), Map.of()), List.of(), GrowthTuning.DEFAULT));
        ManaAttachment.refill(p);
        p.setPos(h.absoluteVec(new Vec3(1, 2, 2.4)));
        return p;
    }

    private static <T extends Mob> T dummy(GameTestHelper h, EntityType<T> type, double x, double z) {
        T m = h.spawn(type, new Vec3(x, 1, z));
        m.setNoAi(true);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        m.getAttribute(Attributes.ARMOR).setBaseValue(0);
        m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        m.setHealth(100);
        return m;
    }

    /** Player.lookAt sends a packet, which a connectionless player cannot. */
    private static void look(ServerPlayer p, LivingEntity at) {
        Vec3 d = at.getBoundingBox().getCenter().subtract(p.getEyePosition());
        p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
    }

    private static void cast(ServerPlayer p, LivingEntity at, Form f, Element... e) {
        look(p, at);
        SpellHit.launch(new SpellHit(p, new SpellRecipe(new Shape(f, List.of(e), List.of()), Cast.CHANT), DAMAGE, 6));
    }

    private static double lost(LivingEntity m) {
        return 100 - m.getHealth();
    }

    private static void expect(GameTestHelper h, boolean ok, String msg) {
        if (!ok) {
            h.fail(msg);
        }
    }

    private static void eachElement(GameTestHelper h, Form f, int wait, int index) {
        if (index == Element.values().length) {
            h.succeed();
            return;
        }
        Element e = Element.values()[index];
        Husk husk = dummy(h, EntityType.HUSK, 1.5, 4.4);
        ServerPlayer p = mage(h);
        cast(p, husk, f, e);
        boolean[] stunned = {false};
        for (int t = 1; t <= wait; t++) {
            h.runAfterDelay(t, () -> {
                LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(husk, LivingEntityPatch.class);
                stunned[0] |= patch != null && patch.isStunned() || husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                        && husk.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 6;
            });
        }
        h.runAfterDelay(wait, () -> {
            String what = f + " " + e + ": lost " + lost(husk);
            // the burn adds one damage a second on top
            double burn = e == Element.FIRE ? wait / 20.0 + 2 : 0;
            expect(h, lost(husk) >= DAMAGE - 0.01 && lost(husk) <= DAMAGE + burn + 0.01, what);
            var slow = husk.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            switch (e) {
                case FIRE -> expect(h, husk.getRemainingFireTicks() > 0, what + ", not burning");
                case ICE -> expect(h, slow != null && slow.getAmplifier() == 1, what + ", slow " + slow);
                case LIGHTNING -> expect(h, stunned[0], what + ", never stunned");
            }
            expect(h, Math.abs(RpgAttachments.get(p).xpOf(Field.ELEMENTAL)) > 0, what + ", no xp");
            husk.discard();
            eachElement(h, f, wait, index + 1);
        });
    }

    @GameTest(template = "arena", timeoutTicks = 100)
    @PrefixGameTestTemplate(false)
    public static void boltWithEveryElement(GameTestHelper h) {
        eachElement(h, Form.BOLT, 10, 0);
    }

    @GameTest(template = "arena", timeoutTicks = 100)
    @PrefixGameTestTemplate(false)
    public static void orbWithEveryElement(GameTestHelper h) {
        eachElement(h, Form.ORB, 15, 0);
    }

    @GameTest(template = "arena", timeoutTicks = 100)
    @PrefixGameTestTemplate(false)
    public static void spearWithEveryElement(GameTestHelper h) {
        eachElement(h, Form.SPEAR, 10, 0);
    }

    @GameTest(template = "arena", timeoutTicks = 300)
    @PrefixGameTestTemplate(false)
    public static void fieldWithEveryElement(GameTestHelper h) {
        eachElement(h, Form.FIELD, 75, 0);
    }

    @GameTest(template = "arena", timeoutTicks = 100)
    @PrefixGameTestTemplate(false)
    public static void onlyOrbAndFieldReachTheNeighbour(GameTestHelper h) {
        Husk a = dummy(h, EntityType.HUSK, 1.5, 4.4);
        Husk b = dummy(h, EntityType.HUSK, 2.9, 4.4);
        cast(mage(h), a, Form.BOLT, Element.ICE);
        h.runAfterDelay(10, () -> {
            expect(h, lost(a) > 9 && lost(b) == 0, "bolt " + lost(a) + " " + lost(b));
            cast(mage(h), a, Form.ORB, Element.ICE);
        });
        h.runAfterDelay(25, () -> {
            expect(h, Math.abs(lost(a) - 20) < 0.1 && Math.abs(lost(b) - 10) < 0.1, "orb " + lost(a) + " " + lost(b));
            h.succeed();
        });
    }

    @GameTest(template = "arena", timeoutTicks = 160)
    @PrefixGameTestTemplate(false)
    public static void friendsAndAnimalsAreSafeAndBlocksStay(GameTestHelper h) {
        ServerPlayer p = mage(h);
        ServerPlayer friend = mage(h);
        friend.setPos(h.absoluteVec(new Vec3(1.2, 1, 3.4)));
        Cow cow = dummy(h, EntityType.COW, 1.5, 4.4);
        Wolf wolf = dummy(h, EntityType.WOLF, 0.6, 4.4);
        wolf.setTame(true, false);
        wolf.setOwnerUUID(p.getUUID());
        h.setBlock(3, 1, 5, Blocks.GLASS);
        SpellHit any = new SpellHit(p, new SpellRecipe(new Shape(Form.BOLT, List.of(Element.FIRE), List.of()), Cast.CHANT), 1, 1);
        expect(h, !any.canHit(p) && !any.canHit(friend) && !any.canHit(cow) && !any.canHit(wolf), "friend listed as a target");
        for (Form f : Form.values()) {
            cast(p, cow, f, Element.FIRE, Element.LIGHTNING);
        }
        h.runAfterDelay(80, () -> {
            expect(h, lost(cow) == 0 && lost(wolf) == 0 && friend.getHealth() == friend.getMaxHealth(),
                    "hurt: cow " + lost(cow) + " wolf " + lost(wolf) + " friend " + friend.getHealth());
            expect(h, !cow.isOnFire(), "cow on fire");
            h.assertBlockPresent(Blocks.GLASS, 3, 1, 5);
            h.succeed();
        });
    }

    @GameTest(template = "arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void blocksStopSpellsAndArmourCounts(GameTestHelper h) {
        Husk behind = dummy(h, EntityType.HUSK, 1.5, 5.3);
        for (int x = 0; x < 4; x++) {
            for (int y = 1; y < 6; y++) {
                h.setBlock(x, y, 4, Blocks.GLASS);
            }
        }
        Husk plated = dummy(h, EntityType.HUSK, 4.5, 2.4);
        plated.getAttribute(Attributes.ARMOR).setBaseValue(20);
        cast(mage(h), behind, Form.SPEAR, Element.ICE);
        cast(mage(h), plated, Form.BOLT, Element.ICE);
        h.runAfterDelay(12, () -> {
            expect(h, lost(behind) == 0, "went through a wall: " + lost(behind));
            expect(h, lost(plated) > 0 && lost(plated) < 8, "armour ignored: " + lost(plated));
            h.succeed();
        });
    }

    /** From the cast itself: chant, release, flight, damage of the real numbers, one xp grant. */
    @GameTest(template = "arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void castSpellHitsWithTheComputedDamage(GameTestHelper h) {
        Husk husk = dummy(h, EntityType.HUSK, 1.5, 4.4);
        ServerPlayer p = mage(h);
        look(p, husk);
        var r = SpellCasting.begin(p, new SpellRecipe(new Shape(Form.SPEAR, List.of(Element.ICE), List.of()), Cast.CHANT), false);
        expect(h, r == dev.goddessrpg.skill.SkillService.CastResult.OK, "begin " + r);
        h.runAfterDelay(40, () -> {
            // spear 14 x ice 0.9, +3 % for each starting level of the talent
            double expected = 12.6 * (1 + 0.03 * RpgAttachments.get(p).levelOf(Field.ELEMENTAL));
            expect(h, Math.abs(lost(husk) - expected) < 0.01, "lost " + lost(husk));
            double share = 14.0 / 6.0;
            double base = RpgDataLoader.tuning().hitXp() * share;
            double xp = RpgAttachments.get(p).xpOf(Field.ELEMENTAL);
            expect(h, xp > base * 0.5 && xp < base * 1.6, "xp " + xp + " base " + base);
            h.succeed();
        });
    }

    @GameTest(template = "arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void lightningCannotLockAFoe(GameTestHelper h) {
        Husk husk = dummy(h, EntityType.HUSK, 1.5, 4.4);
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(husk, LivingEntityPatch.class);
        int[] stunnedTicks = {0};
        for (int t = 1; t <= 45; t++) {
            int now = t;
            h.runAfterDelay(t, () -> {
                if (now % 8 == 1) {
                    cast(mage(h), husk, Form.BOLT, Element.LIGHTNING);
                }
                boolean rooted = husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
                stunnedTicks[0] += rooted || patch != null && patch.isStunned() ? 1 : 0;
            });
        }
        h.runAfterDelay(47, () -> {
            expect(h, lost(husk) > 45, "hits lost: " + lost(husk));
            expect(h, stunnedTicks[0] > 0 && stunnedTicks[0] < 30, "stunned for " + stunnedTicks[0] + " ticks of 45");
            h.succeed();
        });
    }
}
