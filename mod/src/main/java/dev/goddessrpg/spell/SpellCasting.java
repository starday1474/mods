package dev.goddessrpg.spell;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.compat.epicfight.AnimIndex;
import dev.goddessrpg.compat.epicfight.AnimPlayer;
import dev.goddessrpg.compat.epicfight.BowPractice;
import dev.goddessrpg.compat.epicfight.SkillAnimations;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.mana.ManaAttachment;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRecipe.Cast;
import dev.goddessrpg.rules.SpellRules;
import dev.goddessrpg.rules.SpellTuning;
import dev.goddessrpg.skill.SkillCooldowns;
import dev.goddessrpg.skill.SkillService.CastResult;
import dev.goddessrpg.spell.client.CastBar;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Casting a player-made spell, decided on the server alone: prepare (chant or charge) -> release motion -> the spell
 * goes off at the motion's contact time. Mana and cooldown are taken only at that last moment, so a broken cast costs
 * nothing. Epic Fight animations only follow; the timing here never waits for them.
 */
public final class SpellCasting {
    /** The only class that makes spells for now; summoner and healer follow later. */
    public static final String CASTER_SUBTYPE = "elementalist";

    private static final ResourceLocation SLOW_ID =
            ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "spell_casting");
    private static final Map<UUID, SpellCasting> ACTIVE = new HashMap<>();

    private final ServerPlayer player;
    private final ServerLevel level;
    private final Item weapon;
    private final SpellRecipe recipe;
    private final SpellRules.Stats stats;
    private final boolean trial;
    private final long startedAt;
    /** Server time the spell goes off; -1 while preparing. */
    private long firesAt = -1;
    private double chargeShare = 1;

    private SpellCasting(ServerPlayer player, SpellRecipe recipe, SpellRules.Stats stats, boolean trial) {
        this.player = player;
        this.level = player.serverLevel();
        this.weapon = player.getMainHandItem().getItem();
        this.recipe = recipe;
        this.stats = stats;
        this.trial = trial;
        this.startedAt = SkillCooldowns.now(player);
    }

    /** Server -> owner, for the cast bar: {@code ticks} until ready (0 = no cast), {@code charge}: held and released. */
    public record CastStatePayload(int ticks, boolean charge) implements CustomPacketPayload {
        public static final Type<CastStatePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "cast_state"));
        public static final StreamCodec<ByteBuf, CastStatePayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, CastStatePayload::ticks, ByteBufCodecs.BOOL, CastStatePayload::charge,
                CastStatePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(CastStatePayload.TYPE,
                CastStatePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> CastBar.start(p.ticks(), p.charge()))));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> List.copyOf(ACTIVE.values()).forEach(SpellCasting::tick));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> ACTIVE.clear());
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p && casting(p) && e.getNewDamage()
                    >= p.getMaxHealth() * RpgDataLoader.spellTuning().casting().interruptDamageShare()) {
                ACTIVE.get(p.getUUID()).interrupt();
            }
        });
    }

    public static boolean casting(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /**
     * Starts a cast. {@code trial} (the operator command) skips who may cast it and never lacks mana: it takes what is
     * there. Nothing starts unless the result is OK.
     */
    public static CastResult begin(ServerPlayer player, SpellRecipe recipe, boolean trial) {
        RpgPlayerData data = RpgAttachments.get(player);
        SpellTuning t = RpgDataLoader.spellTuning();
        SpellRules.Stats stats = SpellRules.evaluate(t, RpgDataLoader.hiddenSpells(), recipe);
        if (!trial) {
            if (!data.inquiryDone() || !data.subtype().equals(java.util.Optional.of(CASTER_SUBTYPE))) {
                return CastResult.WRONG_CLASS;
            }
            if (SpellRules.circleAt(t, data.levelOf(Field.ELEMENTAL)) < stats.circle()) {
                return CastResult.LOW_CIRCLE;
            }
        }
        if (!SkillCooldowns.isReady(player, recipe.shape().key())) {
            return CastResult.COOLDOWN;
        }
        if (!player.isAlive() || player.isSpectator() || casting(player) || BowPractice.equipped(player)
                || SkillAnimations.disturbed(player)) {
            return CastResult.BUSY;
        }
        if (!trial && ManaAttachment.get(player) < stats.mana()) {
            return CastResult.NO_MANA;
        }
        SpellCasting cast = new SpellCasting(player, recipe, stats, trial);
        ACTIVE.put(player.getUUID(), cast);
        if (recipe.cast() == Cast.INSTANT) {
            cast.release();
        } else {
            cast.slow(t.casting().moveSpeed());
            SkillAnimations.play(player, cast.loop());
            cast.sync(cast.prepareTicks());
        }
        return CastResult.OK;
    }

    /**
     * The player let go of the key. Only a charge cares: too early drops it for free, otherwise it fires with the damage
     * share charged so far. False when there was no charge to let go of.
     */
    public static boolean letGo(ServerPlayer player) {
        SpellCasting c = ACTIVE.get(player.getUUID());
        if (c == null || c.recipe.cast() != Cast.CHARGE || c.firesAt >= 0) {
            return false;
        }
        double share = Math.min(1, (double) (c.now() - c.startedAt) / c.prepareTicks());
        if (share < RpgDataLoader.spellTuning().casting().minCharge()) {
            c.end();
        } else {
            c.chargeShare = share;
            c.release();
        }
        return true;
    }

    /** Drops the cast without a message or cost. */
    public static void cancel(ServerPlayer player) {
        SpellCasting c = ACTIVE.get(player.getUUID());
        if (c != null) {
            c.end();
        }
    }

    private long now() {
        return SkillCooldowns.now(player);
    }

    private int prepareTicks() {
        return Math.max(1, (int) Math.round(stats.castSec() * 20));
    }

    private String loop() {
        return recipe.cast() == Cast.CHARGE ? "mage_charge_hold" : "mage_cast_long_loop";
    }

    private String releaseClip() {
        return switch (recipe.cast()) {
            case INSTANT -> "mage_cast_instant";
            case CHANT -> "mage_cast_long_release";
            case CHARGE -> "mage_charge_release";
        };
    }

    private void tick() {
        if (!player.isAlive() || player.isRemoved() || player.isSpectator() || player.serverLevel() != level) {
            end();
            return;
        }
        boolean preparing = firesAt < 0;
        // the release motion itself locks the body, so from then on only being hurt counts
        if (player.getMainHandItem().getItem() != weapon
                || (preparing ? SkillAnimations.disturbed(player) : SkillAnimations.hurt(player))) {
            interrupt();
            return;
        }
        long now = now();
        if (!preparing) {
            if (now >= firesAt) {
                fire();
            }
            return;
        }
        long hold = recipe.cast() == Cast.CHARGE
                ? Math.round(RpgDataLoader.spellTuning().casting().maxHoldSec() * 20) : 0;
        if (now >= startedAt + prepareTicks() + hold) {
            release();
        }
    }

    private void release() {
        stopPreparing();
        AnimIndex.Entry clip = AnimIndex.find(releaseClip());
        firesAt = now() + (clip == null || clip.phase() == null ? 0 : Math.round(clip.phase().contact() * 20));
        SkillAnimations.play(player, releaseClip());
    }

    private void fire() {
        ACTIVE.remove(player.getUUID());
        double cost = trial ? Math.min(stats.mana(), ManaAttachment.get(player)) : stats.mana();
        if (!ManaAttachment.tryConsume(player, cost)) {
            return; // spent elsewhere meanwhile
        }
        SkillCooldowns.start(player, recipe.shape().key(), stats.cooldownSec());
        int fieldLevel = RpgAttachments.get(player).levelOf(Field.ELEMENTAL);
        double damage = SpellRules.damageAt(RpgDataLoader.spellTuning(), stats, fieldLevel) * chargeShare;
        // placeholder until the forms exist: shows where the spell leaves the hand
        var at = player.getEyePosition().add(player.getLookAngle().scale(1.2));
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 24, 0.12, 0.12, 0.12, 0.08);
        NeoForge.EVENT_BUS.post(new SpellReleasedEvent(player, recipe, stats, damage));
    }

    private void interrupt() {
        end();
        if (player.connection != null) {
            player.displayClientMessage(Component.translatable("goddessrpg.cast.interrupted"), true);
        }
    }

    private void end() {
        ACTIVE.remove(player.getUUID());
        stopPreparing();
    }

    private void stopPreparing() {
        slow(1);
        if (recipe.cast() != Cast.INSTANT) {
            AnimPlayer.stopClip(player, loop());
            sync(0);
        }
    }

    private void slow(double speed) {
        var attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute != null) {
            attribute.removeModifier(SLOW_ID);
            if (speed < 1) {
                attribute.addTransientModifier(new AttributeModifier(SLOW_ID, speed - 1,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }

    private void sync(int ticks) {
        if (player.connection != null && !player.isRemoved()) {
            PacketDistributor.sendToPlayer(player, new CastStatePayload(ticks, recipe.cast() == Cast.CHARGE));
        }
    }
}
