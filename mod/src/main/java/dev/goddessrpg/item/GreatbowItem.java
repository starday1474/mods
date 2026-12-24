package dev.goddessrpg.item;

import dev.goddessrpg.GoddessRpg;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public final class GreatbowItem extends Item {
    public enum Grade {
        COMMON(ChatFormatting.GRAY), FINE(ChatFormatting.GREEN), RARE(ChatFormatting.AQUA),
        HEROIC(ChatFormatting.LIGHT_PURPLE), LEGENDARY(ChatFormatting.GOLD);

        final ChatFormatting color;

        Grade(ChatFormatting color) {
            this.color = color;
        }
    }

    private record Bonus(Holder<Attribute> attribute, double amount) {}
    private record Power(Holder<MobEffect> effect, int seconds, int level) {
        void apply(LivingEntity target) {
            target.addEffect(new MobEffectInstance(effect, 20 * seconds, level - 1));
        }
    }

    public enum Type {
        ASH(Grade.COMMON, ParticleTypes.CRIT, null, null, null),
        IRON(Grade.COMMON, ParticleTypes.ENCHANTED_HIT, null, null, null),
        REED(Grade.FINE, ParticleTypes.HAPPY_VILLAGER, new Bonus(Attributes.MOVEMENT_SPEED, 0.008), null, null),
        EMBER(Grade.FINE, ParticleTypes.FLAME, null, new Power(MobEffects.WEAKNESS, 4, 1), null),
        TIDE(Grade.FINE, ParticleTypes.SPLASH, null, null, new Power(MobEffects.WATER_BREATHING, 16, 1)),
        FROST(Grade.RARE, ParticleTypes.SNOWFLAKE, new Bonus(Attributes.ARMOR, 2),
                new Power(MobEffects.MOVEMENT_SLOWDOWN, 3, 2), null),
        THORN(Grade.RARE, ParticleTypes.CHERRY_LEAVES, null,
                new Power(MobEffects.POISON, 3, 1), new Power(MobEffects.REGENERATION, 6, 1)),
        VOLT(Grade.RARE, ParticleTypes.ELECTRIC_SPARK, new Bonus(Attributes.STEP_HEIGHT, 0.5),
                null, new Power(MobEffects.MOVEMENT_SPEED, 6, 2)),
        MOTH(Grade.HEROIC, ParticleTypes.ENCHANT, new Bonus(Attributes.SAFE_FALL_DISTANCE, 5),
                null, new Power(MobEffects.SLOW_FALLING, 12, 1)),
        SUN(Grade.HEROIC, ParticleTypes.WAX_ON, null, new Power(MobEffects.GLOWING, 8, 1),
                new Power(MobEffects.FIRE_RESISTANCE, 15, 1)),
        REEF(Grade.HEROIC, ParticleTypes.HEART, new Bonus(Attributes.KNOCKBACK_RESISTANCE, 0.25),
                null, new Power(MobEffects.REGENERATION, 6, 2)),
        ECLIPSE(Grade.LEGENDARY, ParticleTypes.DRAGON_BREATH, new Bonus(Attributes.ARMOR_TOUGHNESS, 3),
                new Power(MobEffects.WITHER, 3, 1), new Power(MobEffects.DAMAGE_BOOST, 8, 1)),
        AURORA(Grade.LEGENDARY, ParticleTypes.GLOW, new Bonus(Attributes.MAX_HEALTH, 4),
                new Power(MobEffects.WEAKNESS, 5, 2), new Power(MobEffects.DAMAGE_RESISTANCE, 8, 1));

        final Grade grade;
        final SimpleParticleType particle;
        final Bonus held;
        final Power shot;
        final Power skill;

        Type(Grade grade, SimpleParticleType particle, Bonus held, Power shot, Power skill) {
            this.grade = grade;
            this.particle = particle;
            this.held = held;
            this.shot = shot;
            this.skill = skill;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT) + "_bow";
        }

        private Properties properties() {
            var properties = new Properties().stacksTo(1);
            if (held == null) return properties;
            var modifier = new AttributeModifier(ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "greatbow"),
                    held.amount(), AttributeModifier.Operation.ADD_VALUE);
            return properties.attributes(ItemAttributeModifiers.builder()
                    .add(held.attribute(), modifier, EquipmentSlotGroup.OFFHAND).build());
        }
    }

    private final Type type;

    public GreatbowItem(Type type) {
        super(type.properties());
        this.type = type;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".grade").withStyle(type.grade.color));
        if (type.shot != null) lines.add(Component.translatable(getDescriptionId() + ".shot").withStyle(ChatFormatting.AQUA));
        if (type.skill != null) lines.add(Component.translatable(getDescriptionId() + ".skill").withStyle(ChatFormatting.GOLD));
    }

    public SimpleParticleType particle() { return type.particle; }
    /** Index into the per-bow effect colours. */
    public int typeIndex() { return type.ordinal(); }
    public boolean hasSkill() { return type.skill != null; }

    public void onArrowHit(LivingEntity target) {
        if (type.shot != null) type.shot.apply(target);
    }

    public void activate(ServerPlayer player) {
        if (type.skill == null || player.getCooldowns().isOnCooldown(this)) return;
        for (var item : RpgItems.GREATBOWS) {
            if (item.get().type.skill != null) player.getCooldowns().addCooldown(item.get(), 400);
        }
        type.skill.apply(player);
        if (type.grade == Grade.HEROIC || type.grade == Grade.LEGENDARY) {
            for (var ally : player.serverLevel().players()) {
                if (ally != player && ally.isAlive() && !ally.isSpectator() && player.isAlliedTo(ally)
                        && player.distanceToSqr(ally) <= 64 && player.hasLineOfSight(ally)) {
                    type.skill.apply(ally);
                }
            }
        }
        player.serverLevel().sendParticles(type.particle, player.getX(), player.getY() + 1, player.getZ(),
                22, .6, .5, .6, .04);
        player.displayClientMessage(Component.translatable(getDescriptionId() + ".skill"), true);
    }
}
