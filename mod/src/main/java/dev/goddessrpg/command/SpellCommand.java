package dev.goddessrpg.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.goddessrpg.data.RpgDataLoader;
import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.SpellBook;
import dev.goddessrpg.rules.SpellRecipe;
import dev.goddessrpg.rules.SpellRules;
import dev.goddessrpg.skill.SkillService;
import dev.goddessrpg.skill.SkillService.CastResult;
import dev.goddessrpg.spell.SpellCasting;
import dev.goddessrpg.spell.SpellNames;
import dev.goddessrpg.spell.SpellPayloads;
import dev.goddessrpg.spell.SpellService;
import dev.goddessrpg.spell.SpellService.MakeResult;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Trying spells out before they can be made in the game:
 * {@code /goddessrpg spell info|cast <cast> <form> <elements and traits, separated by spaces>} and {@code spell release};
 * and handling made spells: {@code spell make|delete <recipe>}, {@code spell slot <1-4> <recipe>}, {@code spell list}.
 */
final class SpellCommand {
    private SpellCommand() {}

    static ArgumentBuilder<CommandSourceStack, ?> node() {
        return Commands.literal("spell")
                .then(recipe("info", SpellCommand::info))
                .then(recipe("cast", SpellCommand::cast))
                .then(recipe("make", SpellCommand::make))
                .then(recipe("delete", SpellCommand::delete))
                .then(Commands.literal("slot").then(recipe(
                        Commands.argument("slot", IntegerArgumentType.integer(1, RpgPlayerData.SLOT_COUNT)), SpellCommand::slot)))
                .then(Commands.literal("list").executes(SpellCommand::list))
                .then(Commands.literal("release").executes(c -> {
                    if (!SpellCasting.letGo(c.getSource().getPlayerOrException())) {
                        throw error(Component.translatable("goddessrpg.command.spell.not_casting"));
                    }
                    return 1;
                }));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> recipe(String name, com.mojang.brigadier.Command<CommandSourceStack> run) {
        return recipe(Commands.literal(name), run);
    }

    private static ArgumentBuilder<CommandSourceStack, ?> recipe(ArgumentBuilder<CommandSourceStack, ?> before,
                                                                  com.mojang.brigadier.Command<CommandSourceStack> run) {
        return before
                .then(Commands.argument("cast", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(ids(SpellRecipe.Cast.values()), b))
                        .then(Commands.argument("form", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(ids(SpellRecipe.Form.values()), b))
                                .then(Commands.argument("parts", StringArgumentType.greedyString())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                Stream.concat(ids(SpellRecipe.Element.values()), ids(SpellRecipe.Trait.values())),
                                                b.createOffset(b.getInput().lastIndexOf(' ') + 1)))
                                        .executes(run))));
    }

    private static Stream<String> ids(Enum<?>[] values) {
        return Arrays.stream(values).map(SpellRecipe::id);
    }

    private static SpellRecipe parse(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        JsonArray elements = new JsonArray();
        JsonArray traits = new JsonArray();
        for (String part : StringArgumentType.getString(c, "parts").trim().split("\\s+")) {
            (ids(SpellRecipe.Trait.values()).anyMatch(part::equals) ? traits : elements).add(part);
        }
        JsonObject shape = new JsonObject();
        shape.addProperty("form", StringArgumentType.getString(c, "form"));
        shape.add("elements", elements);
        shape.add("traits", traits);
        JsonObject recipe = new JsonObject();
        recipe.add("shape", shape);
        recipe.addProperty("cast", StringArgumentType.getString(c, "cast"));
        var parsed = SpellRecipe.CODEC.parse(JsonOps.INSTANCE, recipe);
        if (parsed.isError()) {
            throw error(Component.translatable("goddessrpg.command.spell.invalid", parsed.error().orElseThrow().message()));
        }
        return parsed.getOrThrow();
    }

    private static int info(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        SpellRecipe r = parse(c);
        SpellRules.Stats s = SpellRules.evaluate(RpgDataLoader.spellTuning(), RpgDataLoader.hiddenSpells(), r);
        c.getSource().sendSuccess(() -> Component.translatable("goddessrpg.command.spell.info",
                s.hidden().orElse(r.shape().key()), String.format(Locale.ROOT, "%.1f", s.damage()),
                String.format(Locale.ROOT, "%.0f", s.mana()), String.format(Locale.ROOT, "%.2f", s.castSec()),
                String.format(Locale.ROOT, "%.2f", s.cooldownSec()), s.circle()), false);
        return 1;
    }

    private static int cast(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CastResult result = SpellCasting.begin(c.getSource().getPlayerOrException(), parse(c), true);
        if (result != CastResult.OK) {
            throw error(Component.translatable("goddessrpg.cast." + result.name().toLowerCase(Locale.ROOT)));
        }
        return 1;
    }

    /** Unlike a trial cast, this follows the rules: only what the player could make by themselves. */
    private static int make(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpellRecipe r = parse(c);
        MakeResult result = SpellService.make(p, r, "");
        if (result != MakeResult.OK) {
            throw error(SpellPayloads.message(p, r, result));
        }
        c.getSource().sendSuccess(() -> SpellPayloads.message(p, r, result), false);
        return 1;
    }

    private static int delete(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        if (!SpellService.delete(c.getSource().getPlayerOrException(), parse(c).key())) {
            throw error(Component.translatable("goddessrpg.command.spell.not_made"));
        }
        return 1;
    }

    private static int slot(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        if (!SkillService.setSlot(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "slot") - 1,
                Optional.of(parse(c).key()))) {
            throw error(Component.translatable("goddessrpg.command.spell.not_made"));
        }
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var d = RpgAttachments.get(c.getSource().getPlayerOrException());
        c.getSource().sendSuccess(() -> Component.translatable("goddessrpg.command.spell.list", d.spells().saved().size(),
                SpellBook.MAX_SAVED, d.spells().discovered().size(), RpgDataLoader.hiddenSpells().byShape().size()), false);
        d.spells().saved().forEach(s -> c.getSource().sendSuccess(() -> Component.literal(" - " + s.recipe().key() + " ")
                .append(SpellNames.of(d.spells(), RpgDataLoader.hiddenSpells(), s.recipe())), false));
        return d.spells().saved().size();
    }

    private static CommandSyntaxException error(Component message) {
        return new SimpleCommandExceptionType(message).create();
    }
}
