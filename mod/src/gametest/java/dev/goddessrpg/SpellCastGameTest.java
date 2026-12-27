package dev.goddessrpg;

import com.mojang.authlib.GameProfile;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.mana.ManaAttachment;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.GrowthTuning;
import dev.goddessrpg.rules.LevelProgress;
import dev.goddessrpg.rules.RpgClass;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRecipe.Cast;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import dev.goddessrpg.rules.SpellRecipe.Trait;
import dev.goddessrpg.rules.StarResult;
import dev.goddessrpg.skill.SkillCooldowns;
import dev.goddessrpg.skill.SkillService.CastResult;
import dev.goddessrpg.spell.SpellCasting;
import dev.goddessrpg.spell.SpellReleasedEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Casting rules on a real server: who, when, what it costs and what breaks it. */
@GameTestHolder(GoddessRpg.MODID)
public class SpellCastGameTest {
    private static final Map<UUID, List<SpellReleasedEvent>> RELEASED = new ConcurrentHashMap<>();

    static {
        NeoForge.EVENT_BUS.addListener((SpellReleasedEvent e) ->
                RELEASED.computeIfAbsent(e.caster().getUUID(), k -> new ArrayList<>()).add(e));
    }

    private static final Shape BOLT = new Shape(Form.BOLT, List.of(Element.FIRE), List.of());
    private static final Shape THUNDER =
            new Shape(Form.SPEAR, List.of(Element.LIGHTNING), List.of(Trait.PIERCE, Trait.CHAIN));

    private static ServerPlayer mage(GameTestHelper h, String subtype, int level) {
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new GameProfile(UUID.randomUUID(), "test-mage"), ClientInformation.createDefault());
        ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, p, 0, "spawnInvulnerableTime");
        ObfuscationReflectionHelper.setPrivateValue(net.minecraft.world.damagesource.CombatTracker.class,
                p.getCombatTracker(), true, "inCombat");
        RpgAttachments.set(p, RpgPlayerData.EMPTY.withResult(RpgClass.REAR_DEALER, subtype,
                new StarResult(Map.of(), Map.of()), List.of(), GrowthTuning.DEFAULT));
        RpgAttachments.setXp(p, Field.ELEMENTAL, new LevelProgress(level, 0));
        ManaAttachment.refill(p);
        return p;
    }

    private static List<SpellReleasedEvent> released(ServerPlayer p) {
        return RELEASED.getOrDefault(p.getUUID(), List.of());
    }

    private static CastResult begin(ServerPlayer p, Shape s, Cast c) {
        return SpellCasting.begin(p, new SpellRecipe(s, c), false);
    }

    private static void expect(GameTestHelper h, boolean ok, String msg) {
        if (!ok) {
            h.fail(msg);
        }
    }

    private static void expectUnspent(GameTestHelper h, ServerPlayer p, String when) {
        expect(h, !SpellCasting.casting(p), when + ": still casting");
        expect(h, released(p).isEmpty(), when + ": went off");
        expect(h, ManaAttachment.get(p) == ManaAttachment.max(p), when + ": mana spent");
        expect(h, SkillCooldowns.all(p).isEmpty(), when + ": cooldown started");
        expect(h, p.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().isEmpty(), when + ": still slowed");
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void spellRefusals(GameTestHelper h) {
        expect(h, RpgDataLoader.hiddenSpells().byShape().size() == 4, "hidden " + RpgDataLoader.hiddenSpells());
        expect(h, begin(mage(h, "archer", 0), BOLT, Cast.CHANT) == CastResult.WRONG_CLASS, "archer cast");
        ServerPlayer low = mage(h, "elementalist", 17);
        expect(h, begin(low, THUNDER, Cast.CHANT) == CastResult.LOW_CIRCLE, "circle 3 cast a circle 4 spell");
        ServerPlayer p = mage(h, "elementalist", 18);
        double price = dev.goddessrpg.rules.SpellRules.evaluate(RpgDataLoader.spellTuning(), RpgDataLoader.hiddenSpells(),
                new SpellRecipe(THUNDER, Cast.CHANT)).mana();
        ManaAttachment.tryConsume(p, ManaAttachment.get(p) - (price - 1));
        expect(h, begin(p, THUNDER, Cast.CHANT) == CastResult.NO_MANA, "cast with one mana too few");
        expect(h, !SpellCasting.casting(p), "refused cast started");
        ManaAttachment.refill(p);
        expect(h, begin(p, THUNDER, Cast.CHANT) == CastResult.OK, "circle 4 refused");
        expect(h, begin(p, BOLT, Cast.CHANT) == CastResult.BUSY, "two casts at once");
        SpellCasting.cancel(p);
        expectUnspent(h, p, "cancelled");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    @PrefixGameTestTemplate(false)
    public static void chantPaysOnlyWhenItGoesOff(GameTestHelper h) {
        ServerPlayer p = mage(h, "elementalist", 10);
        double max = ManaAttachment.max(p);
        expect(h, begin(p, BOLT, Cast.CHANT) == CastResult.OK, "begin");
        double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED) / p.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        expect(h, Math.abs(speed - 0.5) < 1e-6, "speed " + speed);
        // 0.4 s chant + contact 0.3 s = 14 ticks
        h.runAfterDelay(11, () -> {
            expect(h, released(p).isEmpty() && ManaAttachment.get(p) == max, "too early");
            expect(h, p.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().isEmpty(), "slowed after the chant");
        });
        h.runAfterDelay(17, () -> {
            expect(h, released(p).size() == 1, "released " + released(p).size());
            // 5.0 damage, +3 % x 10 levels
            expect(h, Math.abs(released(p).getFirst().damage() - 6.5) < 1e-6, "damage " + released(p).getFirst().damage());
            expect(h, ManaAttachment.get(p) == max - 6, "mana " + ManaAttachment.get(p));
            expect(h, begin(p, BOLT, Cast.INSTANT) == CastResult.COOLDOWN, "another way of casting skipped the cooldown");
            expect(h, !SpellCasting.casting(p), "still casting");
        });
        h.runAfterDelay(45, () -> {
            expect(h, released(p).size() == 1, "went off twice");
            // not cast again: a player that is never ticked stays in the release motion
            expect(h, SkillCooldowns.isReady(p, BOLT.key()), "cooldown did not end");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void instantNeedsNoChant(GameTestHelper h) {
        ServerPlayer p = mage(h, "elementalist", 0);
        expect(h, begin(p, BOLT, Cast.INSTANT) == CastResult.OK, "begin");
        h.runAfterDelay(8, () -> {
            expect(h, released(p).size() == 1, "released " + released(p).size());
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void strongHitBreaksTheCastWeakOneDoesNot(GameTestHelper h) {
        ServerPlayer strong = mage(h, "elementalist", 18);
        ServerPlayer weak = mage(h, "elementalist", 18);
        ServerPlayer swap = mage(h, "elementalist", 18);
        ServerPlayer dead = mage(h, "elementalist", 18);
        for (ServerPlayer p : List.of(strong, weak, swap, dead)) {
            expect(h, begin(p, THUNDER, Cast.CHANT) == CastResult.OK, "begin");
        }
        h.runAfterDelay(5, () -> {
            strong.hurt(h.getLevel().damageSources().magic(), 2);
            weak.hurt(h.getLevel().damageSources().magic(), 1);
            swap.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            dead.setHealth(0);
            expectUnspent(h, strong, "10 % hit");
            expect(h, weak.getHealth() == 19, "weak hit missed");
        });
        h.runAfterDelay(40, () -> {
            expectUnspent(h, strong, "10 % hit, later");
            expectUnspent(h, swap, "weapon swap");
            expectUnspent(h, dead, "death");
            expect(h, released(weak).size() == 1, "5 % hit broke the cast");
            expect(h, "thunder_dragon_spear".equals(released(weak).getFirst().stats().hidden().orElse("")), "not hidden");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 140)
    @PrefixGameTestTemplate(false)
    public static void chargeFollowsHowLongItWasHeld(GameTestHelper h) {
        // bolt charge: 0.4 x 1.8 = 0.72 s, rounded up to 15 ticks
        ServerPlayer early = mage(h, "elementalist", 0);
        ServerPlayer part = mage(h, "elementalist", 0);
        ServerPlayer full = mage(h, "elementalist", 0);
        ServerPlayer forever = mage(h, "elementalist", 0);
        for (ServerPlayer p : List.of(early, part, full, forever)) {
            expect(h, begin(p, BOLT, Cast.CHARGE) == CastResult.OK, "begin");
        }
        h.runAfterDelay(3, () -> {
            expect(h, SpellCasting.letGo(early), "no charge");
            expectUnspent(h, early, "let go early");
        });
        h.runAfterDelay(10, () -> SpellCasting.letGo(part));
        h.runAfterDelay(25, () -> {
            expect(h, SpellCasting.letGo(full), "no charge");
            expect(h, !SpellCasting.letGo(full), "let go twice");
        });
        h.runAfterDelay(40, () -> {
            double fullDamage = released(full).getFirst().damage();
            double partDamage = released(part).getFirst().damage();
            expect(h, Math.abs(fullDamage - 7) < 1e-6, "full " + fullDamage);
            expect(h, partDamage >= 3.5 && partDamage < 6, "part " + partDamage);
            expect(h, released(forever).isEmpty() && SpellCasting.casting(forever), "holding ended early");
        });
        h.runAfterDelay(90, () -> {
            expect(h, released(forever).size() == 1, "never fired by itself");
            expect(h, released(early).isEmpty(), "early one fired");
            h.succeed();
        });
    }
}
