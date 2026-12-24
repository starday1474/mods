package dev.goddessrpg.compat;

import com.mojang.logging.LogUtils;
import dev.goddessrpg.compat.epicfight.SkillAnimations;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.growth.WeaponFields;
import dev.goddessrpg.rules.InquiryData.StarterItem;
import dev.goddessrpg.rules.InquiryData.Subtype;
import dev.goddessrpg.rules.SkillDef;
import dev.goddessrpg.rules.WeaponTable;
import dev.goddessrpg.skill.MobEffectSkill;
import dev.goddessrpg.skill.SkillRegistry;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

/**
 * Finds ids in our data that point at nothing: animations, effects, items, tags, and weapon types the table does not
 * know. Runs when a server starts and as {@code /goddessrpg check}.
 */
public final class InteropCheck {
    private InteropCheck() {}

    private static final Logger LOG = LogUtils.getLogger();

    /** {@code missingMod}: the id belongs to a mod that is not installed, so it is skipped on purpose. */
    public record Finding(String where, String id, String what, boolean missingMod) {
        @Override
        public String toString() {
            return where + ": " + what + " " + id + (missingMod ? " (mod not installed)" : "");
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> {
            for (Finding f : run()) {
                if (f.missingMod()) {
                    LOG.info("Interop: {}", f);
                } else {
                    LOG.warn("Interop: {}", f);
                }
            }
        });
    }

    public static List<Finding> run() {
        List<Finding> out = new ArrayList<>();
        out.addAll(skills(SkillRegistry.all().values()));
        for (Subtype s : RpgDataLoader.subtypes()) {
            for (StarterItem it : s.starterKit()) {
                if (!itemExists(it.item())) {
                    out.add(finding("subtype " + s.id(), it.item(), "unknown item"));
                }
            }
        }
        out.addAll(weapons(RpgDataLoader.weaponTable()));
        out.addAll(unlistedWeapons());
        return out;
    }

    public static List<Finding> skills(Collection<SkillDef> skills) {
        List<Finding> out = new ArrayList<>();
        for (SkillDef s : skills) {
            String where = "skill " + s.id();
            s.animation().filter(a -> SkillAnimations.resolve(a).isEmpty())
                    .ifPresent(a -> out.add(finding(where, a, "unknown animation")));
            if (s.effect().type().equals(MobEffectSkill.TYPE)) {
                if (MobEffectSkill.resolve(s.effect()).isEmpty()) {
                    out.add(finding(where, s.effect().text("effect").orElse("(none)"), "unknown effect"));
                }
                if (!MobEffectSkill.TARGETS.contains(MobEffectSkill.target(s.effect()))) {
                    out.add(new Finding(where, MobEffectSkill.target(s.effect()), "unknown target", false));
                }
            }
        }
        return out;
    }

    public static List<Finding> weapons(WeaponTable table) {
        List<Finding> out = new ArrayList<>();
        for (Map<String, List<String>> part : List.of(table.fields(), table.groups())) {
            part.values().forEach(entries -> entries.forEach(e -> {
                if (WeaponTable.isItem(e) && !itemExists(e)) {
                    out.add(finding("weapon_fields", e, "unknown item"));
                } else if (WeaponTable.isTag(e) && !tagExists(e.substring(1))) {
                    out.add(finding("weapon_fields", e.substring(1), "unknown or empty tag"));
                }
            }));
        }
        return out;
    }

    /** One finding per Epic Fight weapon type that no list names, with one item as an example. */
    private static List<Finding> unlistedWeapons() {
        Map<String, String> example = new TreeMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            if (WeaponFields.entryFor(stack).isEmpty()) {
                WeaponFields.category(stack)
                        .ifPresent(c -> example.putIfAbsent(c, BuiltInRegistries.ITEM.getKey(item).toString()));
            }
        }
        return example.entrySet().stream()
                .map(e -> new Finding("weapon_fields", e.getKey() + " (" + e.getValue() + ")", "unlisted weapon type", false))
                .toList();
    }

    private static boolean itemExists(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.ITEM.containsKey(rl);
    }

    private static boolean tagExists(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, rl))
                .filter(t -> t.size() > 0).isPresent();
    }

    private static Finding finding(String where, String id, String what) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return new Finding(where, id, what, rl != null && id.contains(":") && !ModList.get().isLoaded(rl.getNamespace()));
    }
}
