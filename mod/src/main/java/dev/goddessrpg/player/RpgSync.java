package dev.goddessrpg.player;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.client.ClientSync;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.LevelProgress;
import io.netty.buffer.ByteBuf;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ByIdMap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Pushes {@link RpgPlayerData} to its owner. Changes are only marked while a tick runs and are sent once at its end:
 * the whole data after a general change, or just the touched fields' level and xp when nothing but xp moved (every
 * weapon hit does that, so it must stay small). Login, respawn and dimension change send the whole data at once,
 * because the client has just rebuilt its player.
 */
public final class RpgSync {
    private RpgSync() {}

    /** What a flush sent (also reported for players without a connection, so tests can see it). */
    public enum Sent { NONE, XP, ALL }

    private static final class Pending {
        final ServerPlayer player;
        boolean all;
        final EnumSet<Field> xp = EnumSet.noneOf(Field.class);

        Pending(ServerPlayer player) {
            this.player = player;
        }
    }

    /** Server thread only. */
    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    public record SyncPayload(RpgPlayerData data) implements CustomPacketPayload {
        public static final Type<SyncPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> STREAM_CODEC =
                RpgPlayerData.STREAM_CODEC.map(SyncPayload::new, SyncPayload::data);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Level and xp of the fields that changed; the client merges them into the data it has. */
    public record XpPayload(Map<Field, LevelProgress> fields) implements CustomPacketPayload {
        public static final Type<XpPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "xp_sync"));
        private static final StreamCodec<ByteBuf, Field> FIELD =
                ByteBufCodecs.idMapper(ByIdMap.continuous(Field::ordinal, Field.values(), ByIdMap.OutOfBoundsStrategy.ZERO),
                        Field::ordinal);
        private static final StreamCodec<ByteBuf, LevelProgress> PROGRESS = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, LevelProgress::level, ByteBufCodecs.DOUBLE, LevelProgress::xp, LevelProgress::new);
        public static final StreamCodec<RegistryFriendlyByteBuf, XpPayload> STREAM_CODEC =
                ByteBufCodecs.<ByteBuf, Field, LevelProgress, Map<Field, LevelProgress>>map(
                        n -> new EnumMap<>(Field.class), FIELD, PROGRESS)
                        .map(XpPayload::new, XpPayload::fields).cast();

        /** {@code data} with these fields' level and xp. */
        public RpgPlayerData applyTo(RpgPlayerData data) {
            for (Map.Entry<Field, LevelProgress> e : fields.entrySet()) {
                data = data.withXp(e.getKey(), e.getValue());
            }
            return data;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RpgSync::onRegisterPayloads);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> sendIfServer(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> sendIfServer(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> sendIfServer(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> PENDING.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> flushAll());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> PENDING.clear());
    }

    private static void sendIfServer(net.minecraft.world.entity.player.Player p) {
        if (p instanceof ServerPlayer sp) {
            send(sp);
        }
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(SyncPayload.TYPE, SyncPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ClientSync.apply(payload.data())));
        registrar.playToClient(XpPayload.TYPE, XpPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ClientSync.applyXp(payload)));
    }

    static void markAll(ServerPlayer player) {
        pending(player).all = true;
    }

    static void markXp(ServerPlayer player, Field field) {
        pending(player).xp.add(field);
    }

    private static Pending pending(ServerPlayer player) {
        Pending p = PENDING.get(player.getUUID());
        if (p == null || p.player != player) { // a respawned player is a new object with the same id
            p = new Pending(player);
            PENDING.put(player.getUUID(), p);
        }
        return p;
    }

    private static void flushAll() {
        if (PENDING.isEmpty()) {
            return;
        }
        for (Pending p : List.copyOf(PENDING.values())) {
            flush(p.player);
        }
    }

    /** Sends what is marked for this player now instead of at the end of the tick. */
    public static Sent flush(ServerPlayer player) {
        Pending p = PENDING.remove(player.getUUID());
        if (p == null || p.player != player) {
            return Sent.NONE;
        }
        if (p.all) {
            send(player);
            return Sent.ALL;
        }
        if (player.connection != null) {
            PacketDistributor.sendToPlayer(player, xpPayload(RpgAttachments.get(player), p.xp));
        }
        return Sent.XP;
    }

    public static XpPayload xpPayload(RpgPlayerData data, Set<Field> fields) {
        Map<Field, LevelProgress> out = new EnumMap<>(Field.class);
        for (Field f : fields) {
            out.put(f, new LevelProgress(data.levelOf(f), data.xpOf(f)));
        }
        return new XpPayload(out);
    }

    /** Sends the whole data at once; anything still marked is part of it. */
    public static void send(ServerPlayer player) {
        PENDING.remove(player.getUUID());
        if (player.connection == null) {
            return; // not placed in the world yet (or a test fake); login sync will cover it
        }
        PacketDistributor.sendToPlayer(player, new SyncPayload(RpgAttachments.get(player)));
    }
}
