package dev.goddessrpg.compat.epicfight;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.item.GreatbowItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Starts the piercing shot's light on every client that sees the archer. One small message for the charge and one for
 * the release; the clients draw the particles themselves, so the effect costs the server nothing per particle.
 *
 * @param bow {@link GreatbowItem#typeIndex()}, or -1 for the practice bow
 * @param chargeTicks length of the charge, 0 for the release
 */
public record PierceShot(int entity, int bow, int chargeTicks, float pitch, float yaw) implements CustomPacketPayload {
    static final Type<PierceShot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "pierce_shot"));
    static final StreamCodec<RegistryFriendlyByteBuf, PierceShot> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PierceShot::entity, ByteBufCodecs.VAR_INT, PierceShot::bow,
            ByteBufCodecs.VAR_INT, PierceShot::chargeTicks,
            ByteBufCodecs.FLOAT, PierceShot::pitch, ByteBufCodecs.FLOAT, PierceShot::yaw, PierceShot::new);

    @Override
    public Type<PierceShot> type() {
        return TYPE;
    }

    public Vec3 direction() {
        return Vec3.directionFromRotation(pitch, yaw);
    }

    static void charge(ServerPlayer player, int ticks) {
        send(player, ticks);
    }

    static void release(ServerPlayer player) {
        send(player, 0);
    }

    private static void send(ServerPlayer player, int ticks) {
        if (player.connection == null) return;
        int bow = player.getOffhandItem().getItem() instanceof GreatbowItem item ? item.typeIndex() : -1;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new PierceShot(player.getId(), bow, ticks, player.getXRot(), player.getYRot()));
    }
}
