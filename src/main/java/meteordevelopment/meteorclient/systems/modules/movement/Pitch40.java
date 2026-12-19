/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Pitch40 oscillation adapted from stock Meteor ElytraFly Pitch40 mode
 * (GPL-3.0, upstream commit 3407b83). Auto-bounds + auto-firework behavior
 * inspired by Pitch40Util from Jeff (miles352/meteor-stashhunting-addon).
 * Jeff ships no license file, so that part is an original reimplementation
 * of the observed behavior, credited to miles352. See README-BAILEY.md.
 */

package meteordevelopment.meteorclient.systems.modules.movement;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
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
 * Pitch40 elytra flight with Pitch40Util built in: oscillate pitch between
 * a lower and upper height bound to trade speed for height, auto-reset the
 * bounds at the top of each climb so you keep gaining height, and fire a
 * rocket automatically when upward velocity drops too low.
 */
public class Pitch40 extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgUtil = settings.createGroup("Pitch40Util");

    private final Setting<Double> lowerBounds = sgGeneral.add(new DoubleSetting.Builder()
        .name("pitch40-lower-bounds")
        .description("The bottom height boundary for pitch40. After descending below this boundary you will start pitching upwards.")
        .defaultValue(180)
        .min(-128)
        .sliderMax(360)
        .build()
    );

    private final Setting<Double> upperBounds = sgGeneral.add(new DoubleSetting.Builder()
        .name("pitch40-upper-bounds")
        .description("The upper height boundary for pitch40. When ascending above this boundary you will start pitching downwards.")
        .defaultValue(220)
        .min(-128)
        .sliderMax(360)
        .build()
    );

    private final Setting<Double> rotationSpeedUp = sgGeneral.add(new DoubleSetting.Builder()
        .name("pitch40-rotate-speed-up")
        .description("The speed for pitch rotation upwards (degrees per tick).")
        .defaultValue(5.45)
        .min(1)
        .sliderMax(20)
        .build()
    );

    private final Setting<Double> rotationSpeedDown = sgGeneral.add(new DoubleSetting.Builder()
        .name("pitch40-rotate-speed-down")
        .description("The speed for pitch rotation downwards (degrees per tick).")
        .defaultValue(0.90)
        .min(0.5)
        .sliderMax(2)
        .build()
    );

    private final Setting<Boolean> autoAdjustBounds = sgUtil.add(new BoolSetting.Builder()
        .name("auto-adjust-bounds")
        .description("Adjusts your bounds to make you continue to gain height. Good for fixing falling on reconnect or lag, etc.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> boundGap = sgUtil.add(new DoubleSetting.Builder()
        .name("bound-gap")
        .description("The gap between the upper and lower bounds. Used when starting, reconnecting, or at max height if Auto Adjust Bounds is enabled.")
        .defaultValue(60)
        .sliderRange(50, 100)
        .visible(autoAdjustBounds::get)
        .build()
    );

    private final Setting<Boolean> autoFirework = sgUtil.add(new BoolSetting.Builder()
        .name("auto-firework")
        .description("Uses a firework automatically if your velocity is too low.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> velocityThreshold = sgUtil.add(new DoubleSetting.Builder()
        .name("velocity-threshold")
        .description("Velocity must be below this value when going up for firework to activate.")
        .defaultValue(-0.05)
        .sliderRange(-0.5, 1)
        .visible(autoFirework::get)
        .build()
    );

    private final Setting<Integer> fireworkCooldownTicks = sgUtil.add(new IntSetting.Builder()
        .name("cooldown-ticks")
        .description("Cooldown after using a firework in ticks.")
        .defaultValue(10)
        .sliderRange(0, 100)
        .visible(autoFirework::get)
        .build()
    );

    private boolean pitchingDown = true;
    private boolean goingUp = true;
    private float pitch = 37.72F;
    private int fireworkCooldown;

    public Pitch40() {
        super(Categories.Movement, "pitch-40", "Pitch40 elytra flight with auto-adjusting bounds and auto-firework (Pitch40Util built in).");
    }

    @Override
    public void onActivate() {
        // Don't fight the other flight modules.
        ElytraFly elytraFly = Modules.get().get(ElytraFly.class);
        if (elytraFly != null && elytraFly.isActive()) elytraFly.disable();
        ControlFly controlFly = Modules.get().get(ControlFly.class);
        if (controlFly != null && controlFly.isActive()) controlFly.disable();
        AfkVanillaFly afk = Modules.get().get(AfkVanillaFly.class);
        if (afk != null && afk.isActive()) afk.disable();

        pitchingDown = true;
        goingUp = true;
        pitch = 37.72F;
        fireworkCooldown = 0;

        if (mc.player == null) return;

        if (autoAdjustBounds.get()) {
            // Bounds relative to where you are now, so it just works.
            resetBounds();
        } else if (mc.player.getY() < upperBounds.get()) {
            error("Player must be above upper bounds!");
            toggle();
        } else if (mc.player.getY() - 40 < lowerBounds.get()) {
            error("Player must be at least 40 blocks above the lower bounds!");
            toggle();
        }
    }

    private void resetBounds() {
        upperBounds.set(mc.player.getY() - 5);
        lowerBounds.set(mc.player.getY() - 5 - boundGap.get());
    }

    private float randPitch(float value, float bound) {
        return (float) (value + (bound * (Math.random() - 0.5)));
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || !mc.player.isFallFlying()) return;

        if (fireworkCooldown > 0) fireworkCooldown--;

        // Fell well below the lower bound (lag/reconnect): re-anchor bounds.
        if (autoAdjustBounds.get() && mc.player.getY() <= lowerBounds.get() - 10) {
            resetBounds();
            return;
        }

        // Pitch40Util: at the top of a climb (upward velocity spent),
        // re-anchor bounds around the new height so the next climb gains more.
        if (autoAdjustBounds.get() && goingUp && pitch <= -40
            && mc.player.getDeltaMovement().y <= 0) {
            goingUp = false;
            resetBounds();
        }

        if (pitchingDown && mc.player.getY() <= lowerBounds.get()) {
            pitchingDown = false;
            goingUp = true;
        } else if (!pitchingDown && mc.player.getY() >= upperBounds.get()) {
            pitchingDown = true;
        }

        // Pitch upwards, then ease back down (stock Pitch40 angles/speeds).
        if (!pitchingDown) {
            pitch -= randPitch(rotationSpeedUp.get().floatValue(), 1.0F);
            if (pitch < -54.77F) {
                pitch = -54.77F;
                pitchingDown = true;
            }
        } else if (pitch < 37.72F) {
            pitch += randPitch(rotationSpeedDown.get().floatValue(), 0.50F);
        }

        mc.player.setXRot(pitch);

        // Auto-firework: climbing but losing upward velocity below the top.
        if (autoFirework.get() && fireworkCooldown == 0 && pitch <= -40
            && mc.player.getDeltaMovement().y < velocityThreshold.get()
            && mc.player.getY() < upperBounds.get()) {
            if (useRocket()) fireworkCooldown = fireworkCooldownTicks.get();
        }
    }

    private boolean useRocket() {
        FindItemResult hotbar = InvUtils.findInHotbar(Items.FIREWORK_ROCKET);

        if (!hotbar.found()) {
            // Refill from the main inventory into an empty hotbar slot.
            FindItemResult inv = InvUtils.find(Items.FIREWORK_ROCKET);
            if (!inv.found()) return false;

            int emptySlot = -1;
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    emptySlot = i;
                    break;
                }
            }
            if (emptySlot == -1) return false;

            InvUtils.move().from(inv.slot()).toHotbar(emptySlot);
            hotbar = InvUtils.findInHotbar(Items.FIREWORK_ROCKET);
            if (!hotbar.found()) return false;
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
        return true;
    }
}
