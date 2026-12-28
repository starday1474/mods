package dev.goddessrpg.tome.client;

import dev.goddessrpg.skill.SkillPayloads.SlotSetPayload;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** The small "which slot?" popup of the tome: puts a skill or spell into slot 1-4. */
public final class SlotPicker {
    private static final int PICK = 14;
    private static final int PICK_GAP = 3;
    private static final int W = 4 * PICK + 3 * PICK_GAP + 8;
    private static final int H = PICK + 18;

    private String id;
    private int x;
    private int y;

    /** Left edge at {@code x}, centred on {@code y}, moved to stay on the screen. */
    public void open(TomeScreen s, String skillOrSpell, int atX, int atY) {
        id = skillOrSpell;
        x = Math.max(2, Math.min(s.width - W - 2, atX));
        y = Math.max(2, Math.min(s.height - H - 2, atY - H / 2));
    }

    public void close() {
        id = null;
    }

    public boolean isOpen() {
        return id != null;
    }

    public void render(TomeScreen s, GuiGraphics g, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x, y, x + W, y + H, 0xF0281C10);
        g.renderOutline(x, y, W, H, 0xFFE3C15A);
        String title = s.font().plainSubstrByWidth(Component.translatable("goddessrpg.tome.pick_slot").getString(), W - 6);
        g.drawString(s.font(), title, x + 4, y + 3, 0xFFE3C15A, false);
        for (int i = 0; i < 4; i++) {
            int bx = pickX(i);
            int by = pickY();
            boolean hover = TomeScreen.inside(mx, my, bx, by, PICK, PICK);
            g.fill(bx, by, bx + PICK, by + PICK, hover ? 0xFF6A5A30 : 0xFF3A2E1E);
            g.renderOutline(bx, by, PICK, PICK, 0xFFB08A3A);
            String num = Integer.toString(i + 1);
            g.drawString(s.font(), num, bx + (PICK - s.font().width(num)) / 2 + 1, by + 3, 0xFFFFFFFF, false);
        }
        g.pose().popPose();
    }

    /** Call while open: a click on a number asks the server for that slot, any click closes the popup. */
    public void click(double mx, double my) {
        for (int i = 0; i < 4; i++) {
            if (TomeScreen.inside(mx, my, pickX(i), pickY(), PICK, PICK)) {
                PacketDistributor.sendToServer(new SlotSetPayload(i, Optional.of(id)));
                break;
            }
        }
        close();
    }

    private int pickX(int i) {
        return x + 4 + i * (PICK + PICK_GAP);
    }

    private int pickY() {
        return y + 14;
    }
}
