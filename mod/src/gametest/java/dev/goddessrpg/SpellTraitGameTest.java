package dev.goddessrpg;

import com.mojang.authlib.GameProfile;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.GrowthTuning;
import dev.goddessrpg.rules.RpgClass;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRecipe.Cast;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import dev.goddessrpg.rules.SpellRecipe.Trait;
import dev.goddessrpg.rules.SpellRules;
import dev.goddessrpg.rules.StarResult;
import dev.goddessrpg.spell.entity.SpellHit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Pierce, homing, explode and chain in every form, and what the hidden spells add. Ice only: it adds no damage. */
@GameTestHolder(GoddessRpg.MODID)
public class SpellTraitGameTest {
    private static final double DAMAGE = 10;
    private static final double BLAST = 3;
    private static final double ARC = 2.5;

    private static ServerPlayer mage(GameTestHelper h, double x) {
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new GameProfile(UUID.randomUUID(), "test-mage"), ClientInformation.createDefault());
        RpgAttachments.set(p, RpgPlayerData.EMPTY.withResult(RpgClass.REAR_DEALER, "elementalist",
                new StarResult(Map.of(), Map.of()), List.of(), GrowthTuning.DEFAULT));
        p.setPos(h.absoluteVec(new Vec3(x, 1, 1.5)));
        return p;
    }

    private static Husk husk(GameTestHelper h, double x, double z) {
        Husk m = h.spawn(EntityType.HUSK, new Vec3(x, 1, z));
        m.setBaby(false);
        m.setNoAi(true);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        m.getAttribute(Attributes.ARMOR).setBaseValue(0);
        m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        m.setHealth(1000);
        return m;
    }

    private static Shape shape(Form f, Trait... traits) {
        return new Shape(f, List.of(Element.ICE), List.of(traits));
    }

    private static void cast(ServerPlayer p, Vec3 at, Shape shape) {
        Vec3 d = at.subtract(p.getEyePosition());
        p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        SpellHit.launch(new SpellHit(p, new SpellRecipe(shape, Cast.CHANT), DAMAGE, 6));
    }

    private static void cast(ServerPlayer p, LivingEntity at, Shape shape) {
        cast(p, at.getBoundingBox().getCenter(), shape);
    }

    private static double lost(LivingEntity m) {
        return m.getMaxHealth() - m.getHealth();
    }

    private static void expectLost(GameTestHelper h, String what, LivingEntity m, double want) {
        if (Math.abs(lost(m) - want) > 0.05) {
            h.fail(what + ": lost " + lost(m) + ", expected " + want);
        }
    }

    @GameTest(template = "long_arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void pierceGoesThroughFourFoesOnceEach(GameTestHelper h) {
        Mob[] line = new Mob[5];
        for (int i = 0; i < 5; i++) {
            line[i] = husk(h, 7.5, 5 + i * 1.2); // closer together than one tick of flight
        }
        cast(mage(h, 7.5), h.absoluteVec(new Vec3(7.5, 1.6, 20)), shape(Form.SPEAR, Trait.PIERCE));
        h.runAfterDelay(15, () -> {
            for (int i = 0; i < 5; i++) {
                expectLost(h, "foe " + i, line[i], i < 4 ? DAMAGE : 0);
            }
            h.succeed();
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void piercingOrbBurstsAlongItsWayWithoutHittingTwice(GameTestHelper h) {
        Mob a = husk(h, 7.5, 6);
        Mob beside = husk(h, 9, 6);
        Mob b = husk(h, 7.5, 11);
        cast(mage(h, 7.5), a, shape(Form.ORB, Trait.PIERCE));
        h.runAfterDelay(30, () -> {
            expectLost(h, "first", a, DAMAGE);
            expectLost(h, "beside", beside, DAMAGE);
            expectLost(h, "second", b, DAMAGE);
            h.succeed();
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 200)
    @PrefixGameTestTemplate(false)
    public static void homingFindsAFoeThatWasNotAimedAt(GameTestHelper h) {
        homing(h, new Form[] {Form.BOLT, Form.ORB, Form.SPEAR}, 0);
    }

    private static void homing(GameTestHelper h, Form[] forms, int i) {
        if (i == forms.length) {
            h.succeed();
            return;
        }
        // about 17 degrees off
        Husk foe = husk(h, 10.5, 12);
        Vec3 ahead = h.absoluteVec(new Vec3(7.5, 2, 12));
        cast(mage(h, 7.5), ahead, shape(forms[i]));
        h.runAfterDelay(25, () -> {
            expectLost(h, forms[i] + " without homing", foe, 0);
            cast(mage(h, 7.5), ahead, shape(forms[i], Trait.HOMING));
        });
        h.runAfterDelay(50, () -> {
            expectLost(h, forms[i] + " with homing", foe, DAMAGE);
            foe.discard();
            homing(h, forms, i + 1);
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 120)
    @PrefixGameTestTemplate(false)
    public static void homingFieldFollowsAFoeThatWalksAway(GameTestHelper h) {
        Husk plainFoe = husk(h, 3, 6);
        Husk foe = husk(h, 11, 6);
        cast(mage(h, 3), plainFoe, shape(Form.FIELD));
        cast(mage(h, 11), foe, shape(Form.FIELD, Trait.HOMING));
        for (int t = 1; t <= 70; t++) {
            h.runAfterDelay(t, () -> {
                plainFoe.setPos(plainFoe.position().add(0, 0, 0.1));
                foe.setPos(foe.position().add(0, 0, 0.1));
            });
        }
        h.runAfterDelay(75, () -> {
            expectLost(h, "followed", foe, DAMAGE);
            if (lost(plainFoe) > DAMAGE * 0.7) {
                h.fail("walked out of a plain field and still lost " + lost(plainFoe));
            }
            h.succeed();
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void explodeReachesNeighboursAndWorksOnWalls(GameTestHelper h) {
        Husk hit = husk(h, 4, 10);
        Husk near = husk(h, 6, 10);
        Husk far = husk(h, 4, 14);
        cast(mage(h, 4), hit, shape(Form.BOLT, Trait.EXPLODE));
        for (int y = 1; y < 5; y++) {
            for (int x = 9; x < 14; x++) {
                h.setBlock(x, y, 12, Blocks.GLASS);
            }
        }
        Husk before = husk(h, 12.6, 11.3);
        Husk behind = husk(h, 11, 13.6);
        cast(mage(h, 11), h.absoluteVec(new Vec3(11, 1.6, 12)), shape(Form.BOLT, Trait.EXPLODE));
        h.runAfterDelay(15, () -> {
            expectLost(h, "hit", hit, DAMAGE + BLAST);
            expectLost(h, "near", near, BLAST);
            expectLost(h, "far", far, 0);
            expectLost(h, "in front of the wall", before, BLAST);
            expectLost(h, "behind the wall", behind, 0);
            h.assertBlockPresent(Blocks.GLASS, 11, 1, 12);
            h.succeed();
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void chainJumpsFromFoeToFoe(GameTestHelper h) {
        // each four from the last: the third is out of reach of the first
        Husk a = husk(h, 3, 8);
        Husk b = husk(h, 7, 8);
        Husk c = husk(h, 11, 8);
        cast(mage(h, 3), a, shape(Form.BOLT, Trait.CHAIN));
        h.runAfterDelay(15, () -> {
            expectLost(h, "struck", a, DAMAGE);
            expectLost(h, "first jump", b, ARC);
            expectLost(h, "second jump", c, ARC);
            h.succeed();
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void aCrowdTakesOneJumpAndOneBlastEachPerImpact(GameTestHelper h) {
        Mob[] crowd = new Mob[9];
        for (int i = 0; i < 9; i++) {
            crowd[i] = husk(h, 6.7 + i % 3 * 0.8, 8 + i / 3 * 0.8);
        }
        cast(mage(h, 7.5), crowd[1], shape(Form.ORB, Trait.EXPLODE, Trait.CHAIN));
        h.runAfterDelay(25, () -> {
            for (Mob m : crowd) {
                if (lost(m) > DAMAGE + BLAST + ARC + 0.05) {
                    h.fail("damage piled up: " + lost(m));
                }
            }
            h.succeed();
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 100)
    @PrefixGameTestTemplate(false)
    public static void fieldTraits(GameTestHelper h) {
        Husk plated = husk(h, 3, 4.5);
        Husk pierced = husk(h, 3, 16);
        for (Husk m : List.of(plated, pierced)) {
            m.getAttribute(Attributes.ARMOR).setBaseValue(20);
        }
        cast(mage(h, 3), plated, shape(Form.FIELD));
        Husk in = husk(h, 11, 5);
        Husk out = husk(h, 11, 9.6); // outside the area of 3, within one jump
        cast(mage(h, 11), in, shape(Form.FIELD, Trait.CHAIN));
        ServerPlayer p = mage(h, 3);
        p.setPos(h.absoluteVec(new Vec3(3, 1, 12)));
        cast(p, pierced, shape(Form.FIELD, Trait.PIERCE));
        h.runAfterDelay(75, () -> {
            expectLost(h, "in the chain field, with the jump back", in, DAMAGE + ARC);
            expectLost(h, "beside the chain field", out, ARC);
            // five hits of 2 on 20 armour: 76 % taken off, or 30 % when 60 % of it is ignored
            expectLost(h, "plated", plated, 10 * (1 - 0.76));
            expectLost(h, "plated in a piercing field", pierced, 10 * (1 - 0.76 * 0.4));
            h.succeed();
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 100)
    @PrefixGameTestTemplate(false)
    public static void explodingFieldOpensWithOneBlast(GameTestHelper h) {
        Husk in = husk(h, 7.5, 9);
        Husk rim = husk(h, 11.4, 9); // past the area of 3, within the blast of 3.9
        cast(mage(h, 7.5), in, shape(Form.FIELD, Trait.EXPLODE));
        h.runAfterDelay(8, () -> expectLost(h, "during the warning", rim, 0));
        h.runAfterDelay(75, () -> {
            expectLost(h, "inside", in, DAMAGE + BLAST);
            expectLost(h, "rim", rim, BLAST);
            h.succeed();
        });
    }

    @GameTest(template = "long_arena", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void hiddenSpellsAddTheirBoost(GameTestHelper h) {
        var hidden = RpgDataLoader.hiddenSpells();
        if (hidden.byShape().size() != 4 || hidden.boosts().values().stream().anyMatch(b -> b.equals(dev.goddessrpg.rules.HiddenSpells.Boost.NONE))) {
            h.fail("shipped hidden spells: " + hidden);
        }
        Mob[] line = new Mob[9];
        for (int i = 0; i < 9; i++) {
            line[i] = husk(h, 7.5, 5 + i * 1.2);
        }
        cast(mage(h, 7.5), h.absoluteVec(new Vec3(7.5, 1.6, 20)), new Shape(Form.SPEAR, List.of(Element.LIGHTNING), List.of(Trait.PIERCE, Trait.CHAIN)));
        h.runAfterDelay(15, () -> {
            for (int i = 0; i < 9; i++) {
                if (lost(line[i]) < DAMAGE) {
                    h.fail("foe " + i + " of 9 not pierced: " + lost(line[i]));
                }
                line[i].discard();
            }
            // more than the ordinary 6 apart
            Husk a = husk(h, 3, 8);
            Husk b = husk(h, 11.5, 8);
            cast(mage(h, 3), a, new Shape(Form.SPEAR, List.of(Element.LIGHTNING), List.of(Trait.PIERCE, Trait.CHAIN)));
            h.runAfterDelay(10, () -> {
                expectLost(h, "the longer jump", b, ARC);
                h.succeed();
            });
        });
    }

    /** All 264 at a foe next to a friend: each does something to the foe, nothing to the friend or the blocks. */
    @GameTest(template = "long_arena", timeoutTicks = 700)
    @PrefixGameTestTemplate(false)
    public static void everyShapeHitsAndSparesFriends(GameTestHelper h) {
        ServerPlayer p = mage(h, 7.5);
        ServerPlayer friend = mage(h, 7.5);
        friend.setPos(h.absoluteVec(new Vec3(8.6, 1, 9)));
        var cow = h.spawn(EntityType.COW, new Vec3(6, 1, 9));
        cow.setNoAi(true);
        h.setBlock(7, 1, 11, Blocks.GLASS);
        Husk foe = husk(h, 7.5, 9);
        everyShape(h, p, foe, 0, () -> {
            if (friend.getHealth() < friend.getMaxHealth() || cow.getHealth() < cow.getMaxHealth() || cow.isOnFire()) {
                h.fail("friend " + friend.getHealth() + " cow " + cow.getHealth());
            }
            h.assertBlockPresent(Blocks.GLASS, 7, 1, 11);
            h.succeed();
        });
    }

    private static void everyShape(GameTestHelper h, ServerPlayer p, Husk foe, int i, Runnable done) {
        var all = SpellRules.allShapes().stream().filter(s -> s.form() != Form.FIELD).toList();
        var fields = SpellRules.allShapes().stream().filter(s -> s.form() == Form.FIELD).toList();
        if (i == 0) {
            // areas last long, so they all lie there together
            fields.forEach(s -> cast(p, foe, s));
            h.runAfterDelay(80, () -> {
                if (lost(foe) < fields.size() * DAMAGE * 0.9) {
                    h.fail(fields.size() + " fields did only " + lost(foe));
                }
                foe.setHealth(1000);
                everyShape(h, p, foe, 1, done);
            });
            return;
        }
        if (i > all.size()) {
            done.run();
            return;
        }
        // one after the other, two ticks apart; checked in groups of ten
        int to = Math.min(all.size(), i + 9);
        for (int n = i; n <= to; n++) {
            Shape s = all.get(n - 1);
            h.runAfterDelay(n - i + 1, () -> cast(p, foe, s));
        }
        h.runAfterDelay(25, () -> {
            if (lost(foe) < (to - i + 1) * DAMAGE * 0.89) {
                h.fail("shapes " + i + " to " + to + " did only " + lost(foe));
            }
            foe.setHealth(1000);
            foe.clearFire();
            everyShape(h, p, foe, to + 1, done);
        });
    }
}
