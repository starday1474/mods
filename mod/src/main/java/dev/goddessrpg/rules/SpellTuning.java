package dev.goddessrpg.rules;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.goddessrpg.rules.SpellRecipe.Cast;
import dev.goddessrpg.rules.SpellRecipe.Element;
import dev.goddessrpg.rules.SpellRecipe.Form;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import dev.goddessrpg.rules.SpellRecipe.Trait;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Numbers behind {@link SpellRules}, from {@code data/goddessrpg/tuning/spells.json}. */
public record SpellTuning(
        Map<Form, FormStats> forms,
        Map<Element, ElementStats> elements,
        Map<Trait, TraitStats> traits,
        Map<Cast, CastStats> casts,
        CostMult secondElement,
        List<Synergy> synergies,
        Balance balance,
        HiddenBonus hidden,
        CircleTuning circle,
        FieldTiming field,
        Status status,
        TraitEffects traitEffects,
        double damagePerLevel,
        Casting casting) {

    /**
     * {@code targets}: foes one cast is expected to hit; {@code pierceTargets}: how many more with pierce;
     * {@code accuracy}: share of casts expected to hit. These three only judge balance, they do not change the spell.
     * {@code speed}: blocks per tick; {@code width}: how far beside the path it still hits; {@code radius}: burst or area.
     */
    public record FormStats(double damage, double targets, double pierceTargets, double accuracy, double mana,
                            double castSec, double cooldownSec, double speed, double range, double width,
                            double radius) {
        static final Codec<FormStats> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("damage").forGetter(FormStats::damage),
                Codec.DOUBLE.fieldOf("targets").forGetter(FormStats::targets),
                Codec.DOUBLE.fieldOf("pierce_targets").forGetter(FormStats::pierceTargets),
                Codec.DOUBLE.fieldOf("accuracy").forGetter(FormStats::accuracy),
                Codec.DOUBLE.fieldOf("mana").forGetter(FormStats::mana),
                Codec.DOUBLE.fieldOf("cast_sec").forGetter(FormStats::castSec),
                Codec.DOUBLE.fieldOf("cooldown_sec").forGetter(FormStats::cooldownSec),
                Codec.doubleRange(0, 3.5).optionalFieldOf("speed", 0.0).forGetter(FormStats::speed),
                Codec.doubleRange(1, 128).fieldOf("range").forGetter(FormStats::range),
                Codec.DOUBLE.optionalFieldOf("width", 0.0).forGetter(FormStats::width),
                Codec.doubleRange(0, 16).optionalFieldOf("radius", 0.0).forGetter(FormStats::radius)
        ).apply(i, FormStats::new));
    }

    /** {@code statusWorth}: what the burn, slow or stun is worth, as a share of the damage (balance only). */
    public record ElementStats(double damage, double statusWorth) {
        static final Codec<ElementStats> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("damage").forGetter(ElementStats::damage),
                Codec.DOUBLE.fieldOf("status_worth").forGetter(ElementStats::statusWorth)
        ).apply(i, ElementStats::new));
    }

    public record CostMult(double mana, double cast, double cooldown) {
        static final Codec<CostMult> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("mana").forGetter(CostMult::mana),
                Codec.DOUBLE.fieldOf("cast").forGetter(CostMult::cast),
                Codec.DOUBLE.fieldOf("cooldown").forGetter(CostMult::cooldown)
        ).apply(i, CostMult::new));
    }

    /**
     * {@code accuracy}: raises the form's accuracy to this (0 = leaves it); {@code extra}: further damage
     * per foe hit that blasts and jumps are expected to do, as a share (both judge balance only); {@code arcs}, {@code
     * arcDamage}: how often a chain jumps on and the share of the damage each jump does.
     */
    public record TraitStats(double damage, double accuracy, double extra, int arcs, double arcDamage, CostMult cost) {
        static final Codec<TraitStats> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("damage").forGetter(TraitStats::damage),
                Codec.DOUBLE.optionalFieldOf("accuracy", 0.0).forGetter(TraitStats::accuracy),
                Codec.DOUBLE.optionalFieldOf("extra", 0.0).forGetter(TraitStats::extra),
                Codec.INT.optionalFieldOf("arcs", 0).forGetter(TraitStats::arcs),
                Codec.DOUBLE.optionalFieldOf("arc_damage", 0.0).forGetter(TraitStats::arcDamage),
                MapCodec.assumeMapUnsafe(CostMult.CODEC).forGetter(TraitStats::cost)
        ).apply(i, TraitStats::new));
    }

    public record CastStats(double damage, CostMult cost) {
        static final Codec<CastStats> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("damage").forGetter(CastStats::damage),
                MapCodec.assumeMapUnsafe(CostMult.CODEC).forGetter(CastStats::cost)
        ).apply(i, CastStats::new));
    }

    /** Extra damage for a shape that has all the named parts (form, element or trait ids). */
    public record Synergy(List<String> needs, double damage) {
        private static final Set<String> PARTS = Stream.<Enum<?>[]>of(Form.values(), Element.values(), Trait.values())
                .flatMap(Stream::of).map(SpellRecipe::id).collect(Collectors.toUnmodifiableSet());

        static final Codec<Synergy> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.validate(s -> PARTS.contains(s) ? DataResult.success(s)
                        : DataResult.error(() -> "Unknown spell part: " + s)).listOf().fieldOf("needs").forGetter(Synergy::needs),
                Codec.DOUBLE.fieldOf("damage").forGetter(Synergy::damage)
        ).apply(i, Synergy::new));

        public boolean matches(Shape s) {
            return needs.stream().allMatch(n -> SpellRecipe.id(s.form()).equals(n)
                    || s.elements().stream().anyMatch(e -> SpellRecipe.id(e).equals(n))
                    || s.traits().stream().anyMatch(t -> SpellRecipe.id(t).equals(n)));
        }
    }

    /**
     * {@code manaPerSec}: how much mana one second of casting or waiting counts as; {@code fairWorth}: worth per cost of
     * an ordinary spell (strength 1); ordinary spells above {@code limit} pay more; from {@code hiddenFrom} up a shape is
     * a candidate for a hidden spell.
     */
    public record Balance(double manaPerSec, double fairWorth, double limit, double hiddenFrom) {
        static final Codec<Balance> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("mana_per_sec").forGetter(Balance::manaPerSec),
                Codec.DOUBLE.fieldOf("fair_worth").forGetter(Balance::fairWorth),
                Codec.DOUBLE.fieldOf("limit").forGetter(Balance::limit),
                Codec.DOUBLE.fieldOf("hidden_from").forGetter(Balance::hiddenFrom)
        ).apply(i, Balance::new));
    }

    public record HiddenBonus(double damage, double mana, double cooldown) {
        static final Codec<HiddenBonus> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("damage").forGetter(HiddenBonus::damage),
                Codec.DOUBLE.fieldOf("mana").forGetter(HiddenBonus::mana),
                Codec.DOUBLE.fieldOf("cooldown").forGetter(HiddenBonus::cooldown)
        ).apply(i, HiddenBonus::new));
    }

    /** {@code traitsAt}: circle that opens the first, second... trait. */
    public record CircleTuning(int levelsPerCircle, int max, List<Integer> traitsAt, int secondElementAt) {
        static final Codec<CircleTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 1000).fieldOf("levels_per_circle").forGetter(CircleTuning::levelsPerCircle),
                Codec.INT.fieldOf("max").forGetter(CircleTuning::max),
                Codec.INT.listOf(SpellRecipe.MAX_TRAITS, SpellRecipe.MAX_TRAITS).fieldOf("traits_at")
                        .forGetter(CircleTuning::traitsAt),
                Codec.INT.fieldOf("second_element_at").forGetter(CircleTuning::secondElementAt)
        ).apply(i, CircleTuning::new));
    }

    /** An area waits {@code delaySec}, then hits {@code pulses} times; together they do the spell's damage once. */
    public record FieldTiming(double delaySec, int pulses, double everySec) {
        static final Codec<FieldTiming> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 60).fieldOf("delay_sec").forGetter(FieldTiming::delaySec),
                Codec.intRange(1, 100).fieldOf("pulses").forGetter(FieldTiming::pulses),
                Codec.doubleRange(0.05, 60).fieldOf("every_sec").forGetter(FieldTiming::everySec)
        ).apply(i, FieldTiming::new));

        public int delayTicks() {
            return (int) Math.round(delaySec * 20);
        }

        public int everyTicks() {
            return Math.max(1, (int) Math.round(everySec * 20));
        }

        public int totalTicks() {
            return delayTicks() + everyTicks() * (pulses - 1);
        }
    }

    /** Fire burns, ice slows, lightning stuns; a stunned foe cannot be stunned again for {@code stunImmuneSec}. */
    public record Status(double burnSec, double slowSec, int slowLevel, double stunSec, double stunImmuneSec) {
        static final Codec<Status> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("burn_sec").forGetter(Status::burnSec),
                Codec.DOUBLE.fieldOf("slow_sec").forGetter(Status::slowSec),
                Codec.intRange(1, 10).fieldOf("slow_level").forGetter(Status::slowLevel),
                Codec.DOUBLE.fieldOf("stun_sec").forGetter(Status::stunSec),
                Codec.DOUBLE.fieldOf("stun_immune_sec").forGetter(Status::stunImmuneSec)
        ).apply(i, Status::new));
    }

    /**
     * What the traits do in the world ({@link TraitStats} only says what they cost and are worth).
     *
     * <p>{@code pierceFoes}: foes a flying spell goes on through; {@code armorIgnored}: share of armour a piercing area
     * ignores; {@code homingRange}, {@code homingTurnDeg}: how far a flight notices foes and how much it turns per tick;
     * {@code homingDrift}: blocks per tick an area follows; {@code blastDamage}: share of the spell's damage to everyone
     * in the blast; {@code arcRange}: how far one jump of a chain reaches.
     */
    public record TraitEffects(int pierceFoes, double armorIgnored, double homingRange, double homingTurnDeg,
                               double homingDrift, double blastDamage, double blastRadius, double arcRange) {
        static final Codec<TraitEffects> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 100).fieldOf("pierce_foes").forGetter(TraitEffects::pierceFoes),
                Codec.doubleRange(0, 1).fieldOf("armor_ignored").forGetter(TraitEffects::armorIgnored),
                Codec.doubleRange(0, 32).fieldOf("homing_range").forGetter(TraitEffects::homingRange),
                Codec.doubleRange(0, 180).fieldOf("homing_turn_deg").forGetter(TraitEffects::homingTurnDeg),
                Codec.doubleRange(0, 1).fieldOf("homing_drift").forGetter(TraitEffects::homingDrift),
                Codec.doubleRange(0, 10).fieldOf("blast_damage").forGetter(TraitEffects::blastDamage),
                Codec.doubleRange(0, 16).fieldOf("blast_radius").forGetter(TraitEffects::blastRadius),
                Codec.doubleRange(0, 32).fieldOf("arc_range").forGetter(TraitEffects::arcRange)
        ).apply(i, TraitEffects::new));

        public TraitEffects boosted(HiddenSpells.Boost b) {
            return new TraitEffects(pierceFoes + b.pierceFoes(), armorIgnored, homingRange, homingTurnDeg, homingDrift,
                    blastDamage, blastRadius + b.blastRadius(), arcRange + b.arcRange());
        }
    }

    /**
     * {@code interruptDamageShare}: a hit of this share of max health breaks the cast; {@code moveSpeed}: walking speed
     * while preparing; {@code minCharge}: share of the full charge needed to fire at all; {@code maxHoldSec}: how long a
     * full charge can be held before it fires by itself.
     */
    public record Casting(double interruptDamageShare, double moveSpeed, double minCharge, double maxHoldSec) {
        static final Codec<Casting> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("interrupt_damage_share").forGetter(Casting::interruptDamageShare),
                Codec.doubleRange(0, 1).fieldOf("move_speed").forGetter(Casting::moveSpeed),
                Codec.doubleRange(0, 1).fieldOf("min_charge").forGetter(Casting::minCharge),
                Codec.doubleRange(0, 60).fieldOf("max_hold_sec").forGetter(Casting::maxHoldSec)
        ).apply(i, Casting::new));
    }

    /** Every enum value must be there, so evaluating a valid recipe can never miss a number. */
    private static <E extends Enum<E>, V> Codec<Map<E, V>> table(Class<E> type, Codec<V> value) {
        return Codec.unboundedMap(SpellRecipe.codec(type), value).validate(m -> {
            for (E e : type.getEnumConstants()) {
                if (!m.containsKey(e)) {
                    return DataResult.error(() -> "Missing " + SpellRecipe.id(e));
                }
            }
            return DataResult.success(m);
        });
    }

    public static final Codec<SpellTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            table(Form.class, FormStats.CODEC).fieldOf("forms").forGetter(SpellTuning::forms),
            table(Element.class, ElementStats.CODEC).fieldOf("elements").forGetter(SpellTuning::elements),
            table(Trait.class, TraitStats.CODEC).fieldOf("traits").forGetter(SpellTuning::traits),
            table(Cast.class, CastStats.CODEC).fieldOf("casts").forGetter(SpellTuning::casts),
            CostMult.CODEC.fieldOf("second_element").forGetter(SpellTuning::secondElement),
            Synergy.CODEC.listOf().fieldOf("synergies").forGetter(SpellTuning::synergies),
            Balance.CODEC.fieldOf("balance").forGetter(SpellTuning::balance),
            HiddenBonus.CODEC.fieldOf("hidden").forGetter(SpellTuning::hidden),
            CircleTuning.CODEC.fieldOf("circle").forGetter(SpellTuning::circle),
            FieldTiming.CODEC.fieldOf("field").forGetter(SpellTuning::field),
            Status.CODEC.fieldOf("status").forGetter(SpellTuning::status),
            TraitEffects.CODEC.fieldOf("trait_effects").forGetter(SpellTuning::traitEffects),
            Codec.DOUBLE.fieldOf("damage_per_level").forGetter(SpellTuning::damagePerLevel),
            Casting.CODEC.fieldOf("casting").forGetter(SpellTuning::casting)
    ).apply(i, SpellTuning::new));

    /** The file shipped in the mod; used until data packs load and when a data pack's own file is broken. */
    public static final SpellTuning DEFAULT = shipped();

    private static SpellTuning shipped() {
        try (var in = new InputStreamReader(
                SpellTuning.class.getResourceAsStream("/data/goddessrpg/tuning/spells.json"), StandardCharsets.UTF_8)) {
            return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(in)).getOrThrow();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
