/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Vanilla/Packet controlled-flight modes adapted from stock Meteor
 * ElytraFly (GPL-3.0, upstream commit 3407b83) at Bailey's request, split
 * into its own module. Chestplate fake-fly behavior inspired by Jeff's
 * ElytraFlyPlusPlus (miles352/meteor-stashhunting-addon, no license file;
 * original reimplementation in utils/player/FakeFly.java, credited).
 * See README-BAILEY.md.
 */

package meteordevelopment.meteorclient.systems.modules.movement;

import meteordevelopment.meteorclient.events.entity.player.PlayerMoveEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.PlaySoundEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.mixininterface.IVec3;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.FakeFly;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Controlled elytra flight: steer with WASD/jump/sneak like creative fly.
 * Vanilla overrides movement velocity directly; Packet drives flight with
 * start-fall-flying + movement packets and client flight abilities.
 */
public class ControlFly extends Module {
    public enum Mode { Vanilla, Packet }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Vanilla: direct velocity control. Packet: packet-based controlled flight.")
        .defaultValue(Mode.Vanilla)
        .onChanged(m -> { if (m != Mode.Packet) resetPacketAbilities(); })
        .build()
    );

    private final Setting<Boolean> autoTakeOff = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-take-off")
        .description("Automatically takes off when you hold jump without needing to double jump.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Double> horizontalSpeed = sgGeneral.add(new DoubleSetting.Builder()
        .name("horizontal-speed")
        .description("How fast you go forward, backward and sideways.")
        .defaultValue(1)
        .min(0)
        .sliderMax(5)
        .build()
    );

    private final Setting<Double> verticalSpeed = sgGeneral.add(new DoubleSetting.Builder()
        .name("vertical-speed")
        .description("How fast you go up and down.")
        .defaultValue(1)
        .min(0)
        .sliderMax(5)
        .build()
    );

    private final Setting<Boolean> acceleration = sgGeneral.add(new BoolSetting.Builder()
        .name("acceleration")
        .description("Speed up gradually instead of instantly reaching full speed.")
        .defaultValue(false)
        .visible(() -> mode.get() == Mode.Vanilla)
        .build()
    );

    private final Setting<Double> accelerationStep = sgGeneral.add(new DoubleSetting.Builder()
        .name("acceleration-step")
        .description("How quickly acceleration builds up.")
        .min(0.1)
        .max(5)
        .defaultValue(1)
        .visible(() -> mode.get() == Mode.Vanilla && acceleration.get())
        .build()
    );

    private final Setting<Double> accelerationStart = sgGeneral.add(new DoubleSetting.Builder()
        .name("acceleration-start")
        .description("Speed acceleration starts from.")
        .min(0)
        .defaultValue(0)
        .visible(() -> mode.get() == Mode.Vanilla && acceleration.get())
        .build()
    );

    private final Setting<Double> fallMultiplier = sgGeneral.add(new DoubleSetting.Builder()
        .name("fall-multiplier")
        .description("Controls how fast you go down naturally when not pressing jump/sneak.")
        .defaultValue(0.01)
        .min(0)
        .sliderMax(1)
        .visible(() -> mode.get() == Mode.Vanilla)
        .build()
    );

    private final Setting<Boolean> stopInWater = sgGeneral.add(new BoolSetting.Builder()
        .name("stop-in-water")
        .description("Stops flying in water.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> noUnloadedChunks = sgGeneral.add(new BoolSetting.Builder()
        .name("no-unloaded-chunks")
        .description("Stops you from going into unloaded chunks.")
        .defaultValue(true)
        .visible(() -> mode.get() == Mode.Vanilla)
        .build()
    );

    private final Setting<Boolean> fakeFly = sgGeneral.add(new BoolSetting.Builder()
        .name("chestplate-fakefly")
        .description("Lets you fly using a chestplate to use almost 0 elytra durability. Must have elytra in hotbar.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> toggleElytra = sgGeneral.add(new BoolSetting.Builder()
        .name("toggle-elytra")
        .description("Equips an elytra on activate, and a chestplate on deactivate.")
        .defaultValue(false)
        .visible(() -> !fakeFly.get())
        .build()
    );

    private boolean lastJumpPressed;
    private boolean incrementJumpTimer;
    private int jumpTimer;
    private double currentAcceleration;
    private boolean elytraToggled;

    public ControlFly() {
        super(Categories.Movement, "control-fly", "Controlled elytra flight with Vanilla and Packet modes.");
    }

    @Override
    public void onActivate() {
        // Don't fight the other flight modules.
        ElytraFly elytraFly = Modules.get().get(ElytraFly.class);
        if (elytraFly != null && elytraFly.isActive()) elytraFly.disable();
        AfkVanillaFly afk = Modules.get().get(AfkVanillaFly.class);
        if (afk != null && afk.isActive()) afk.disable();
        Pitch40 pitch40 = Modules.get().get(Pitch40.class);
        if (pitch40 != null && pitch40.isActive()) pitch40.disable();

        lastJumpPressed = false;
        incrementJumpTimer = false;
        jumpTimer = 0;
        currentAcceleration = 0;
        elytraToggled = false;
    }

    @Override
    public void onDeactivate() {
        resetPacketAbilities();
        if (mc.player != null && toggleElytra.get() && !fakeFly.get()
            && !mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem().toString().contains("chestplate")) {
            swapChest();
        }
    }

    private void resetPacketAbilities() {
        if (mc.player == null || mc.player.getAbilities().mayfly && mc.player.isCreative()) return;
        mc.player.getAbilities().flying = false;
        if (!mc.player.isCreative()) mc.player.getAbilities().mayfly = false;
    }

    private boolean wearingGlider() {
        return mc.player != null && mc.player.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER);
    }

    private boolean canFly() {
        if (mc.player == null) return false;
        return fakeFly.get() ? FakeFly.hasHotbarElytra() : wearingGlider();
    }

    /** Used by the pose/glide mixins so fake-fly renders as fall-flying. */
    public boolean canPacketEfly() {
        return isActive() && fakeFly.get() && mc.player != null && !mc.player.onGround()
            && FakeFly.hasHotbarElytra();
    }

    private void swapChest() {
        boolean wearingElytra = mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.ELYTRA;
        FindItemResult result = wearingElytra
            ? InvUtils.find(stack -> stack.getItem() != Items.ELYTRA && stack.has(DataComponents.EQUIPPABLE)
                && stack.get(DataComponents.EQUIPPABLE).slot() == EquipmentSlot.CHEST)
            : InvUtils.find(Items.ELYTRA);
        if (result.found()) InvUtils.move().from(result.slot()).toArmor(2);
    }

    private void autoTakeoff() {
        if (incrementJumpTimer) jumpTimer++;

        boolean jumpPressed = mc.options.keyJump.isDown();
        if (autoTakeOff.get() && jumpPressed) {
            if (!lastJumpPressed && !mc.player.isFallFlying()) {
                jumpTimer = 0;
                incrementJumpTimer = true;
            }
            if (jumpTimer >= 8) {
                jumpTimer = 0;
                incrementJumpTimer = false;
                mc.player.setJumping(false);
                mc.player.setSprinting(true);
                mc.player.jumpFromGround();
                if (fakeFly.get()) FakeFly.tick();
                else FakeFly.sendStartFlyingPacket();
            }
        }
        lastJumpPressed = jumpPressed;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.player.getAbilities().mayfly && mc.player.isCreative()) return;

        if (toggleElytra.get() && !fakeFly.get() && !elytraToggled) {
            if (mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() != Items.ELYTRA) swapChest();
            else elytraToggled = true;
        }

        if (!canFly()) return;

        // Keep the glide alive: fake-fly swap, or re-send start-flying.
        if (fakeFly.get()) FakeFly.tick();
        else if (!mc.player.onGround()) FakeFly.sendStartFlyingPacket();

        if (mode.get() == Mode.Packet) tickPacket();
    }

    private void tickPacket() {
        if (mc.player.fallDistance <= 0.2 || mc.options.keyShift.isDown()) return;
        if (stopInWater.get() && mc.player.isInWater()) return;

        Vec3 velocity = Vec3.ZERO;
        if (mc.options.keyUp.isDown()) {
            velocity = velocity.add(0, 0, horizontalSpeed.get())
                .yRot(-(float) Math.toRadians(mc.player.getYRot()));
        } else if (mc.options.keyDown.isDown()) {
            velocity = velocity.add(0, 0, horizontalSpeed.get())
                .yRot((float) Math.toRadians(mc.player.getYRot()));
        }
        if (mc.options.keyRight.isDown()) {
            velocity = velocity.add(horizontalSpeed.get(), 0, 0)
                .yRot(-(float) Math.toRadians(mc.player.getYRot()));
        } else if (mc.options.keyLeft.isDown()) {
            velocity = velocity.add(-horizontalSpeed.get(), 0, 0)
                .yRot(-(float) Math.toRadians(mc.player.getYRot()));
        }

        double y = mc.options.keyJump.isDown() ? verticalSpeed.get() : -verticalSpeed.get();
        velocity = new Vec3(velocity.x, y, velocity.z);

        mc.player.setDeltaMovement(velocity);
        FakeFly.sendStartFlyingPacket();
        mc.player.connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, mc.player.horizontalCollision));
    }

    @EventHandler
    private void onPlayerMove(PlayerMoveEvent event) {
        if (mc.player == null || event.type != MoverType.SELF || !canFly()) return;

        autoTakeoff();
        if (!mc.player.isFallFlying()) return;

        if (mode.get() == Mode.Packet) {
            mc.player.getAbilities().flying = true;
            mc.player.getAbilities().setFlyingSpeed(horizontalSpeed.get().floatValue() / 20);
            return;
        }

        // Vanilla: direct velocity control (stock Meteor logic).
        if (mc.player.isInWater() && stopInWater.get()) {
            FakeFly.sendStartFlyingPacket();
            return;
        }

        double velY = event.movement.y;
        if (velY < 0) velY *= fallMultiplier.get();
        else if (velY > 0) velY = 0;
        if (mc.options.keyJump.isDown()) velY += 0.5 * verticalSpeed.get();
        else if (mc.options.keyShift.isDown()) velY -= 0.5 * verticalSpeed.get();

        if (acceleration.get()) {
            if (!PlayerUtils.isMoving()) currentAcceleration = 0;
            currentAcceleration = Math.min(
                currentAcceleration + accelerationStart.get() + accelerationStep.get() * 0.1,
                horizontalSpeed.get());
        } else {
            currentAcceleration = 0;
        }
        double speed = acceleration.get() ? currentAcceleration : horizontalSpeed.get();

        Vec3 forward = Vec3.directionFromRotation(0, mc.player.getYRot()).scale(0.1);
        Vec3 right = Vec3.directionFromRotation(0, mc.player.getYRot() + 90).scale(0.1);
        double velX = 0, velZ = 0;
        boolean a = false, b = false;

        if (mc.options.keyUp.isDown()) { velX += forward.x * speed * 10; velZ += forward.z * speed * 10; a = true; }
        else if (mc.options.keyDown.isDown()) { velX -= forward.x * speed * 10; velZ -= forward.z * speed * 10; a = true; }
        if (mc.options.keyRight.isDown()) { velX += right.x * speed * 10; velZ += right.z * speed * 10; b = true; }
        else if (mc.options.keyLeft.isDown()) { velX -= right.x * speed * 10; velZ -= right.z * speed * 10; b = true; }
        if (a && b) {
            double diagonal = 1 / Math.sqrt(2);
            velX *= diagonal;
            velZ *= diagonal;
        }

        int chunkX = (int) ((mc.player.getX() + velX) / 16);
        int chunkZ = (int) ((mc.player.getZ() + velZ) / 16);
        if (noUnloadedChunks.get() && !mc.level.getChunkSource().hasChunk(chunkX, chunkZ)) {
            currentAcceleration = 0;
            ((IVec3) event.movement).meteor$set(0, velY, 0);
        } else {
            ((IVec3) event.movement).meteor$set(velX, velY, velZ);
        }
    }

    @EventHandler
    private void onPacketSend(PacketEvent.Send event) {
        if (mode.get() != Mode.Packet || mc.player == null || !canFly()) return;
        if (event.packet instanceof ServerboundMovePlayerPacket) {
            FakeFly.sendStartFlyingPacket();
        }
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (event.packet instanceof ClientboundPlayerPositionPacket) currentAcceleration = 0;
        // Keep the inventory screen from closing mid fake-fly swap.
        if (fakeFly.get() && event.packet instanceof ClientboundContainerClosePacket) event.cancel();
    }

    @EventHandler
    private void onPlaySound(PlaySoundEvent event) {
        if (!fakeFly.get()) return;
        if (FakeFly.isEquipSound(event.sound.getIdentifier())) event.cancel();
    }

    @Override
    public String getInfoString() {
        return mode.get().name();
    }
}
