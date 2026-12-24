package dev.goddessrpg.skill.client;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.compat.epicfight.BowPractice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import yesman.epicfight.api.client.camera.EpicFightCameraAPI;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

@EventBusSubscriber(modid = GoddessRpg.MODID, value = Dist.CLIENT)
public final class BowControls {
    private static int held, pressed, sent;
    private static boolean jumping, aimToggled, yawLocked, shiftSpecial;
    private static CameraType previousView;
    private static int charge, streak, timerPct;

    public static void setCharge(int level, int streakCount, int remainingPct) {
        charge = level;
        streak = streakCount;
        timerPct = remainingPct;
    }

    static int charge() { return charge; }
    static int streak() { return streak; }
    static int timerPct() { return timerPct; }

    public static boolean aiming() {
        return enabled() && aimToggled;
    }

    private static void updateView(boolean aiming) {
        var mc = Minecraft.getInstance();
        if (aiming && previousView == null) {
            previousView = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (!aiming && previousView != null) {
            if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(previousView);
            previousView = null;
        }
    }

    private static void syncAimOrientation(boolean aiming) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        LocalPlayerPatch lpp = EpicFightCapabilities.getEntityPatch(mc.player, LocalPlayerPatch.class);
        if (aiming) {
            var cam = EpicFightCameraAPI.getInstance();
            if (cam.isLockingOnTarget()) {
                cam.setLockOn(false);
            }
            mc.player.yBodyRot = mc.player.getYRot();
            mc.player.yBodyRotO = mc.player.yRotO;
            if (lpp != null) {
                lpp.setModelYRot(mc.player.getYRot(), false);
                yawLocked = true;
            }
        } else if (yawLocked) {
            if (lpp != null) lpp.disableModelYRot(true);
            yawLocked = false;
        }
    }

    @SubscribeEvent
    public static void renderLiving(RenderLivingEvent.Pre<?, ?> event) {
        var mc = Minecraft.getInstance();
        if (event.getEntity() == mc.player && aiming()) {
            mc.player.yBodyRot = mc.player.getYRot();
            mc.player.yBodyRotO = mc.player.yRotO;
            LocalPlayerPatch lpp = EpicFightCapabilities.getEntityPatch(mc.player, LocalPlayerPatch.class);
            if (lpp != null) lpp.setModelYRot(mc.player.getYRot(), false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void swap(InputEvent.Key event) {
        var mc = Minecraft.getInstance();
        var key = mc.options.keySwapOffhand;
        if (mc.player == null || mc.screen != null || !mc.isWindowActive()
                || !key.matches(event.getKey(), event.getScanCode()) || !BowPractice.canSwap(mc.player)) return;
        // KeyboardHandler has queued the vanilla click. Send only one request, even on key repeat.
        while (key.consumeClick()) {}
        if (event.getAction() == GLFW.GLFW_PRESS) {
            PacketDistributor.sendToServer(new BowPractice.Buttons(0, BowPractice.SWAP));
        }
    }

    private static boolean enabled() {
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.screen == null && mc.isWindowActive() && BowPractice.equipped(mc.player);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mouse(InputEvent.MouseButton.Pre event) {
        if (!enabled()) return;
        var mc = Minecraft.getInstance();
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            if (event.getAction() == GLFW.GLFW_PRESS) {
                aimToggled = !aimToggled;
                if (aimToggled) {
                    held |= BowPractice.AIM;
                    pressed |= BowPractice.AIM;
                } else {
                    held &= ~(BowPractice.AIM | BowPractice.SHOOT);
                    pressed |= BowPractice.AIM;
                }
            }
            event.setCanceled(true);
            return;
        }
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (event.getAction() == GLFW.GLFW_PRESS) {
                if (aimToggled && mc.player != null && mc.player.isShiftKeyDown()) {
                    shiftSpecial = true;
                    held |= BowPractice.SPECIAL;
                    pressed |= BowPractice.SPECIAL;
                } else {
                    if (!aimToggled) {
                        aimToggled = true;
                        held |= BowPractice.AIM;
                        pressed |= BowPractice.AIM;
                    }
                    held |= BowPractice.SHOOT;
                    pressed |= BowPractice.SHOOT;
                }
                event.setCanceled(true);
            } else {
                held &= ~BowPractice.SHOOT;
                if (shiftSpecial) {
                    held &= ~BowPractice.SPECIAL;
                    shiftSpecial = false;
                }
            }
            return;
        }
        int button = switch (event.getButton()) {
            case GLFW.GLFW_MOUSE_BUTTON_5 -> BowPractice.SPECIAL;
            case GLFW.GLFW_MOUSE_BUTTON_4 -> BowPractice.READY;
            default -> 0;
        };
        if (button == 0) return;
        if (event.getAction() == GLFW.GLFW_PRESS) {
            held |= button;
            pressed |= button;
            event.setCanceled(true);
        } else {
            held &= ~button;
        }
    }

    @SubscribeEvent
    public static void movement(MovementInputUpdateEvent event) {
        if (!aiming()) {
            jumping = false;
            return;
        }
        var input = event.getInput();
        if (input.jumping && !jumping) {
            if (input.left) pressed |= BowPractice.LEFT;
            else if (input.right) pressed |= BowPractice.RIGHT;
            else if (input.up) pressed |= BowPractice.FRONT;
            else pressed |= BowPractice.BACK;
        }
        jumping = input.jumping;
        input.jumping = false;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        while (SkillKeys.BOW_SKILL.consumeClick()) {
            if (enabled()) pressed |= BowPractice.ABILITY;
        }
        if (!enabled()) {
            if ((sent != 0 || aimToggled) && mc.player != null && mc.getConnection() != null) {
                PacketDistributor.sendToServer(new BowPractice.Buttons(0, BowPractice.CANCEL));
            }
            reset();
            return;
        }
        boolean isAiming = aiming();
        updateView(isAiming);
        syncAimOrientation(isAiming);
        if (held != sent || pressed != 0 || mc.player.tickCount % 10 == 0) {
            PacketDistributor.sendToServer(new BowPractice.Buttons(held, pressed));
            sent = held;
            pressed = 0;
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    private static void reset() {
        updateView(false);
        syncAimOrientation(false);
        aimToggled = false;
        shiftSpecial = false;
        charge = streak = timerPct = held = pressed = sent = 0;
        jumping = false;
    }
}
