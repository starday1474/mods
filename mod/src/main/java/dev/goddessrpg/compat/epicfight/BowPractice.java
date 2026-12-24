package dev.goddessrpg.compat.epicfight;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.item.GreatbowItem;
import dev.goddessrpg.skill.client.BowControls;
import dev.goddessrpg.skill.client.PierceEffects;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Multiplayer bow controls. Clients send buttons, never animation ids or positions. */
public final class BowPractice {
    public static final int SHOOT = 1, AIM = 2, SPECIAL = 4, READY = 8;
    public static final int FRONT = 16, BACK = 32, LEFT = 64, RIGHT = 128;
    public static final int CANCEL = 256, ABILITY = 512, SWAP = 1024;
    public static final int CHARGE_TICKS = 12;
    public static final int MAINTAIN_TICKS = 70;
    public static final int DECAY_STEP_TICKS = 30;
    public static final int MAX_LEVEL = 4;
    public static final int MAX_STREAK = 4;
    public static final double BASE_SPREAD_STEP_DEG = 4.0;
    public static final double SPREAD_SCALE = 1.30;
    public static final double SPREAD_STEP_DEG = BASE_SPREAD_STEP_DEG * SPREAD_SCALE;

    static final String PIERCE = "archer_pierce_stance";
    private static final String[] LOOP_CLIPS = {"archer_carry", "archer_draw", "archer_charge_hold"};
    private static final Map<ServerPlayer, BowPractice> PLAYERS = new HashMap<>();

    public static double spreadAngleDegrees(int index, int count) {
        return (index - (count - 1) / 2.0) * SPREAD_STEP_DEG;
    }

    public static boolean equipped(Player player) {
        var bow = player.getOffhandItem();
        var name = bow.get(DataComponents.CUSTOM_NAME);
        return player.isAlive() && !player.isSpectator() && !player.isPassenger()
                && player.getMainHandItem().isEmpty() && (bow.getItem() instanceof GreatbowItem
                || bow.is(Items.BOW) && name != null && name.getString().equals("별빛 장궁"));
    }

    public record Buttons(int held, int pressed) implements CustomPacketPayload {
        static final Type<Buttons> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "bow_practice"));
        static final StreamCodec<RegistryFriendlyByteBuf, Buttons> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Buttons::held, ByteBufCodecs.VAR_INT, Buttons::pressed, Buttons::new);

        @Override
        public Type<Buttons> type() {
            return TYPE;
        }
    }

    public record Charge(int level, int streak, int timerPct) implements CustomPacketPayload {
        static final Type<Charge> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "bow_charge"));
        static final StreamCodec<RegistryFriendlyByteBuf, Charge> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Charge::level,
                ByteBufCodecs.VAR_INT, Charge::streak,
                ByteBufCodecs.VAR_INT, Charge::timerPct,
                Charge::new);

        @Override
        public Type<Charge> type() {
            return TYPE;
        }
    }

    public static boolean canSwap(Player player) {
        return player.isAlive() && !player.isSpectator() && player.containerMenu == player.inventoryMenu
                && (player.getMainHandItem().getItem() instanceof GreatbowItem
                || player.getMainHandItem().isEmpty() && player.getOffhandItem().getItem() instanceof GreatbowItem);
    }

    public static void swap(ServerPlayer player) {
        if (!canSwap(player)) return;
        var swap = CommonHooks.onLivingSwapHandItems(player);
        if (swap.isCanceled()) return;
        var state = PLAYERS.remove(player);
        if (state != null) state.endAll(player);
        player.setItemInHand(InteractionHand.OFF_HAND, swap.getItemSwappedToOffHand());
        player.setItemInHand(InteractionHand.MAIN_HAND, swap.getItemSwappedToMainHand());
        player.stopUsingItem();
        player.inventoryMenu.broadcastChanges();
    }

    private static BowPractice ensureState(ServerPlayer player) {
        var item = player.getOffhandItem().getItem();
        var state = PLAYERS.get(player);
        if (state == null || state.weapon != item) {
            if (state != null) state.endAll(player);
            state = new BowPractice();
            state.weapon = item;
            state.lastInput = player.tickCount;
            PLAYERS.put(player, state);
        }
        return state;
    }

    private static void receive(ServerPlayer player, Buttons input) {
        if (input.pressed() == SWAP) {
            swap(player);
            return;
        }
        if (!equipped(player)) return;
        if (input.pressed() == CANCEL) {
            var state = PLAYERS.get(player);
            if (state != null) {
                state.held = 0;
                state.pressed = 0;
                state.drawing = false;
                state.queued = null;
                state.specialUntil = state.readyUntil = -1;
                state.resetAimRetention();
                state.stopAimLoops(player);
            }
            return;
        }
        var state = ensureState(player);
        state.held = input.held() & 15;
        state.pressed |= input.pressed() & (255 | ABILITY);
        state.lastInput = player.tickCount;
    }

    public static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) ->
                event.registrar("4").playToClient(Charge.TYPE, Charge.CODEC, (charge, context) ->
                                context.enqueueWork(() -> BowControls.setCharge(charge.level(), charge.streak(), charge.timerPct())))
                        .playToClient(PierceShot.TYPE, PierceShot.CODEC, (shot, context) ->
                                context.enqueueWork(() -> PierceEffects.start(shot)))
                        .playToServer(Buttons.TYPE, Buttons.CODEC, (input, context) ->
                                context.enqueueWork(() -> {
                                    if (context.player() instanceof ServerPlayer player) receive(player, input);
                                })));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
            if (!equipped(player)) {
                var removed = PLAYERS.remove(player);
                if (removed != null) removed.endAll(player);
                return;
            }
            var state = ensureState(player);
            if (player.tickCount - state.lastInput > 40) {
                state.held = 0;
                state.drawing = false;
            }
            state.tick(player);
            state.pressed = 0;
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) PLAYERS.remove(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                var removed = PLAYERS.remove(player);
                if (removed != null) removed.endAll(player);
            }
        });
    }

    private Item weapon;
    private int shotCharge, shotStreak;
    private int held, pressed, lastInput;
    private int unlock, comboUntil, charge, streak, nextCharge, maintainUntil;
    private int holdStartLevel, heldTicks;
    private boolean prevAimHeld;
    private String loop;
    private int checkLoop;
    private int reportedCharge = -1, reportedStreak = -1, reportedPctBucket = -1;
    private boolean drawing, pending, afterPower, afterBack;
    private int specialUntil = -1, readyUntil = -1;
    private String queued;
    private String active;

    private void resetAimRetention() {
        charge = 0;
        streak = 0;
        maintainUntil = 0;
        afterPower = false;
        afterBack = false;
    }

    private void stopAimLoops(ServerPlayer player) {
        if (!player.isAlive()) return;
        for (String name : new String[]{"archer_draw", "archer_charge_hold", "archer_draw_in"}) {
            AnimPlayer.stopClip(player, name);
        }
        if ("archer_draw".equals(loop) || "archer_charge_hold".equals(loop)) loop = null;
        if ("archer_draw_in".equals(active)) active = null;
    }

    private void endAll(ServerPlayer player) {
        if (player.isAlive()) {
            for (String name : LOOP_CLIPS) AnimPlayer.stopClip(player, name);
            if (loop != null) AnimPlayer.stopClip(player, loop);
            if (active != null) AnimPlayer.stopClip(player, active);
        }
        loop = null;
        active = null;
        pending = false;
        drawing = false;
        queued = null;
        specialUntil = readyUntil = -1;
        prevAimHeld = false;
        resetAimRetention();
        sendCharge(player, 0, 0, 0);
    }

    private void sendCharge(ServerPlayer player, int level, int streakCount, int pct) {
        if (player.connection != null) {
            PacketDistributor.sendToPlayer(player, new Charge(level, streakCount, pct));
        }
        reportedCharge = level;
        reportedStreak = streakCount;
        reportedPctBucket = pct / 5;
    }

    int chargeLevel() { return charge; }
    int streakCount() { return streak; }

    int remainingMaintainPct(int now) {
        if (charge <= 0) return 0;
        if (drawing) return 100;
        if (maintainUntil <= now) return 0;
        return Math.clamp((int) Math.round((maintainUntil - now) * 100.0 / MAINTAIN_TICKS), 0, 100);
    }

    static int arrows(String move, int charge) {
        return switch (move) {
            case "archer_quick_shot" -> 5;
            case "archer_power_shot", "archer_power_finish" -> 3 + Math.max(1, charge);
            default -> 1;
        };
    }

    static float damage(int charge) {
        return damage("archer_charge_shot", charge, 0);
    }

    static float damage(String move, int level, int streak) {
        int lv = Math.clamp(level, 0, MAX_LEVEL);
        float focusMult = lv >= MAX_LEVEL ? (1.0F + 0.08F * Math.clamp(streak, 0, MAX_STREAK)) : 1.0F;
        float normal = switch (lv) {
            case 0 -> 3.5F;
            case 1 -> 4.5F;
            case 2 -> 6.5F;
            case 3 -> 9.5F;
            default -> 13.0F * focusMult;
        };
        return switch (move) {
            case "archer_quick_shot" -> 1.8F;
            case "archer_power_shot", "archer_power_finish" -> switch (Math.clamp(lv, 1, MAX_LEVEL)) {
                case 1 -> 2.0F;
                case 2 -> 2.7F;
                case 3 -> 3.5F;
                default -> 4.5F * focusMult;
            };
            case "archer_pierce_stance" -> normal * 1.75F;
            default -> normal;
        };
    }

    // Only Epic Fight's server-side contact event may consume a pending shot or skill.
    static void contact(ServerPlayer player, String clip) {
        var state = PLAYERS.get(player);
        if (state == null || !state.pending || !clip.equals(state.active) || !equipped(player)
                || state.weapon != player.getOffhandItem().getItem()) return;
        state.pending = false;
        if (PIERCE.equals(clip)) PierceShot.release(player);
        if (state.weapon instanceof GreatbowItem bow) {
            if ("archer_skill".equals(clip)) bow.activate(player);
            else GreatbowArrow.volley(player, bow, clip, state.shotCharge, state.shotStreak, arrows(clip, state.shotCharge));
        } else {
            var point = player.getEyePosition().add(player.getLookAngle().scale(0.85));
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z,
                    2 + state.shotCharge, 0.07, 0.07, 0.07, 0.035);
        }
    }

    private void tick(ServerPlayer player) {
        int now = player.tickCount;
        String move = selectMove(now, held, pressed, candidate -> canExecute(player, candidate), false);
        boolean wantsAim = (held & AIM) != 0 || drawing;
        if (wantsAim || pending) player.setYBodyRot(player.getYRot());
        if (now >= unlock) {
            if (move != null) play(player, move);
            else maintainLoop(player, now, wantsAim);
        }
        int pct = remainingMaintainPct(now);
        if (charge != reportedCharge || streak != reportedStreak || pct / 5 != reportedPctBucket) {
            sendCharge(player, charge, streak, pct);
        }
    }

    private void maintainLoop(ServerPlayer player, int now, boolean aiming) {
        if (SkillAnimations.busy(player) || pending) return;
        if (!aiming) {
            active = null;
            ensureLoop(player, now, "archer_carry");
            return;
        }
        if ((loop == null || "archer_carry".equals(loop)) && active == null) {
            if (AnimPlayer.play(player, "archer_draw_in") == AnimPlayer.Result.OK) {
                active = "archer_draw_in";
                loop = null;
                unlock = now + SkillAnimations.lengthTicks(active);
            }
            return;
        }
        ensureLoop(player, now, drawing ? "archer_charge_hold" : "archer_draw");
    }

    private void ensureLoop(ServerPlayer player, int now, String desired) {
        if (desired.equals(loop)) {
            if (now < checkLoop) return;
            checkLoop = now + 5;
            if (AnimPlayer.isPlaying(player, loop)) return;
        }
        if (AnimPlayer.play(player, desired) == AnimPlayer.Result.OK) {
            loop = desired;
            active = null;
            checkLoop = now + 5;
        }
    }

    String selectMove(int now, int held, int pressed) {
        return selectMove(now, held, pressed, m -> true, true);
    }

    private String selectMove(int now, int held, int pressed, Predicate<String> canRun, boolean autoCommit) {
        boolean aimHeld = (held & AIM) != 0;
        if (aimHeld && (!prevAimHeld || (pressed & AIM) != 0)) {
            if (charge == 0) charge = 1;
            maintainUntil = now + MAINTAIN_TICKS;
        }
        prevAimHeld = aimHeld;

        if (!aimHeld && !drawing && queued == null && specialUntil < 0 && readyUntil < 0) {
            resetAimRetention();
        } else if (aimHeld && !drawing && queued == null && now >= unlock && maintainUntil > 0 && now > maintainUntil) {
            streak = 0;
            if (charge > 1) charge--;
            maintainUntil = now + DECAY_STEP_TICKS;
        }

        boolean transition = "archer_draw_in".equals(active)
                || active != null && active.startsWith("archer_charge_step");
        if (unlock - now > 3 && !transition) return null;

        if ((pressed & ABILITY) != 0) {
            drawing = false;
            specialUntil = readyUntil = -1;
            queued = "skill";
        }
        if ((pressed & SHOOT) != 0 && queued == null) {
            drawing = true;
            holdStartLevel = Math.max(1, charge);
            charge = holdStartLevel;
            heldTicks = 0;
            nextCharge = now + CHARGE_TICKS;
            maintainUntil = now + MAINTAIN_TICKS;
        }
        if (drawing) {
            if ((pressed & SHOOT) == 0) heldTicks++;
            maintainUntil = now + MAINTAIN_TICKS;
            if (now >= nextCharge && charge < MAX_LEVEL) {
                charge++;
                nextCharge = now + CHARGE_TICKS;
            }
        }

        int keys = held | pressed;
        // Give the second thumb button one tick to complete the chord.
        if ((pressed & SPECIAL) != 0) specialUntil = now + 1;
        if ((pressed & READY) != 0) readyUntil = now + 1;
        boolean chord = specialUntil >= now && (readyUntil >= now || (keys & READY) != 0)
                || readyUntil >= now && (keys & SPECIAL) != 0;
        if (chord) {
            queued = "pierce_stance";
            specialUntil = readyUntil = -1;
            drawing = false;
        } else if (specialUntil >= 0 && now >= specialUntil) {
            queued = (charge == 0 && !drawing) ? "quick_shot" : "power_shot";
            specialUntil = -1;
            drawing = false;
        } else if (readyUntil >= 0 && now >= readyUntil) {
            readyUntil = -1;
            if (afterPower) queued = "power_finish";
        } else if (drawing && (held & SHOOT) == 0 && specialUntil < 0) {
            if (afterBack) queued = "backstep_shot";
            else if (now <= comboUntil || (holdStartLevel >= 2 && heldTicks < CHARGE_TICKS)) queued = "follow_shot";
            else queued = "charge_shot";
            drawing = false;
        }

        if ((pressed & FRONT) != 0) queued = "charge_step_forward";
        else if ((pressed & BACK) != 0) queued = "charge_step_back";
        else if ((pressed & LEFT) != 0) queued = "charge_step_left";
        else if ((pressed & RIGHT) != 0) queued = "charge_step";

        if (now < unlock) return null;
        String next = queued;
        queued = null;
        if (next == null || !canRun.test(next)) return null;
        if (autoCommit) commitMove(now, next, held);
        return next;
    }

    private static int unlockTicks(String move) {
        var entry = AnimIndex.find("archer_" + move);
        if (entry == null) return 8;
        var phase = entry.phase();
        return Math.round((phase == null ? entry.length() : phase.recovery()) * 20);
    }

    private void commitMove(int now, String move, int held) {
        boolean aimHeld = (held & AIM) != 0;
        int effectiveLevel = "quick_shot".equals(move) ? charge : Math.max(1, charge);
        shotCharge = effectiveLevel;
        shotStreak = effectiveLevel >= MAX_LEVEL ? streak : 0;

        switch (move) {
            case "charge_shot", "follow_shot", "backstep_shot" -> {
                if (aimHeld) {
                    if (holdStartLevel >= MAX_LEVEL) {
                        charge = MAX_LEVEL;
                        streak = Math.min(MAX_STREAK, streak + 1);
                    } else if (effectiveLevel >= MAX_LEVEL) {
                        charge = MAX_LEVEL;
                    } else if (heldTicks < CHARGE_TICKS) {
                        charge = Math.min(MAX_LEVEL, effectiveLevel + 1);
                    } else {
                        charge = effectiveLevel;
                    }
                } else {
                    charge = 0;
                    streak = 0;
                }
            }
            case "quick_shot" -> charge = aimHeld ? Math.max(1, charge) : 0;
            case "power_shot", "power_finish", "pierce_stance" -> {
                charge = effectiveLevel;
                if (effectiveLevel >= MAX_LEVEL) streak = Math.min(MAX_STREAK, streak + 1);
            }
            case "charge_step", "charge_step_left", "charge_step_forward", "charge_step_back" -> {
                if (charge >= MAX_LEVEL) streak = Math.min(MAX_STREAK, streak + 1);
                else charge = Math.min(MAX_LEVEL, Math.max(1, charge) + 1);
            }
            case "skill" -> {
                if (!aimHeld) {
                    charge = 0;
                    streak = 0;
                }
            }
            default -> {}
        }

        int dur = unlockTicks(move);
        if (aimHeld || move.startsWith("charge_step")) {
            maintainUntil = now + dur + ("pierce_stance".equals(move) ? MAINTAIN_TICKS + 20 : MAINTAIN_TICKS);
        } else {
            maintainUntil = 0;
        }
        afterPower = "power_shot".equals(move);
        afterBack = "charge_step_back".equals(move);
        unlock = now + dur;
        comboUntil = unlock + 10;
    }

    private boolean canExecute(ServerPlayer player, String move) {
        String id = "archer_" + move;
        var entry = AnimIndex.find(id);
        boolean step = move.startsWith("charge_step");
        if (entry == null || SkillAnimations.busy(player) || step && !player.onGround()) return false;
        if ("skill".equals(move) && (!(weapon instanceof GreatbowItem bow) || !bow.hasSkill()
                || player.getCooldowns().isOnCooldown(bow))) return false;
        return !step || SkillAnimations.hasStamina(player, 2);
    }

    private void play(ServerPlayer player, String move) {
        if (!canExecute(player, move)) return;
        String id = "archer_" + move;
        var entry = AnimIndex.find(id);
        if (entry == null) return;
        boolean step = move.startsWith("charge_step");
        if (AnimPlayer.play(player, id) != AnimPlayer.Result.OK) return;
        if (step) SkillAnimations.consumeStamina(player, 2);
        if (entry.kind() != AnimIndex.Kind.UPPER) loop = null;
        active = id;
        pending = entry.phase() != null;
        commitMove(player.tickCount, move, held);
        if (PIERCE.equals(id)) PierceShot.charge(player, Math.round(entry.phase().contact() * 20));
    }
}
