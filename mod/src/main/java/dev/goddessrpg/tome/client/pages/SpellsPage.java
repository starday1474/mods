package dev.goddessrpg.tome.client.pages;

import dev.goddessrpg.player.RpgAttachments;
import dev.goddessrpg.player.RpgPlayerData;
import dev.goddessrpg.rules.SpellBook;
import dev.goddessrpg.rules.SpellBook.Saved;
import dev.goddessrpg.rules.SpellRecipe.Shape;
import dev.goddessrpg.rules.SpellRules;
import dev.goddessrpg.spell.SpellCasting;
import dev.goddessrpg.spell.SpellNames;
import dev.goddessrpg.spell.SpellPayloads.DeletePayload;
import dev.goddessrpg.spell.client.ClientSpells;
import dev.goddessrpg.tome.client.SlotPicker;
import dev.goddessrpg.tome.client.TomePage;
import dev.goddessrpg.tome.client.TomeScreen;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Page 5, only for those who make spells: their own spells (click to slot) and the hidden ones, found or as ???. */
public class SpellsPage implements TomePage {
    private static final int LIST_Y = 30;
    private static final int ROW = 10;

    private final SlotPicker picker = new SlotPicker();

    public static boolean shownTo(RpgPlayerData d) {
        return d.inquiryDone() && d.subtype().equals(Optional.of(SpellCasting.CASTER_SUBTYPE));
    }

    @Override
    public void reset() {
        picker.close();
    }

    private static List<Map.Entry<Shape, String>> hidden() {
        return ClientSpells.hidden().byShape().entrySet().stream()
                .sorted(Comparator.<Map.Entry<Shape, String>>comparingInt(
                                e -> SpellRules.requiredCircle(ClientSpells.tuning(), e.getKey()))
                        .thenComparing(Map.Entry::getValue)).toList();
    }

    private static int row(double mx, double my, int x, int top, int rows) {
        int i = (int) Math.floor((my - top) / ROW);
        return mx >= x && mx < x + TomeScreen.SIDE_W && i >= 0 && i < rows ? i : -1;
    }

    @Override
    public void render(TomeScreen s, GuiGraphics g, int l, int t, int mx, int my) {
        RpgPlayerData d = RpgAttachments.get(Minecraft.getInstance().player);
        int lx = l + TomeScreen.LEFT_X;
        int rx = l + TomeScreen.RIGHT_X;
        int top = t + LIST_Y;
        List<Saved> made = d.spells().saved();
        s.heading(g, Component.translatable("goddessrpg.tome.page.spells", made.size(), SpellBook.MAX_SAVED), lx,
                t + TomeScreen.TEXT_TOP);
        if (made.isEmpty()) {
            s.paragraph(g, Component.translatable("goddessrpg.tome.spells.none"), lx, top, TomeScreen.SIDE_W, TomeScreen.INK_DIM);
        }
        for (int i = 0; i < made.size(); i++) {
            String name = SpellNames.of(d.spells(), ClientSpells.hidden(), made.get(i).recipe()).getString();
            s.text(g, Component.literal(s.font().plainSubstrByWidth(name, TomeScreen.SIDE_W - 10)), lx, top + i * ROW, TomeScreen.INK);
            int slot = d.slots().indexOf(Optional.of(made.get(i).recipe().key()));
            if (slot >= 0) {
                s.text(g, Component.literal(Integer.toString(slot + 1)), lx + TomeScreen.SIDE_W - 6, top + i * ROW, TomeScreen.INK_HEAD);
            }
        }

        List<Map.Entry<Shape, String>> hidden = hidden();
        long found = hidden.stream().filter(e -> d.spells().discovered().contains(e.getValue())).count();
        s.heading(g, Component.translatable("goddessrpg.tome.spells.hidden", found, hidden.size()), rx, t + TomeScreen.TEXT_TOP);
        for (int i = 0; i < hidden.size(); i++) {
            boolean known = d.spells().discovered().contains(hidden.get(i).getValue());
            s.text(g, known ? SpellNames.hidden(hidden.get(i).getValue()) : Component.translatable("goddessrpg.tome.unknown_skill"),
                    rx, top + i * ROW, known ? TomeScreen.INK_GOOD : TomeScreen.INK_DIM);
        }

        if (picker.isOpen()) {
            picker.render(s, g, mx, my);
            return;
        }
        int at = row(mx, my, lx, top, made.size());
        if (at >= 0) {
            g.renderComponentTooltip(s.font(), spellTip(d, made.get(at)), mx, my);
        }
        at = row(mx, my, rx, top, hidden.size());
        if (at >= 0) {
            List<Component> tip = hiddenTip(d, hidden.get(at).getKey(), hidden.get(at).getValue());
            g.renderTooltip(s.font(), tip.stream().flatMap(c -> s.font().split(c, 170).stream()).toList(), mx, my);
        }
    }

    private static List<Component> spellTip(RpgPlayerData d, Saved saved) {
        List<Component> tip = new ArrayList<>();
        var recipe = saved.recipe();
        tip.add(SpellNames.of(d.spells(), ClientSpells.hidden(), recipe).copy().withStyle(ChatFormatting.YELLOW));
        tip.add(SpellNames.parts(recipe.shape()).copy().append(" · ").append(SpellNames.part(recipe.cast()))
                .withStyle(ChatFormatting.GRAY));
        tip.add(ClientSpells.stats(d, recipe).map(x -> Component.translatable("goddessrpg.tome.spells.stats", fmt(x.damage()),
                        fmt(x.mana()), fmt(x.castSec()), fmt(x.cooldownSec())))
                .orElse(Component.translatable("goddessrpg.tome.spells.mystery")).withStyle(ChatFormatting.DARK_AQUA));
        tip.add(Component.translatable("goddessrpg.tome.click_to_slot").withStyle(ChatFormatting.GREEN));
        tip.add(Component.translatable("goddessrpg.tome.spells.delete").withStyle(ChatFormatting.DARK_GRAY));
        return tip;
    }

    private static List<Component> hiddenTip(RpgPlayerData d, Shape shape, String id) {
        boolean known = d.spells().discovered().contains(id);
        List<Component> tip = new ArrayList<>();
        tip.add(known ? SpellNames.hidden(id).copy().withStyle(ChatFormatting.LIGHT_PURPLE)
                : Component.translatable("goddessrpg.tome.unknown_skill").withStyle(ChatFormatting.DARK_GRAY));
        tip.add(Component.translatable("goddessrpg.tome.spells.circle", SpellRules.requiredCircle(ClientSpells.tuning(), shape))
                .withStyle(ChatFormatting.GRAY));
        tip.add((known ? SpellNames.parts(shape) : SpellNames.hint(id)).copy().withStyle(ChatFormatting.GOLD));
        return tip;
    }

    private static String fmt(double v) {
        return Math.abs(v - Math.rint(v)) < 0.05 ? Long.toString(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    @Override
    public boolean mouseClicked(TomeScreen s, int l, int t, double mx, double my, int button) {
        if (picker.isOpen()) {
            picker.click(mx, my);
            return true;
        }
        RpgPlayerData d = RpgAttachments.get(Minecraft.getInstance().player);
        int lx = l + TomeScreen.LEFT_X;
        int at = row(mx, my, lx, t + LIST_Y, d.spells().saved().size());
        if (at < 0) {
            return false;
        }
        String key = d.spells().saved().get(at).recipe().key();
        if (button == 0) {
            picker.open(s, key, lx + TomeScreen.SIDE_W + 2, (int) my);
        } else if (button == 1 && Screen.hasShiftDown()) {
            PacketDistributor.sendToServer(new DeletePayload(key));
        } else {
            return false;
        }
        return true;
    }
}
