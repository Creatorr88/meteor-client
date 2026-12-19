/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * No Jump Delay behavior inspired by the module of the same name in Jeff
 * (miles352/meteor-stashhunting-addon). Jeff ships no license file, so this
 * is an original reimplementation of the observed behavior, credited to
 * miles352. See README-BAILEY.md.
 */

package meteordevelopment.meteorclient.systems.modules.movement;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.mixin.LivingEntityAccessor;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

/**
 * Removes the short cooldown vanilla puts between jumps, so holding jump
 * bounces continuously (useful for bounce elytra flight).
 */
public class NoJumpDelay extends Module {
    public NoJumpDelay() {
        super(Categories.Movement, "no-jump-delay", "Removes the delay between jumps.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null) return;
        ((LivingEntityAccessor) mc.player).meteor$setJumpCooldown(0);
    }
}
