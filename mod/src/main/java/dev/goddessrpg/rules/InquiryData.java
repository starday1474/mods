package dev.goddessrpg.rules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/** Subtype data (the class keeps its pre-0.3 name; the goddess inquiry questions it once held are gone). */
public final class InquiryData {
    private InquiryData() {}

    /** One item given when a character of this subtype is made. {@code item} is an item id, resolved when it is given. */
    public record StarterItem(String item, int count, boolean offhand) {
        public static final Codec<StarterItem> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("item").forGetter(StarterItem::item),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(StarterItem::count),
                Codec.BOOL.optionalFieldOf("offhand", false).forGetter(StarterItem::offhand)
        ).apply(i, StarterItem::new));
    }

    public record Subtype(String id, RpgClass rpgClass, boolean available, String weapon, String icon, int order,
                          boolean hidden, List<StarterItem> starterKit) {
        public static final Codec<Subtype> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Subtype::id),
                RpgClass.CODEC.fieldOf("class").forGetter(Subtype::rpgClass),
                Codec.BOOL.optionalFieldOf("available", true).forGetter(Subtype::available),
                Codec.STRING.optionalFieldOf("weapon", "").forGetter(Subtype::weapon),
                Codec.STRING.optionalFieldOf("icon", "minecraft:barrier").forGetter(Subtype::icon),
                Codec.INT.optionalFieldOf("order", 99).forGetter(Subtype::order),
                Codec.BOOL.optionalFieldOf("hidden", false).forGetter(Subtype::hidden),
                StarterItem.CODEC.listOf().optionalFieldOf("starter_kit", List.of()).forGetter(Subtype::starterKit)
        ).apply(i, Subtype::new));

        public Subtype(String id, RpgClass rpgClass, boolean available) {
            this(id, rpgClass, available, "", "minecraft:barrier", 99, false, List.of());
        }
    }
}
