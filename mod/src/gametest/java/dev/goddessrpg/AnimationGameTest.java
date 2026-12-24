package dev.goddessrpg;

import com.mojang.authlib.GameProfile;
import dev.goddessrpg.compat.epicfight.AnimIndex;
import dev.goddessrpg.compat.epicfight.AnimPlayer;
import dev.goddessrpg.compat.epicfight.BowPractice;
import dev.goddessrpg.compat.epicfight.GreatbowArrow;
import yesman.epicfight.api.animation.property.AnimationProperty.StaticAnimationProperty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import dev.goddessrpg.compat.epicfight.RpgAnimations;
import dev.goddessrpg.compat.epicfight.RpgWeaponTypes;
import dev.goddessrpg.item.RpgItems;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.GrowthTuning;
import dev.goddessrpg.rules.RpgClass;
import dev.goddessrpg.rules.StarResult;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.ComboAttackAnimation;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.WeaponCapability;
import yesman.epicfight.world.capabilities.item.WeaponTypeReloadListener;

@GameTestHolder(GoddessRpg.MODID)
public class AnimationGameTest {
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void greatbowLoadoutAndSharedCooldown(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "bow-tester"));
        h.assertTrue(RpgItems.GREATBOWS.size() == 13, "expected 13 greatbows");
        for (var bow : RpgItems.GREATBOWS) {
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(bow.get()));
            h.assertTrue(BowPractice.equipped(player), "cannot equip " + bow.getId());
        }
        var aurora = RpgItems.GREATBOWS.getLast().get();
        aurora.activate(player);
        h.assertTrue(player.hasEffect(MobEffects.DAMAGE_RESISTANCE), "missing aurora guard");
        h.assertTrue(player.getCooldowns().isOnCooldown(RpgItems.GREATBOWS.get(11).get()),
                "switching to eclipse must not bypass cooldown");
        h.assertTrue(!player.getCooldowns().isOnCooldown(RpgItems.GREATBOWS.getFirst().get()),
                "basic bow should not have an active skill cooldown");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void frostArrowAppliesSlow(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "frost-tester"));
        RpgAttachments.set(player, RpgPlayerData.EMPTY.withResult(RpgClass.VANGUARD, "balanced",
                new StarResult(Map.of(), Map.of(Field.ARCHERY, 3)), List.of(), GrowthTuning.DEFAULT));
        var target = h.spawn(EntityType.ZOMBIE, 1, 2, 2);
        target.setBaby(false);
        player.setPos(target.getX(), target.getY(), target.getZ() - 1.5);
        player.setYRot(0);
        player.setXRot(0);
        var bow = RpgItems.GREATBOWS.get(5).get();
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(bow));
        GreatbowArrow.volley(player, bow, 3, 1);
        h.runAfterDelay(3, () -> {
            h.assertTrue(target.getHealth() < target.getMaxHealth() && target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "frost arrow must damage and slow the target");
            h.assertTrue(RpgAttachments.get(player).xpOf(Field.ARCHERY) > 0, "missing archery XP");
            h.assertTrue(RpgAttachments.get(player).xpOf(Field.SWORD) == 0, "bow granted sword XP");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void powerVolleyTracksCurrentLook(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "spread-test"));
        var origin = h.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
        player.setPos(origin.getX(), origin.getY(), origin.getZ());
        player.setYBodyRot(-65);
        player.setYRot(112);
        player.setXRot(-25);
        GreatbowArrow.volley(player, RpgItems.GREATBOWS.getFirst().get(), 4, 7);
        var shots = h.getLevel().getEntitiesOfClass(GreatbowArrow.class, player.getBoundingBox().inflate(2),
                a -> a.getOwner() == player);
        h.assertTrue(shots.size() == 7, "expected seven arrows");
        var sum = net.minecraft.world.phys.Vec3.ZERO;
        for (var arrow : shots) {
            sum = sum.add(arrow.getDeltaMovement());
            arrow.discard();
        }
        h.assertTrue(sum.normalize().dot(player.getLookAngle().normalize()) > .99999999, "spread center missed look vector");
        h.assertTrue(player.yBodyRot == player.getYRot(), "body still faces previous direction");
        h.succeed();
    }

    /** Epic Fight mirrors poses for a lone off-hand weapon; a mirrored archer would hold the bow with the string hand. */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void greatbowPosesAreNotMirrored(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "mirror-test"));
        var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getServerPlayerPatch(player);
        h.assertTrue(patch != null, "no Epic Fight patch");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        h.assertTrue(patch.isMirrorMode(), "Epic Fight no longer mirrors an off-hand sword: BowMirrorMixin may be obsolete");
        for (var bow : RpgItems.GREATBOWS) {
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(bow.get()));
            h.assertTrue(!patch.isMirrorMode(), bow.getId() + " is mirrored");
        }
        h.succeed();
    }

    /** The recoil starts with the shot and carries the archer 2.5 blocks straight back before the next move. */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void pierceRecoilTravelsTwoAndAHalfBlocks(GameTestHelper h) {
        var entry = AnimIndex.find("archer_pierce_stance");
        AnimationAccessor<StaticAnimation> clip = AnimationManager.byKey(entry.key());
        var track = clip.get().getCoord();
        var start = track.getInterpolatedTranslation(0);
        var shot = track.getInterpolatedTranslation(entry.phase().contact());
        var end = track.getInterpolatedTranslation(entry.phase().recovery());
        h.assertTrue(Math.abs(shot.z - start.z) < .01F, "moved before the shot " + (shot.z - start.z));
        h.assertTrue(Math.abs(Math.abs(end.z - start.z) - 2.5F) < .02F, "recoil " + (end.z - start.z));
        h.assertTrue(Math.abs(end.x - start.x) < .01F, "drifted sideways " + (end.x - start.x));
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void onlyThePierceArrowFliesStraight(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "pierce-test"));
        var origin = h.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
        player.setPos(origin.getX(), origin.getY(), origin.getZ());
        for (String move : List.of("archer_pierce_stance", "archer_charge_shot")) {
            GreatbowArrow.volley(player, RpgItems.GREATBOWS.getFirst().get(), move, 4, 0, 1);
            var shots = h.getLevel().getEntitiesOfClass(GreatbowArrow.class, player.getBoundingBox().inflate(2),
                    a -> a.getOwner() == player && !a.isRemoved());
            h.assertTrue(shots.size() == 1 && shots.getFirst().isNoGravity() == move.equals("archer_pierce_stance"), move);
            shots.getFirst().discard();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void plainMaterialBowsAreCraftable(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager();
        for (String bow : List.of("ash", "iron", "reed", "volt", "eclipse")) {
            var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("goddessrpg", bow + "_bow");
            var recipe = recipes.byKey(id).orElse(null);
            h.assertTrue(recipe != null, "missing recipe " + id);
            var result = recipe.value().getResultItem(h.getLevel().registryAccess());
            h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(result.getItem()).equals(id), "wrong result " + id);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void sideSlidesTravelThreeBlocks(GameTestHelper h) {
        for (String name : List.of("archer_charge_step", "archer_charge_step_left")) {
            var entry = AnimIndex.find(name);
            AnimationAccessor<StaticAnimation> clip = AnimationManager.byKey(entry.key());
            var track = clip.get().getCoord();
            var start = track.getInterpolatedTranslation(0);
            float previous = 0;
            for (int tick = 1; tick <= 11; tick++) {
                var pos = track.getInterpolatedTranslation(tick / 20F);
                float distance = Math.abs(pos.x - start.x);
                h.assertTrue(distance >= previous - .001F && distance <= 3.001F, name + " reversed or overshot");
                h.assertTrue(Math.abs(pos.z - start.z) < .001F, name + " drifted forward");
                previous = distance;
            }
            h.assertTrue(Math.abs(previous - 3) < .001F, name + " displacement " + previous);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void bowSwapAndHold(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "bow-swap"));
        for (var bow : RpgItems.GREATBOWS) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(bow.get()));
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            BowPractice.swap(player);
            h.assertTrue(BowPractice.equipped(player) && player.getOffhandItem().is(bow.get()), "swap " + bow.getId());
            BowPractice.swap(player);
            h.assertTrue(player.getOffhandItem().isEmpty() && player.getMainHandItem().is(bow.get()), "return " + bow.getId());
        }
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.TORCH, 13));
        BowPractice.swap(player);
        h.assertTrue(player.getMainHandItem().is(net.minecraft.world.item.Items.TORCH)
                && player.getMainHandItem().getCount() == 13 && !BowPractice.equipped(player), "lost offhand stack");
        for (String name : List.of("archer_carry", "archer_draw", "archer_charge_hold")) {
            AnimationAccessor<StaticAnimation> clip = AnimationManager.byKey(AnimIndex.find(name).key());
            h.assertTrue(clip.get().isRepeat() && !clip.get().isMainFrameAnimation(), "pose wrong layer flags " + name);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void spreadVolleyWidenedByThirtyPercentAndHitsStack(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "spread-stack-test"));
        RpgAttachments.set(player, RpgPlayerData.EMPTY.withResult(RpgClass.VANGUARD, "balanced",
                new StarResult(Map.of(), Map.of(Field.ARCHERY, 3)), List.of(), GrowthTuning.DEFAULT));
        var origin = h.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
        player.setPos(origin.getX(), origin.getY(), origin.getZ());
        player.setYRot(0);
        player.setXRot(0);
        var bow = RpgItems.GREATBOWS.getFirst().get();
        GreatbowArrow.volley(player, bow, "archer_power_shot", 4, 0, 7);
        var shots = h.getLevel().getEntitiesOfClass(GreatbowArrow.class, player.getBoundingBox().inflate(2),
                a -> a.getOwner() == player);
        h.assertTrue(shots.size() == 7, "expected seven arrows");
        double minAng = Double.MAX_VALUE, maxAng = -Double.MAX_VALUE;
        for (var arrow : shots) {
            var v = arrow.getDeltaMovement();
            double ang = Math.toDegrees(Math.atan2(-v.x, v.z));
            minAng = Math.min(minAng, ang);
            maxAng = Math.max(maxAng, ang);
            arrow.discard();
        }
        double span = maxAng - minAng;
        h.assertTrue(Math.abs(span - 31.2) < 0.25, "expected 31.2 deg spread span, got " + span);

        var target = h.spawn(EntityType.ZOMBIE, 1, 2, 2);
        target.setBaby(false);
        player.setPos(target.getX(), target.getY(), target.getZ() - 1.0);
        player.setYRot(0);
        player.setXRot(0);
        GreatbowArrow.volley(player, bow, "archer_quick_shot", 1, 0, 5);
        h.runAfterDelay(3, () -> {
            float lost = target.getMaxHealth() - target.getHealth();
            h.assertTrue(lost > 1.8F * 1.5F, "expected multiple spread arrows to stack damage, lost " + lost);
            double oneHitXp = dev.goddessrpg.rules.ProficiencyRules.fieldMultiplier(
                    dev.goddessrpg.data.RpgDataLoader.tuning(), RpgClass.VANGUARD, Field.ARCHERY, 3, 0)
                    * dev.goddessrpg.data.RpgDataLoader.tuning().hitXp();
            double actualXp = RpgAttachments.get(player).xpOf(Field.ARCHERY);
            h.assertTrue(Math.abs(actualXp - oneHitXp) < 1e-4, "expected single volley XP " + oneHitXp + ", got " + actualXp);
            h.succeed();
        });
    }

    private static java.nio.file.Path findAnimDir() {
        java.nio.file.Path dir = java.nio.file.Path.of("").toAbsolutePath();
        for (int i = 0; i < 4 && dir != null; i++, dir = dir.getParent()) {
            java.nio.file.Path a = dir.resolve("mod/anim");
            if (java.nio.file.Files.isDirectory(a)) return a;
            a = dir.resolve("anim");
            if (java.nio.file.Files.isDirectory(a) && java.nio.file.Files.exists(dir.resolve("build.gradle"))) return a;
        }
        return java.nio.file.Path.of("anim");
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void balancedAnimationsRegistered(GameTestHelper h) {
        List<AnimationAccessor<?>> ours = List.of(RpgAnimations.BALANCED_AUTO1, RpgAnimations.BALANCED_AUTO2,
                RpgAnimations.BALANCED_AUTO3);
        for (int i = 0; i < ours.size(); i++) {
            AnimationAccessor<?> acc = ours.get(i);
            String key = "goddessrpg:biped/combat/balanced_auto" + (i + 1);
            if (acc == null || acc.get() == null) {
                h.fail("accessor not built: " + key);
                return;
            }
            AnimationAccessor<StaticAnimation> found = AnimationManager.byKey(key);
            if (found == null || found.get() == null || found.id() != acc.id()) {
                h.fail("AnimationManager has no " + key + " (got " + found + ")");
                return;
            }
            if (!acc.registryName().toString().equals(key)) {
                h.fail("registry name " + acc.registryName() + " != " + key);
                return;
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void trainingSwordUsesOurType(GameTestHelper h) {
        if (WeaponTypeReloadListener.get(RpgWeaponTypes.BALANCED_SWORD) == null) {
            h.fail("weapon type " + RpgWeaponTypes.BALANCED_SWORD + " not registered");
            return;
        }
        CapabilityItem cap = EpicFightCapabilities.getItemStackCapability(new ItemStack(RpgItems.TRAINING_SWORD.get()));
        if (!(cap instanceof WeaponCapability weapon)) {
            h.fail("training_sword has no weapon capability: " + cap);
            return;
        }
        if (!weapon.hasMatchingTag(RpgWeaponTypes.BALANCED_SWORD)) {
            h.fail("training_sword capability is not " + RpgWeaponTypes.BALANCED_SWORD + ": tags=" + weapon.getTags());
            return;
        }
        if (weapon.getWeaponCategory() != CapabilityItem.WeaponCategories.SWORD) {
            h.fail("category " + weapon.getWeaponCategory());
            return;
        }
        List<AnimationAccessor<? extends AttackAnimation>> combo =
                weapon.getMovesetForStyle(CapabilityItem.Styles.ONE_HAND).getComboAttackAnimations();
        // data/goddessrpg/movesets/balanced.json: Epic Fight Extra sword combo, dash and air slash (user decision A)
        List<AnimationAccessor<?>> want = java.util.stream.Stream.of("sword_auto1", "sword_auto2", "sword_auto3", "sword_dash",
                "sword_airslash").<AnimationAccessor<?>>map(n -> AnimationManager.byKey("epicfightx:biped/combat/" + n)).toList();
        if (combo.size() != want.size()) {
            h.fail("combo " + combo);
            return;
        }
        for (int i = 0; i < want.size(); i++) {
            if (combo.get(i).id() != want.get(i).id()) {
                h.fail("combo[" + i + "] = " + combo.get(i).registryName() + ", want " + want.get(i).registryName());
                return;
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void everyIndexedAnimationRegistered(GameTestHelper h) {
        List<AnimIndex.Entry> entries = AnimIndex.entries();
        long sources;
        try (var files = java.nio.file.Files.list(findAnimDir())) {
            sources = files.filter(f -> f.getFileName().toString().endsWith(".json")).count();
        } catch (java.io.IOException | RuntimeException ex) {
            sources = -1; // source dir not reachable from the test run dir; fall back to a non-empty check
        }
        if (entries.isEmpty() || (sources > 0 && entries.size() != sources)) {
            h.fail("anim index has " + entries.size() + " entries, sources " + sources);
            return;
        }
        java.util.Set<String> names = new java.util.HashSet<>();
        for (AnimIndex.Entry e : entries) {
            if (!names.add(e.name())) {
                h.fail("duplicate index name " + e.name());
                return;
            }
        }
        for (AnimIndex.Entry e : entries) {
            AnimationAccessor<StaticAnimation> acc = AnimationManager.byKey(e.key());
            if (acc == null || acc.get() == null) {
                h.fail("not registered: " + e.key());
                return;
            }
            StaticAnimation anim = acc.get();
            if (e.name().startsWith("archer_") && e.phase() != null) {
                h.assertTrue(!anim.getProperty(StaticAnimationProperty.TICK_EVENTS).orElse(List.of()).isEmpty(),
                        "missing Epic Fight contact event " + e.name());
            }
            boolean isAttack = anim instanceof AttackAnimation;
            if (isAttack != (e.kind() == AnimIndex.Kind.ATTACK)) {
                h.fail(e.key() + " kind " + e.kind() + " but class " + anim.getClass().getSimpleName());
                return;
            }
            if (e.kind() == AnimIndex.Kind.CAST && !(anim instanceof yesman.epicfight.api.animation.types.ActionAnimation)) {
                h.fail(e.key() + " is a cast but class " + anim.getClass().getSimpleName());
                return;
            }
            if (e.kind() == AnimIndex.Kind.UPPER && (anim instanceof yesman.epicfight.api.animation.types.ActionAnimation
                    || anim instanceof AttackAnimation)) {
                h.fail(e.key() + " is upper but class " + anim.getClass().getSimpleName());
                return;
            }
            boolean hasPhase = e.kind() == AnimIndex.Kind.ATTACK || e.kind() == AnimIndex.Kind.CAST
                    || (e.kind() == AnimIndex.Kind.UPPER && !e.name().equals("archer_draw_in"));
            AnimIndex.Phase ph = e.phase();
            if (hasPhase && (ph == null || !(0 <= ph.antic() && ph.antic() <= ph.contact() && ph.contact() <= ph.recovery()
                    && ph.recovery() <= e.length() + 1e-4F))) {
                h.fail(e.key() + " (" + e.kind() + ") has a missing or invalid phase " + ph);
                return;
            }
            if (e.kind() == AnimIndex.Kind.ATTACK && !(anim instanceof ComboAttackAnimation)) {
                h.fail(e.key() + " is an attack but not a ComboAttackAnimation");
                return;
            }
            if (e.kind() == AnimIndex.Kind.LOOP && !anim.isRepeat()) {
                h.fail(e.key() + " is a loop but not repeating");
                return;
            }
            if (e.kind() != AnimIndex.Kind.LOOP && anim.isRepeat()) {
                h.fail(e.key() + " repeats but is " + e.kind());
                return;
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void attackSpeedHintOnlyForMismatchedAttacks(GameTestHelper h) {
        AnimIndex.Entry attack = null;
        AnimIndex.Entry cast = null;
        for (AnimIndex.Entry e : AnimIndex.entries()) {
            if (attack == null && e.kind() == AnimIndex.Kind.ATTACK) attack = e;
            if (cast == null && e.kind() == AnimIndex.Kind.CAST) cast = e;
        }
        if (attack == null || cast == null) {
            h.fail("index has no attack or no cast entry");
            return;
        }
        if (!AnimPlayer.attackSpeedMismatch(attack, 4.0) || AnimPlayer.attackSpeedMismatch(attack, 1.6)
                || AnimPlayer.attackSpeedMismatch(attack, 1.62) || AnimPlayer.attackSpeedMismatch(cast, 4.0)) {
            h.fail("attack speed hint logic wrong");
            return;
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void animPlayUnknownNameFailsGracefully(GameTestHelper h) {
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new GameProfile(UUID.randomUUID(), "anim-fake"), ClientInformation.createDefault());
        if (AnimPlayer.play(p, "no_such_animation") != AnimPlayer.Result.UNKNOWN) {
            h.fail("unknown name should give UNKNOWN");
            return;
        }
        try {
            int r = h.getLevel().getServer().getCommands().getDispatcher()
                    .execute("goddessrpg anim play no_such_animation", p.createCommandSourceStack().withPermission(2));
            h.fail("command should fail for an unknown name, returned " + r);
            return;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) {
            if (!expected.getRawMessage().getString().contains("goddessrpg.anim.unknown")
                    && !expected.getMessage().contains("no_such_animation")) {
                h.fail("unexpected message " + expected.getMessage());
                return;
            }
        }
        // a real name must not throw either, even if the fake player has no connection
        AnimPlayer.Result known = AnimPlayer.play(p, AnimIndex.entries().get(0).name());
        if (known == AnimPlayer.Result.UNKNOWN || known == AnimPlayer.Result.NOT_REGISTERED) {
            h.fail("known animation rejected: " + known);
            return;
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void animStopWithNothingPlayingDoesNotThrow(GameTestHelper h) {
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new GameProfile(UUID.randomUUID(), "anim-stop-fake"), ClientInformation.createDefault());
        AnimPlayer.stop(p);
        try {
            h.getLevel().getServer().getCommands().getDispatcher()
                    .execute("goddessrpg anim stop", p.createCommandSourceStack().withSource(net.minecraft.commands.CommandSource.NULL).withPermission(2));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
            if (!ex.getMessage().contains("no_patch_stop")) {
                h.fail("unexpected failure " + ex.getMessage());
                return;
            }
        }
        h.succeed();
    }
}
