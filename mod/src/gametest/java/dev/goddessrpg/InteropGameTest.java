package dev.goddessrpg;

import com.mojang.authlib.GameProfile;
import dev.goddessrpg.compat.Allies;
import dev.goddessrpg.compat.InteropCheck;
import dev.goddessrpg.growth.WeaponFields;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.GrowthTuning;
import dev.goddessrpg.rules.RpgClass;
import dev.goddessrpg.rules.StarResult;
import dev.goddessrpg.rules.WeaponTable;
import dev.goddessrpg.skill.MobEffectSkill;
import dev.goddessrpg.skill.SkillCooldowns;
import dev.goddessrpg.skill.SkillRegistry;
import dev.goddessrpg.skill.SkillService;
import dev.goddessrpg.skill.SkillService.CastResult;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/** Weapon table, mob_effect skills, teams and the id check. With -PpackMods also against the modpack's real mods. */
@GameTestHolder(GoddessRpg.MODID)
public class InteropGameTest {
    private static final boolean FTB = ModList.get().isLoaded("ftbteams");
    private static final boolean EFFECT_MODS =
            ModList.get().isLoaded("apothic_attributes") && ModList.get().isLoaded("cataclysm");

    /** Not connected, so telling the client about an effect is left out; the effect and its attributes are kept. */
    private static final class Fake extends ServerPlayer {
        Fake(GameTestHelper h, Vec3 pos) {
            super(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(),
                    "io-" + UUID.randomUUID().toString().substring(0, 8)), ClientInformation.createDefault());
            setPos(h.absoluteVec(pos));
        }

        @Override
        protected void onEffectAdded(MobEffectInstance effect, Entity source) {
            effect.getEffect().value().addAttributeModifiers(getAttributes(), effect.getAmplifier());
        }

        @Override
        protected void onEffectUpdated(MobEffectInstance effect, boolean forced, Entity source) {}
    }

    private static ServerPlayer player(GameTestHelper h, double x, double z) {
        return new Fake(h, new Vec3(x, 2, z));
    }

    private static ServerPlayer caster(GameTestHelper h, String skill) {
        ServerPlayer p = player(h, 1.5, 1.5);
        RpgPlayerData d = RpgPlayerData.EMPTY.withResult(RpgClass.VANGUARD, "balanced",
                new StarResult(Map.of(), Map.of()), List.of(), GrowthTuning.DEFAULT);
        RpgAttachments.set(p, d.withLearned(skill).withSlot(0, Optional.of(skill)));
        var patch = EpicFightCapabilities.getServerPlayerPatch(p);
        patch.setStamina(patch.getMaxStamina());
        return p;
    }

    private static void team(GameTestHelper h, ServerPlayer a, ServerPlayer b) {
        try {
            if (FTB) {
                FtbTeamsTestSetup.party(a, b);
                return;
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        var board = h.getLevel().getScoreboard();
        var team = board.addPlayerTeam("t" + a.getScoreboardName());
        board.addPlayerToTeam(a.getScoreboardName(), team);
        board.addPlayerToTeam(b.getScoreboardName(), team);
    }

    private static void expect(GameTestHelper h, boolean ok, String msg) {
        if (!ok) {
            h.fail(msg);
        }
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void weaponsTrainTheListedField(GameTestHelper h) {
        expect(h, WeaponFields.fieldOf(new ItemStack(Items.IRON_SWORD)).equals(Optional.of(Field.SWORD)), "iron sword");
        expect(h, WeaponFields.fieldOf(new ItemStack(Items.BOW)).equals(Optional.of(Field.ARCHERY)), "bow");
        expect(h, WeaponFields.fieldOf(ItemStack.EMPTY).equals(Optional.of(Field.SWORD)), "bare hands");
        expect(h, WeaponFields.fieldOf(new ItemStack(Items.SHIELD)).isEmpty(), "shield");
        expect(h, WeaponFields.fieldOf(new ItemStack(Items.IRON_PICKAXE)).isEmpty(), "pickaxe");
        expect(h, WeaponFields.inGroup(new ItemStack(Items.IRON_SWORD), "sword")
                && !WeaponFields.inGroup(new ItemStack(Items.IRON_AXE), "sword"), "sword group");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void onlyTeammatesInRangeAreBuffed(GameTestHelper h) {
        ServerPlayer a = player(h, 1, 1);
        ServerPlayer near = player(h, 3, 1);
        ServerPlayer far = player(h, 1, 30);
        ServerPlayer stranger = player(h, 2, 1);
        team(h, a, near);
        team(h, player(h, 1, 1), stranger);
        expect(h, Allies.allied(a, near) && Allies.allied(near, a) && !Allies.allied(a, stranger), "teams");
        List<ServerPlayer> got = MobEffectSkill.alliesNear(a, List.of(a, near, far, stranger), 6);
        expect(h, got.equals(List.of(a, near)), "allies " + got);
        near.setPos(far.position());
        expect(h, MobEffectSkill.alliesNear(a, List.of(a, near), 6).equals(List.of(a)), "out of range ally");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void effectSkillBuffsTheCaster(GameTestHelper h) {
        ServerPlayer p = caster(h, "test_effect_allies");
        expect(h, SkillService.cast(p, 0) == CastResult.OK, "cast");
        MobEffectInstance e = p.getEffect(MobEffects.DAMAGE_BOOST);
        expect(h, e != null && e.getAmplifier() == 1 && e.getDuration() == 160, "effect " + e);
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void enemyEffectSparesAnimals(GameTestHelper h) {
        Zombie z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 2, 2);
        Cow cow = h.spawnWithNoFreeWill(EntityType.COW, 1, 2, 3);
        ServerPlayer p = caster(h, "test_effect_enemies");
        expect(h, SkillService.cast(p, 0) == CastResult.OK, "cast");
        expect(h, z.hasEffect(MobEffects.WEAKNESS), "zombie missed");
        expect(h, !cow.hasEffect(MobEffects.WEAKNESS) && !p.hasEffect(MobEffects.WEAKNESS), "cow or caster hit");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void hitEffectLandsOnStruckTargetsOnly(GameTestHelper h) {
        Zombie hit = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 2, 1);
        Zombie other = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 2, 2);
        ServerPlayer p = caster(h, "test_effect_hit");
        expect(h, SkillService.cast(p, 0) == CastResult.OK, "cast");
        hit.hurt(h.getLevel().damageSources().playerAttack(p), 1);
        expect(h, hit.hasEffect(MobEffects.GLOWING) && !other.hasEffect(MobEffects.GLOWING), "hit effect");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void missingModRefusesTheCastForFree(GameTestHelper h) {
        ServerPlayer p = caster(h, "test_effect_missing");
        var patch = EpicFightCapabilities.getServerPlayerPatch(p);
        float stamina = patch.getStamina();
        expect(h, SkillService.cast(p, 0) == CastResult.UNAVAILABLE, "cast went through");
        expect(h, patch.getStamina() == stamina && SkillCooldowns.isReady(p, "test_effect_missing"), "cast was paid");
        h.succeed();
    }

    /** The shipped skills that borrow effects: they work with the mods and are refused, unpaid, without them. */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void shippedEffectSkills(GameTestHelper h) {
        Map<String, Boolean> onEnemy = Map.of("balanced_sweep", true, "balanced_armor_cleave", true,
                "balanced_rally", false, "balanced_unyielding", false);
        onEnemy.forEach((id, enemy) -> {
            Zombie z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 2, 1);
            ServerPlayer p = caster(h, id);
            var def = SkillRegistry.get(id).orElseThrow();
            CastResult r = SkillService.cast(p, 0);
            if (!EFFECT_MODS && !id.equals("balanced_rally")) {
                expect(h, r == CastResult.UNAVAILABLE, id + " without its mod: " + r);
                z.discard();
                return;
            }
            expect(h, r == CastResult.OK, id + ": " + r);
            z.hurt(h.getLevel().damageSources().playerAttack(p), 1);
            var type = MobEffectSkill.resolve(def.effect()).orElseThrow();
            var got = (enemy ? z : p).getEffect(type);
            expect(h, got != null && got.getAmplifier() == 0
                    && got.getDuration() == Math.round(def.effect().param("duration_sec", 0) * 20), id + " effect " + got);
            expect(h, !(enemy ? p : z).hasEffect(type), id + " hit the wrong side");
            if (id.equals("balanced_rally")) {
                expect(h, p.getAbsorptionAmount() == 4, "absorption " + p.getAbsorptionAmount());
            }
            if (id.equals("balanced_armor_cleave")) {
                z.setHealth(z.getMaxHealth());
                z.invulnerableTime = 0;
                z.hurt(h.getLevel().damageSources().magic(), 5);
                expect(h, Math.abs(z.getMaxHealth() - z.getHealth() - 6) < 0.01, "sundered damage " + (z.getMaxHealth() - z.getHealth()));
            }
            z.discard();
        });
        h.succeed();
    }

    /** Our own data has no dead ids; the test-only broken skill is found and blamed on the missing mod. */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void idCheckFindsOnlyThePlantedMistake(GameTestHelper h) {
        List<InteropCheck.Finding> all = InteropCheck.run();
        expect(h, all.stream().anyMatch(f -> f.where().equals("skill test_effect_missing") && f.missingMod()), "not found: " + all);
        // the base run has no Apothic Attributes or Cataclysm, so those skills are reported there as a missing mod
        var ours = all.stream().filter(f -> !f.where().startsWith("skill test_"))
                .filter(f -> !f.missingMod() || EFFECT_MODS).toList();
        expect(h, ours.isEmpty(), "dead ids: " + ours);
        var bad = InteropCheck.weapons(new WeaponTable(Map.of("sword", List.of("minecraft:no_such", "#minecraft:no_such")), Map.of()));
        expect(h, bad.size() == 2 && bad.stream().noneMatch(InteropCheck.Finding::missingMod), "table check " + bad);
        h.succeed();
    }

    /** -PpackMods only: every weapon of the pack's weapon mods has a listed type. */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void packWeaponsAreListed(GameTestHelper h) {
        for (String mod : List.of("wom", "simplyswords", "magistuarmory")) {
            if (!ModList.get().isLoaded(mod)) {
                continue;
            }
            int trains = 0;
            for (Item i : BuiltInRegistries.ITEM) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(i);
                if (id.getNamespace().equals(mod) && WeaponFields.fieldOf(new ItemStack(i)).isPresent()) {
                    trains++;
                }
            }
            System.out.println("[goddessrpg test] " + mod + ": " + trains + " weapons train a field");
            expect(h, trains > 0, mod + " weapons train nothing");
        }
        h.succeed();
    }
}
