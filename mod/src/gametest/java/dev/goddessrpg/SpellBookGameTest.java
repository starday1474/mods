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
import dev.goddessrpg.rules.SpellBook;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRules;
import dev.goddessrpg.rules.StarResult;
import dev.goddessrpg.skill.SkillCooldowns;
import dev.goddessrpg.skill.SkillPayloads.SlotSetPayload;
import dev.goddessrpg.skill.SkillService;
import dev.goddessrpg.skill.SkillService.CastResult;
import dev.goddessrpg.spell.SpellCasting;
import dev.goddessrpg.spell.SpellPayloads;
import dev.goddessrpg.spell.SpellPayloads.MakePayload;
import dev.goddessrpg.spell.SpellPayloads.SpellRefPayload;
import dev.goddessrpg.spell.SpellService;
import dev.goddessrpg.spell.SpellService.MakeResult;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Saving, slotting and discovering spells on a real server, by way of the packets a client sends. */
@GameTestHolder(GoddessRpg.MODID)
public class SpellBookGameTest {
    private static final String BOLT = "spell/instant/bolt/fire/";
    private static final String BOLT_CHANT = "spell/chant/bolt/fire/";
    private static final String CHARGE = "spell/charge/bolt/ice/";
    private static final String THUNDER = "spell/instant/spear/lightning/pierce+chain";
    private static final String SUN = "spell/chant/orb/fire/homing+explode";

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

    private static MakeResult make(ServerPlayer p, String key) {
        return SpellPayloads.onMake(p, new MakePayload(key, ""));
    }

    private static boolean slot(ServerPlayer p, int slot, String key) {
        return SkillService.onSlotSetRequest(p, new SlotSetPayload(slot, Optional.of(key)));
    }

    private static List<Optional<String>> slots(ServerPlayer p) {
        return RpgAttachments.get(p).slots();
    }

    private static void expect(GameTestHelper h, boolean ok, String msg) {
        if (!ok) {
            h.fail(msg);
        }
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void whoMayMakeWhat(GameTestHelper h) {
        expect(h, make(mage(h, "archer", 60), BOLT) == MakeResult.WRONG_CLASS, "archer made a spell");
        ServerPlayer low = mage(h, "elementalist", 17);
        expect(h, make(low, THUNDER) == MakeResult.LOW_CIRCLE, "circle 3 made a circle 4 spell");
        expect(h, make(low, "spell/chant/bolt/mud/") != MakeResult.OK && make(low, "goblin") != MakeResult.OK, "forged key");
        expect(h, RpgAttachments.get(low).spells().equals(SpellBook.EMPTY), "something was saved");
        ServerPlayer p = mage(h, "elementalist", 60);
        var all = SpellRules.allShapes().stream().map(s -> new SpellRecipe(s, SpellRecipe.Cast.CHANT).key()).toList();
        for (int i = 0; i < SpellBook.MAX_SAVED; i++) {
            expect(h, make(p, all.get(i)) == MakeResult.OK, "spell " + i);
        }
        expect(h, make(p, all.get(SpellBook.MAX_SAVED)) == MakeResult.FULL, "one too many");
        expect(h, SpellPayloads.onMake(p, new MakePayload(all.get(3), "내 마법")) == MakeResult.OK, "rename when full");
        expect(h, RpgAttachments.get(p).spells().saved().get(3).name().equals("내 마법"), "not renamed");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void slotsTakeOnlySavedSpells(GameTestHelper h) {
        ServerPlayer p = mage(h, "elementalist", 24);
        expect(h, !slot(p, 0, BOLT), "unsaved spell slotted");
        make(p, BOLT);
        expect(h, slot(p, 0, BOLT) && slot(p, 2, BOLT), "slot refused");
        expect(h, slots(p).get(0).isEmpty() && slots(p).get(2).equals(Optional.of(BOLT)), "in two slots " + slots(p));
        expect(h, !slot(p, 4, BOLT), "slot 5");
        expect(h, SpellService.delete(p, BOLT) && slots(p).get(2).isEmpty(), "deleted spell still slotted");
        expect(h, !SpellService.delete(p, BOLT), "deleted twice");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void onlyOneHiddenSpellIsSlotted(GameTestHelper h) {
        ServerPlayer p = mage(h, "elementalist", 24);
        for (String s : List.of(BOLT, THUNDER, SUN)) {
            expect(h, make(p, s) == MakeResult.OK, s);
        }
        expect(h, slot(p, 0, THUNDER) && slot(p, 1, BOLT) && slot(p, 2, SUN), "slot refused");
        expect(h, slots(p).equals(List.of(Optional.empty(), Optional.of(BOLT), Optional.of(SUN), Optional.empty())), "" + slots(p));
        // the same spell cast another way is still a second hidden one
        String chanted = THUNDER.replace("instant", "chant");
        make(p, chanted);
        expect(h, slot(p, 3, THUNDER) && slot(p, 0, chanted), "slot refused");
        expect(h, slots(p).equals(List.of(Optional.of(chanted), Optional.of(BOLT), Optional.empty(), Optional.empty())), "" + slots(p));
        // slots written before the list of hidden spells changed
        RpgPlayerData d = RpgAttachments.get(p);
        RpgAttachments.set(p, d.withSlot(2, Optional.of(SUN)));
        SpellService.tidySlots(p);
        expect(h, slots(p).stream().flatMap(Optional::stream).filter(s -> !s.equals(BOLT)).count() == 1, "untidy " + slots(p));
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void castsFromTheSlot(GameTestHelper h) {
        ServerPlayer p = mage(h, "elementalist", 24);
        make(p, BOLT);
        make(p, BOLT_CHANT);
        slot(p, 1, BOLT);
        slot(p, 2, BOLT_CHANT);
        expect(h, SkillService.cast(p, 1) == CastResult.OK, "cast");
        expect(h, SkillService.cast(p, 2) == CastResult.BUSY, "two casts at once");
        ServerPlayer tap = mage(h, "elementalist", 24);
        make(tap, CHARGE);
        slot(tap, 0, CHARGE);
        expect(h, SkillService.cast(tap, 0) == CastResult.OK && SpellCasting.letGo(tap) && !SpellCasting.casting(tap), "tapped charge");
        ServerPlayer dropped = mage(h, "elementalist", 24);
        make(dropped, THUNDER);
        slot(dropped, 0, THUNDER);
        RpgAttachments.setXp(dropped, Field.ELEMENTAL, new LevelProgress(3, 0));
        expect(h, SkillService.cast(dropped, 0) == CastResult.LOW_CIRCLE, "cast above the circle");
        h.runAfterDelay(12, () -> {
            expect(h, ManaAttachment.get(p) < ManaAttachment.max(p), "no mana spent");
            expect(h, ManaAttachment.get(tap) == ManaAttachment.max(tap), "tap cost mana");
            expect(h, SkillService.cast(p, 2) == CastResult.COOLDOWN, "casting it another way skipped the cooldown");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    @PrefixGameTestTemplate(false)
    public static void firstRealCastDiscovers(GameTestHelper h) {
        ServerPlayer p = mage(h, "elementalist", 24);
        ServerPlayer low = mage(h, "elementalist", 0);
        make(p, THUNDER);
        slot(p, 0, THUNDER);
        expect(h, RpgAttachments.get(p).spells().discovered().isEmpty(), "found by making it");
        expect(h, SkillService.cast(p, 0) == CastResult.OK, "cast");
        SpellCasting.begin(low, SpellRecipe.parse(THUNDER).orElseThrow(), true);
        h.runAfterDelay(12, () -> {
            expect(h, RpgAttachments.get(p).spells().discovered().equals(Set.of("thunder_dragon_spear")), "not found");
            expect(h, !SkillCooldowns.all(low).isEmpty(), "trial did not go off");
            expect(h, RpgAttachments.get(low).spells().discovered().isEmpty(), "found by an operator's trial below the circle");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void savedWithThePlayerAndKeptByReset(GameTestHelper h) {
        ServerPlayer p = mage(h, "elementalist", 24);
        SpellPayloads.onMake(p, new MakePayload(THUNDER, "번쩍"));
        slot(p, 0, THUNDER);
        RpgPlayerData d = RpgAttachments.get(p);
        d = d.withSpells(d.spells().withDiscovered("little_sun"));
        var nbt = RpgPlayerData.CODEC.encodeStart(NbtOps.INSTANCE, d).getOrThrow();
        expect(h, RpgPlayerData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow().equals(d), "lost in the save");
        // a character saved before spells existed
        ((net.minecraft.nbt.CompoundTag) nbt).remove("spells");
        RpgPlayerData old = RpgPlayerData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow();
        expect(h, old.spells().equals(SpellBook.EMPTY) && old.level().equals(d.level()), "old save");
        RpgAttachments.set(p, old);
        SpellService.tidySlots(p);
        expect(h, slots(p).get(0).isEmpty(), "slot of a lost spell kept");
        RpgPlayerData reset = d.resetKeepKnowledge();
        expect(h, reset.spells().equals(d.spells()) && reset.slots().stream().allMatch(Optional::isEmpty), "reset");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void clientsGetTheNumbers(GameTestHelper h) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        SpellRefPayload.STREAM_CODEC.encode(buf, SpellRefPayload.fromServer());
        SpellRefPayload got = SpellRefPayload.STREAM_CODEC.decode(buf);
        expect(h, got.tuning().equals(RpgDataLoader.spellTuning()) && got.hidden().equals(RpgDataLoader.hiddenSpells())
                && got.hidden().byShape().size() == 4, "changed on the way");
        h.succeed();
    }
}
