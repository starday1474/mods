package dev.goddessrpg;

import com.mojang.authlib.GameProfile;
import dev.goddessrpg.creation.CreationService;
import dev.goddessrpg.growth.GrowthEvents;
import dev.goddessrpg.item.RpgItems;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.player.RpgSync;
import dev.goddessrpg.player.RpgSync.Sent;
import dev.goddessrpg.player.RpgSync.SyncPayload;
import dev.goddessrpg.player.RpgSync.XpPayload;
import dev.goddessrpg.rules.CreationChoice;
import dev.goddessrpg.rules.CreationChoice.Allocation;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.skill.SkillEffects;
import io.netty.buffer.Unpooled;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.item.CapabilityItem;

@GameTestHolder(GoddessRpg.MODID)
public class StarterKitSyncGameTest {
    private static ServerPlayer fakePlayer(GameTestHelper h) {
        return new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new GameProfile(UUID.randomUUID(), "kit-fake"), ClientInformation.createDefault());
    }

    private static ServerPlayer balanced(GameTestHelper h) {
        ServerPlayer p = fakePlayer(h);
        create(h, p);
        return p;
    }

    private static void create(GameTestHelper h, ServerPlayer p) {
        CreationService.onLogin(p);
        expect(h, CreationService.submit(p, new CreationChoice("balanced", new Allocation(3, 3, 3, 3))), "creation refused");
    }

    private static void expect(GameTestHelper h, boolean ok, String msg) {
        if (!ok) {
            h.fail(msg);
        }
    }

    private static int count(ServerPlayer p, Item item) {
        return p.getInventory().countItem(item);
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void creationGivesSwordAndShieldOnce(GameTestHelper h) {
        ServerPlayer p = balanced(h);
        expect(h, count(p, RpgItems.TRAINING_SWORD.get()) == 1, "no sword");
        expect(h, p.getOffhandItem().is(RpgItems.TRAINING_SHIELD.get()), "offhand " + p.getOffhandItem());
        CreationService.reopen(p, true);
        create(h, p);
        expect(h, count(p, RpgItems.TRAINING_SWORD.get()) == 1 && count(p, RpgItems.TRAINING_SHIELD.get()) == 1
                && count(p, RpgItems.GODDESS_TOME.get()) == 1, "kit duplicated");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void kitNeverReplacesTheOffhandItem(GameTestHelper h) {
        ServerPlayer p = fakePlayer(h);
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH, 3));
        create(h, p);
        expect(h, p.getOffhandItem().is(Items.TORCH) && p.getOffhandItem().getCount() == 3, "torches lost");
        expect(h, count(p, RpgItems.TRAINING_SHIELD.get()) == 1, "shield not in the inventory");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void trainingShieldIsAShieldForEpicFight(GameTestHelper h) {
        ItemStack s = new ItemStack(RpgItems.TRAINING_SHIELD.get());
        expect(h, s.canPerformAction(ItemAbilities.SHIELD_BLOCK), "cannot block");
        CapabilityItem cap = EpicFightCapabilities.getItemStackCapability(s);
        expect(h, cap != null && cap.getWeaponCategory() == CapabilityItem.WeaponCategories.SHIELD, "category "
                + (cap == null ? null : cap.getWeaponCategory()));
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void hitsInOneTickSendOneXpPacket(GameTestHelper h) {
        ServerPlayer p = balanced(h);
        RpgSync.flush(p);
        expect(h, RpgSync.flush(p) == Sent.NONE, "nothing changed but something was sent");
        for (int i = 0; i < 3; i++) {
            GrowthEvents.grant(p, Field.SWORD, 1);
        }
        expect(h, RpgAttachments.get(p).xpOf(Field.SWORD) == 3.0, "xp " + RpgAttachments.get(p).xpOf(Field.SWORD));
        expect(h, RpgSync.flush(p) == Sent.XP, "xp alone must not send everything");
        expect(h, RpgSync.flush(p) == Sent.NONE, "sent twice");
        // anything else in the same tick means the whole data
        GrowthEvents.grant(p, Field.SWORD, 1);
        RpgAttachments.set(p, RpgAttachments.get(p).withTome("t", 0.1, 0.5));
        GrowthEvents.grant(p, Field.SWORD, 1);
        expect(h, RpgSync.flush(p) == Sent.ALL, "general change lost");
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void markedChangesAreFlushedByTheTick(GameTestHelper h) {
        ServerPlayer p = balanced(h);
        h.runAfterDelay(2, () -> {
            expect(h, RpgSync.flush(p) == Sent.NONE, "still waiting after the tick ended");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void xpPacketRebuildsTheServerData(GameTestHelper h) {
        ServerPlayer p = balanced(h);
        RpgPlayerData client = RpgAttachments.get(p);
        GrowthEvents.grant(p, Field.SWORD, 5);
        GrowthEvents.grant(p, Field.DEFENSE, 2);
        RpgPlayerData server = RpgAttachments.get(p);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        XpPayload.STREAM_CODEC.encode(buf, RpgSync.xpPayload(server, Set.of(Field.SWORD, Field.DEFENSE)));
        int small = buf.readableBytes();
        XpPayload back = XpPayload.STREAM_CODEC.decode(buf);
        expect(h, back.applyTo(client).equals(server), "client " + back.applyTo(client) + " != " + server);
        RegistryFriendlyByteBuf full = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        SyncPayload.STREAM_CODEC.encode(full, new SyncPayload(server));
        System.out.println("[goddessrpg test] two-field xp packet " + small + " bytes, full packet " + full.readableBytes());
        expect(h, small * 10 < full.readableBytes(), "xp packet " + small + " vs full " + full.readableBytes());
        h.succeed();
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void onlyADifferentHandItemRefreshesPassives(GameTestHelper h) {
        ItemStack sword = new ItemStack(RpgItems.TRAINING_SWORD.get());
        ItemStack worn = sword.copy();
        worn.setDamageValue(5);
        expect(h, !SkillEffects.affectsPassives(EquipmentSlot.MAINHAND, sword, worn), "durability refreshes");
        expect(h, !SkillEffects.affectsPassives(EquipmentSlot.CHEST, ItemStack.EMPTY, new ItemStack(Items.IRON_CHESTPLATE)),
                "armor refreshes");
        expect(h, SkillEffects.affectsPassives(EquipmentSlot.MAINHAND, ItemStack.EMPTY, sword)
                && SkillEffects.affectsPassives(EquipmentSlot.OFFHAND, new ItemStack(RpgItems.TRAINING_SHIELD.get()),
                ItemStack.EMPTY), "hand change ignored");
        h.succeed();
    }
}
