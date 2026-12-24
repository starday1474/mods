package dev.goddessrpg.spell.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Client-only bar under the crosshair while a spell is being prepared; a full charge turns gold. */
public final class CastBar {
    private CastBar() {}

    private static final int WIDTH = 60;
    private static final int HEIGHT = 4;

    private static int ticks;
    private static long startedAt;
    private static boolean charge;

    public static void start(int newTicks, boolean isCharge) {
        var level = Minecraft.getInstance().level;
        ticks = level == null ? 0 : newTicks;
        startedAt = level == null ? 0 : level.getGameTime();
        charge = isCharge;
    }

    public static void reset() {
        ticks = 0;
    }

    public static void render(GuiGraphics g, int w, int h) {
        var mc = Minecraft.getInstance();
        if (ticks <= 0 || mc.level == null) {
            return;
        }
        float share = Math.clamp((float) (mc.level.getGameTime() - startedAt) / ticks, 0F, 1F);
        int x = (w - WIDTH) / 2;
        int y = h / 2 + 14;
        g.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, 0xA0000000);
        g.fill(x, y, x + Math.round(WIDTH * share), y + HEIGHT, charge && share >= 1 ? 0xFFFFD050 : 0xFF70A8FF);
    }
}
