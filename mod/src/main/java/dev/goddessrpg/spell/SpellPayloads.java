package dev.goddessrpg.spell;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.rules.HiddenSpells;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellTuning;
import dev.goddessrpg.spell.SpellService.MakeResult;
import dev.goddessrpg.spell.client.ClientSpells;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Making and deleting spells, letting go of a charge, and the numbers a client needs to show spells. */
public final class SpellPayloads {
    private SpellPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String id) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, id));
    }

    /** Client -> server: save the spell with this key ({@link SpellRecipe#key()}), or rename it. */
    public record MakePayload(String key, String name) implements CustomPacketPayload {
        public static final Type<MakePayload> TYPE = SpellPayloads.type("spell_make");
        public static final StreamCodec<ByteBuf, MakePayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(128), MakePayload::key, ByteBufCodecs.stringUtf8(128), MakePayload::name,
                MakePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client -> server: delete a made spell. */
    public record DeletePayload(String key) implements CustomPacketPayload {
        public static final Type<DeletePayload> TYPE = SpellPayloads.type("spell_delete");
        public static final StreamCodec<ByteBuf, DeletePayload> STREAM_CODEC =
                ByteBufCodecs.stringUtf8(128).map(DeletePayload::new, DeletePayload::key);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client -> server: the key of a charged spell was let go. */
    public record LetGoPayload() implements CustomPacketPayload {
        public static final Type<LetGoPayload> TYPE = SpellPayloads.type("spell_let_go");
        public static final StreamCodec<ByteBuf, LetGoPayload> STREAM_CODEC = StreamCodec.unit(new LetGoPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server -> client on login and after /reload; lets the client work out any recipe by itself. */
    public record SpellRefPayload(SpellTuning tuning, HiddenSpells hidden) implements CustomPacketPayload {
        public static final Type<SpellRefPayload> TYPE = SpellPayloads.type("spell_ref");
        public static final StreamCodec<RegistryFriendlyByteBuf, SpellRefPayload> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(RecordCodecBuilder.create(i -> i.group(
                        SpellTuning.CODEC.fieldOf("tuning").forGetter(SpellRefPayload::tuning),
                        HiddenSpells.CODEC.fieldOf("hidden").forGetter(SpellRefPayload::hidden)
                ).apply(i, SpellRefPayload::new)));

        public static SpellRefPayload fromServer() {
            return new SpellRefPayload(RpgDataLoader.spellTuning(), RpgDataLoader.hiddenSpells());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("1");
            registrar.playToServer(MakePayload.TYPE, MakePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    onMake(sp, p);
                }
            }));
            registrar.playToServer(DeletePayload.TYPE, DeletePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    SpellService.delete(sp, p.key());
                }
            }));
            registrar.playToServer(LetGoPayload.TYPE, LetGoPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    SpellCasting.letGo(sp);
                }
            }));
            registrar.playToClient(SpellRefPayload.TYPE, SpellRefPayload.STREAM_CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> ClientSpells.apply(p.tuning(), p.hidden())));
        });
    }

    /** Tells the player why when the spell cannot be made. */
    public static MakeResult onMake(ServerPlayer player, MakePayload p) {
        Optional<SpellRecipe> recipe = SpellRecipe.parse(p.key());
        if (recipe.isEmpty()) {
            return MakeResult.WRONG_CLASS; // only a forged packet
        }
        MakeResult r = SpellService.make(player, recipe.get(), p.name());
        if (player.connection != null) {
            player.displayClientMessage(message(player, recipe.get(), r), true);
        }
        return r;
    }

    public static Component message(ServerPlayer player, SpellRecipe recipe, MakeResult r) {
        return Component.translatable("goddessrpg.spell.make." + r.name().toLowerCase(Locale.ROOT),
                SpellNames.of(dev.goddessrpg.player.RpgAttachments.get(player).spells(), RpgDataLoader.hiddenSpells(), recipe));
    }
}
