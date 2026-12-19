/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * AFK Vanilla Fly behavior inspired by AFKVanillaFly from Jeff
 * (miles352/meteor-stashhunting-addon). Jeff ships no license file, so this
 * is an original reimplementation of the observed behavior, credited to
 * miles352. See README-BAILEY.md.
 */

package meteordevelopment.meteorclient.systems.modules.movement;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;

/**
 * Hands-off elytra cruising: locks onto a target altitude, eases pitch
 * toward level flight at that height, and fires rockets on a timer so the
 * flight sustains itself while AFK. If enabled on the ground it hops once
 * and rockets to get airborne.
 */
public class AfkVanillaFly extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> fireworkDelay = sgGeneral.add(new IntSetting.Builder()
        .name("timed-delay")
        .description("The delay between firework usages in milliseconds.")
        .defaultValue(4000)
        .sliderRange(0, 10000)
        .build()
    );

    private final Setting<Boolean> useManualY = sgGeneral.add(new BoolSetting.Builder()
        .name("use-manual-y-level")
        .description("Use a manually set Y level instead of the Y level when activated.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> manualYLevel = sgGeneral.add(new IntSetting.Builder()
        .name("manual-y-level")
        .description("The Y level to maintain when using manual Y level.")
        .defaultValue(256)
        .sliderRange(-64, 320)
        .visible(useManualY::get)
        .onChanged(val -> yTarget = val)
        .build()
    );

    private long lastRocketUse;
    private boolean launched;
    private double yTarget = -1;

    public AfkVanillaFly() {
        super(Categories.Movement, "afk-vanilla-fly", "Maintains a level Y-flight with fireworks and smooth pitch control.");
    }

    @Override
    public void onActivate() {
        Pitch40 pitch40 = Modules.get().get(Pitch40.class);
        if (pitch40 != null && pitch40.isActive()) pitch40.disable();
        launched = false;
        yTarget = -1;
        lastRocketUse = 0;

        if (mc.player == null || !mc.player.isFallFlying()) {
            info("You must be flying before enabling AFK Vanilla Fly.");
        }
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null) return;

        if (!mc.player.isFallFlying()) {
            // One hop to get airborne, then rockets until fall-flying starts.
            if (!launched) {
                mc.player.jumpFromGround();
                launched = true;
            } else if (System.currentTimeMillis() - lastRocketUse > 1000) {
                useRocket();
            }
            yTarget = -1;
            return;
        }

        double currentY = mc.player.getY();

        if (yTarget == -1 || !launched) {
            yTarget = useManualY.get() ? manualYLevel.get() : currentY;
            launched = true;
        }

        // Without a manual level, follow big manual altitude changes instead
        // of fighting back to a stale lock.
        if (!useManualY.get() && Math.abs(currentY - yTarget) > 10.0) {
            yTarget = currentY;
            info("Y-lock reset due to altitude deviation.");
        }

        // Pitch: gentle correction near the lock, proportional when far off.
        double yDiff = currentY - yTarget;
        float targetPitch;
        if (Math.abs(yDiff) > 10.0) targetPitch = (float) Math.toDegrees(Math.atan2(yDiff, 100));
        else if (yDiff > 2.0) targetPitch = 10f;
        else if (yDiff < -2.0) targetPitch = -10f;
        else targetPitch = 0f;

        float currentPitch = mc.player.getXRot();
        mc.player.setXRot(currentPitch + (targetPitch - currentPitch) * 0.1f);

        if (System.currentTimeMillis() - lastRocketUse > fireworkDelay.get()) {
            useRocket();
        }
    }

    private void useRocket() {
        FindItemResult hotbar = InvUtils.findInHotbar(Items.FIREWORK_ROCKET);

        if (!hotbar.found()) {
            // Refill from the main inventory into an empty hotbar slot.
            FindItemResult inv = InvUtils.find(Items.FIREWORK_ROCKET);
            if (!inv.found()) {
                info("No fireworks found in hotbar or inventory.");
                lastRocketUse = System.currentTimeMillis();
                return;
            }

            int emptySlot = -1;
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    emptySlot = i;
                    break;
                }
            }
            if (emptySlot == -1) {
                info("No empty hotbar slot available to move fireworks.");
                lastRocketUse = System.currentTimeMillis();
                return;
            }

            InvUtils.move().from(inv.slot()).toHotbar(emptySlot);
            hotbar = InvUtils.findInHotbar(Items.FIREWORK_ROCKET);
            if (!hotbar.found()) return;
        }

        if (hotbar.isOffhand()) {
            mc.gameMode.useItem(mc.player, InteractionHand.OFF_HAND);
            mc.player.swing(InteractionHand.OFF_HAND, mc.player.getOffhandItem().getInteractAnimation(), false);
        } else {
            InvUtils.swap(hotbar.slot(), true);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getInteractAnimation(), false);
            InvUtils.swapBack();
        }

        lastRocketUse = System.currentTimeMillis();
    }
}
