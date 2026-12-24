package dev.goddessrpg.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.rules.AllocationRules.AllocationTuning;
import dev.goddessrpg.rules.GrowthTuning;
import dev.goddessrpg.rules.HiddenSpells;
import dev.goddessrpg.rules.ManaRules.ManaTuning;
import dev.goddessrpg.rules.InquiryData.Subtype;
import dev.goddessrpg.rules.SpellTuning;
import dev.goddessrpg.rules.WeaponTable;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

/**
 * Loads tuning, subtypes and tomes from data packs.
 * <ul>
 * <li>{@code data/goddessrpg/tuning/growth.json}, {@code tuning/mana.json}, {@code tuning/allocation.json},
 * {@code tuning/spells.json}</li>
 * <li>{@code data/goddessrpg/subtypes/<id>.json} ({@code {"class":..,"available":..}}, id = file name)</li>
 * <li>{@code data/goddessrpg/tomes/<id>.json} ({@code {"knowledge":..,"title":..}}, id = file name)</li>
 * <li>{@code data/goddessrpg/weapon_fields/*.json}, merged in name order ({@link WeaponTable})</li>
 * <li>{@code data/goddessrpg/hidden_spells/<id>.json}, id = file name ({@link HiddenSpells})</li>
 * </ul>
 */
public final class RpgDataLoader extends SimplePreparableReloadListener<RpgDataLoader.Snapshot> {
    private static final Logger LOGGER = LogUtils.getLogger();
    public record Snapshot(GrowthTuning tuning, ManaTuning mana, AllocationTuning allocation, List<Subtype> subtypes,
                           Map<String, TomeData> tomes, WeaponTable weapons, SpellTuning spells,
                           HiddenSpells hiddenSpells) {}

    private static volatile Snapshot current = new Snapshot(GrowthTuning.DEFAULT, ManaTuning.DEFAULT,
            AllocationTuning.DEFAULT, List.of(), Map.of(), WeaponTable.EMPTY, SpellTuning.DEFAULT, HiddenSpells.NONE);

    public static GrowthTuning tuning() {
        return current.tuning();
    }

    public static ManaTuning manaTuning() {
        return current.mana();
    }

    public static AllocationTuning allocationTuning() {
        return current.allocation();
    }

    public static WeaponTable weaponTable() {
        return current.weapons();
    }

    public static SpellTuning spellTuning() {
        return current.spells();
    }

    public static HiddenSpells hiddenSpells() {
        return current.hiddenSpells();
    }

    public static List<Subtype> subtypes() {
        return current.subtypes();
    }

    public static Optional<Subtype> subtype(String id) {
        return current.subtypes().stream().filter(s -> s.id().equals(id)).findFirst();
    }

    public static java.util.Set<String> tomeIds() {
        return current.tomes().keySet();
    }

    public static Optional<TomeData> tome(String id) {
        return Optional.ofNullable(current.tomes().get(id));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, path);
    }

    private static Optional<JsonElement> readJson(ResourceManager rm, ResourceLocation file) {
        var res = rm.getResource(file);
        if (res.isEmpty()) {
            return Optional.empty();
        }
        try (Reader r = res.get().openAsReader()) {
            return Optional.of(JsonParser.parseReader(r));
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Failed to read {}", file, e);
            return Optional.empty();
        }
    }

    @Override
    protected Snapshot prepare(ResourceManager rm, ProfilerFiller profiler) {
        GrowthTuning tuning = readJson(rm, id("tuning/growth.json"))
                .flatMap(j -> GrowthTuning.CODEC.parse(JsonOps.INSTANCE, j)
                        .resultOrPartial(err -> LOGGER.error("Bad growth.json: {}", err)))
                .orElse(GrowthTuning.DEFAULT);

        ManaTuning mana = readJson(rm, id("tuning/mana.json"))
                .flatMap(j -> ManaTuning.CODEC.parse(JsonOps.INSTANCE, j)
                        .resultOrPartial(err -> LOGGER.error("Bad mana.json: {}", err)))
                .orElse(ManaTuning.DEFAULT);

        AllocationTuning allocation = readJson(rm, id("tuning/allocation.json"))
                .flatMap(j -> AllocationTuning.CODEC.parse(JsonOps.INSTANCE, j)
                        .resultOrPartial(err -> LOGGER.error("Bad allocation.json: {}", err)))
                .orElse(AllocationTuning.DEFAULT);

        List<Subtype> subtypes = new ArrayList<>();
        rm.listResources("subtypes", l -> l.getNamespace().equals(GoddessRpg.MODID) && l.getPath().endsWith(".json"))
                .forEach((loc, res) -> {
                    String path = loc.getPath();
                    String name = path.substring("subtypes/".length(), path.length() - ".json".length());
                    readJson(rm, loc).ifPresent(j -> {
                        if (j.isJsonObject()) {
                            j.getAsJsonObject().addProperty("id", name);
                            Subtype.CODEC.parse(JsonOps.INSTANCE, j)
                                    .resultOrPartial(err -> LOGGER.error("Bad subtype {}: {}", name, err))
                                    .ifPresent(subtypes::add);
                        }
                    });
                });
        subtypes.sort(java.util.Comparator.comparing(Subtype::id));

        Map<String, TomeData> tomes = new java.util.HashMap<>();
        rm.listResources("tomes", l -> l.getNamespace().equals(GoddessRpg.MODID) && l.getPath().endsWith(".json"))
                .forEach((loc, res) -> {
                    String path = loc.getPath();
                    String name = path.substring("tomes/".length(), path.length() - ".json".length());
                    readJson(rm, loc).flatMap(j -> TomeData.CODEC.parse(JsonOps.INSTANCE, j)
                                    .resultOrPartial(err -> LOGGER.error("Bad tome {}: {}", name, err)))
                            .ifPresent(t -> tomes.put(name, t));
                });
        WeaponTable weapons = WeaponTable.EMPTY;
        // listResources is sorted by path, so files merge in name order
        for (ResourceLocation loc : rm.listResources("weapon_fields",
                l -> l.getNamespace().equals(GoddessRpg.MODID) && l.getPath().endsWith(".json")).keySet()) {
            weapons = weapons.merge(readJson(rm, loc).flatMap(j -> WeaponTable.CODEC.parse(JsonOps.INSTANCE, j)
                    .resultOrPartial(err -> LOGGER.error("Bad {}: {}", loc, err))).orElse(WeaponTable.EMPTY));
        }
        weapons.errors().forEach(err -> LOGGER.error("weapon_fields: {}", err));

        SpellTuning spells = readJson(rm, id("tuning/spells.json"))
                .flatMap(j -> SpellTuning.CODEC.parse(JsonOps.INSTANCE, j)
                        .resultOrPartial(err -> LOGGER.error("Bad spells.json: {}", err)))
                .orElse(SpellTuning.DEFAULT);
        Map<String, JsonElement> hidden = new java.util.HashMap<>();
        rm.listResources("hidden_spells", l -> l.getNamespace().equals(GoddessRpg.MODID) && l.getPath().endsWith(".json"))
                .forEach((loc, res) -> {
                    String path = loc.getPath();
                    String name = path.substring("hidden_spells/".length(), path.length() - ".json".length());
                    readJson(rm, loc).ifPresent(j -> hidden.put(name, j));
                });
        return new Snapshot(tuning, mana, allocation, List.copyOf(subtypes), Map.copyOf(tomes), weapons, spells,
                HiddenSpells.parse(hidden, err -> LOGGER.error("hidden_spells: {}", err)));
    }

    @Override
    protected void apply(Snapshot snapshot, ResourceManager rm, ProfilerFiller profiler) {
        current = snapshot;
    }
}
