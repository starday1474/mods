package dev.goddessrpg.growth;

import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.rules.Field;
import dev.goddessrpg.rules.WeaponTable;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/** Looks weapons up in the {@link WeaponTable}. Server thread only. */
public final class WeaponFields {
    private WeaponFields() {}

    /**
     * What item and tag entries say per item, so a hit does not test every tag again. The category is not kept: Epic
     * Fight may give two stacks of one item different ones.
     */
    private static final Map<Item, Optional<String>> BY_ITEM = new IdentityHashMap<>();
    private static WeaponTable cachedFor = WeaponTable.EMPTY;

    public static void register() {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> {
            if (e.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
                cachedFor = WeaponTable.EMPTY;
            }
        });
    }

    /** The proficiency field a hit with this stack trains. */
    public static Optional<Field> fieldOf(ItemStack stack) {
        return entryFor(stack).flatMap(WeaponTable::toField);
    }

    /** The table's field name for the stack; empty when its weapon type is in no list. */
    public static Optional<String> entryFor(ItemStack stack) {
        WeaponTable table = RpgDataLoader.weaponTable();
        if (cachedFor != table) {
            BY_ITEM.clear();
            cachedFor = table;
        }
        Optional<String> own = BY_ITEM.computeIfAbsent(stack.getItem(),
                i -> table.byItem(itemId(stack), hasTag(stack)));
        return own.isPresent() ? own : category(stack).flatMap(table::byCategory);
    }

    public static boolean inGroup(ItemStack stack, String group) {
        return RpgDataLoader.weaponTable().inGroup(group, itemId(stack), category(stack).orElse(""), hasTag(stack));
    }

    /** Epic Fight's weapon category name; bare hands and items it does not know are {@code FIST}. */
    public static Optional<String> category(ItemStack stack) {
        var cap = EpicFightCapabilities.getItemStackCapability(stack);
        return cap == null || cap.getWeaponCategory() == null ? Optional.empty()
                : Optional.of(cap.getWeaponCategory().toString());
    }

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static Predicate<String> hasTag(ItemStack stack) {
        return id -> {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            return rl != null && stack.is(TagKey.create(Registries.ITEM, rl));
        };
    }
}
