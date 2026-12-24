package dev.goddessrpg.skill.client;

import dev.goddessrpg.GoddessRpg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = GoddessRpg.MODID, value = Dist.CLIENT)
public final class BowReticle {
    private static final int INK = 0xda201710;

    @SubscribeEvent
    public static void hideCrosshair(RenderGuiLayerEvent.Pre event) {
        if (VanillaGuiLayers.CROSSHAIR.equals(event.getName()) && BowControls.aiming()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(GoddessRpg.MODID, "greatbow_reticle"), (g, delta) -> {
                    if (BowControls.aiming() && !Minecraft.getInstance().options.hideGui) {
                        draw(g, BowControls.charge(), BowControls.streak(), BowControls.timerPct());
                    }
                });
    }

    private static void draw(GuiGraphics g, int stage, int streak, int timerPct) {
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        int bright = streak > 0 ? 0xffff5522 : (stage == 4 ? 0xffff883e : 0xffffd168);
        int radius = 14 - stage;
        for (int pass = 0; pass < 2; pass++) {
            int pad = 1 - pass;
            for (int q = 0; q < 4; q++) {
                int color = pass == 0 ? INK : q < stage ? bright : 0xfff7f2da;
                for (int degree = 12; degree <= 78; degree += 3) {
                    double angle = Math.toRadians(90 * q - 90 + degree);
                    int dx = (int) Math.round(radius * Math.cos(angle));
                    int dy = (int) Math.round(radius * Math.sin(angle));
                    g.fill(x + dx - pad, y + dy - pad, x + dx + 1 + pad, y + dy + 1 + pad, color);
                }
                int u = (q == 1 ? 1 : q == 3 ? -1 : 0);
                int v = (q == 2 ? 1 : q == 0 ? -1 : 0);
                for (int i = -2; i <= 2; i++) {
                    int cx = x + u * (radius + 2 + i), cy = y + v * (radius + 2 + i);
                    int w = 2 - Math.abs(i);
                    g.fill(cx - w * v * v - pad, cy - w * u * u - pad,
                            cx + w * v * v + pad + 1, cy + w * u * u + pad + 1, color);
                }
            }
            g.fill(x - 1 - pad, y - 1 - pad, x + 2 + pad, y + 2 + pad, pass == 0 ? INK : bright);
        }
        if (stage > 0) {
            int barW = 24;
            int barX = x - barW / 2;
            int barY = y + radius + 7;
            int clamped = Math.max(0, Math.min(100, timerPct));
            int fillW = Math.round(barW * clamped / 100.0F);
            int barColor = (clamped < 25 && stage > 1) ? 0xffff3b30 : bright;
            g.fill(barX - 1, barY - 1, barX + barW + 1, barY + 3, INK);
            if (fillW > 0) g.fill(barX, barY, barX + fillW, barY + 2, barColor);
        }
        if (stage >= 4) {
            int pipY = y + radius + 12;
            int startX = x - 8;
            for (int i = 0; i < 4; i++) {
                int px = startX + i * 5;
                g.fill(px - 1, pipY - 1, px + 3, pipY + 3, INK);
                g.fill(px, pipY, px + 2, pipY + 2, i < streak ? 0xffff5522 : 0x66f7f2da);
            }
        }
    }
}
