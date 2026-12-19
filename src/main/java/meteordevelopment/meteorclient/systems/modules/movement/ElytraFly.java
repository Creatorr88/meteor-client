/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Elytra Fly behavior inspired by ElytraFlyPlusPlus from Jeff
 * (miles352/meteor-stashhunting-addon), replacing stock Meteor ElytraFly at
 * Bailey's request. Jeff ships no license file, so this is an original
 * reimplementation of the observed behavior, credited to miles352.
 * See README-BAILEY.md.
 */

package meteordevelopment.meteorclient.systems.modules.movement;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.GoalBlock;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import meteordevelopment.meteorclient.events.entity.player.PlayerMoveEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.ChunkDataEvent;
import meteordevelopment.meteorclient.events.world.PlaySoundEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.mixininterface.IVec3;
import meteordevelopment.meteorclient.pathing.BaritoneUtils;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.world.Timer;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Bounce elytra flight with a motion-Y speed boost, optional Baritone
 * highway obstacle passing (with portal-trap avoidance), chestplate
 * fake-fly, and elytra/chestplate toggling.
 */
public class ElytraFly extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgObstaclePasser = settings.createGroup("Obstacle Passer");

    private final Setting<Boolean> bounce = sgGeneral.add(new BoolSetting.Builder()
        .name("bounce")
        .description("Automatically does bounce efly.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> motionYBoost = sgGeneral.add(new BoolSetting.Builder()
        .name("motion-y-boost")
        .description("Greatly increases speed by cancelling Y momentum.")
        .defaultValue(false)
        .visible(bounce::get)
        .build()
    );

    private final Setting<Boolean> onlyWhileColliding = sgGeneral.add(new BoolSetting.Builder()
        .name("only-while-colliding")
        .description("Only enables motion y boost if colliding with a wall.")
        .defaultValue(true)
        .visible(() -> bounce.get() && motionYBoost.get())
        .build()
    );

    private final Setting<Boolean> tunnelBounce = sgGeneral.add(new BoolSetting.Builder()
        .name("tunnel-bounce")
        .description("Allows you to bounce in 1x2 tunnels. This should not be on if you are not in a tunnel.")
        .defaultValue(false)
        .visible(() -> bounce.get() && motionYBoost.get())
        .build()
    );

    private final Setting<Double> speed = sgGeneral.add(new DoubleSetting.Builder()
        .name("speed")
        .description("The speed in blocks per second to keep you at.")
        .defaultValue(100.0)
        .sliderRange(20, 250)
        .visible(() -> bounce.get() && motionYBoost.get())
        .build()
    );

    private final Setting<Boolean> lockPitch = sgGeneral.add(new BoolSetting.Builder()
        .name("lock-pitch")
        .description("Whether to lock your pitch when bounce is enabled.")
        .defaultValue(true)
        .visible(bounce::get)
        .build()
    );

    private final Setting<Double> pitch = sgGeneral.add(new DoubleSetting.Builder()
        .name("pitch")
        .description("The pitch to set when bounce is enabled.")
        .defaultValue(90.0)
        .sliderRange(-90, 90)
        .visible(() -> bounce.get() && lockPitch.get())
        .build()
    );

    private final Setting<Boolean> lockYaw = sgGeneral.add(new BoolSetting.Builder()
        .name("lock-yaw")
        .description("Whether to lock your yaw when bounce is enabled.")
        .defaultValue(false)
        .visible(bounce::get)
        .build()
    );

    private final Setting<Boolean> useCustomYaw = sgGeneral.add(new BoolSetting.Builder()
        .name("use-custom-yaw")
        .description("Enable this if you want to use a yaw that isn't a factor of 45. WARNING: This effects the baritone goal for obstacle passer, use the default Rotations module if you only want a different yawlock.")
        .defaultValue(false)
        .visible(bounce::get)
        .build()
    );

    private final Setting<Double> yaw = sgGeneral.add(new DoubleSetting.Builder()
        .name("yaw")
        .description("The yaw to set when bounce is enabled. This is auto set to the closest 45 deg angle to you unless Use Custom Yaw is enabled. WARNING: This effects the baritone goal for obstacle passer, use the default Rotations module if you only want a different yawlock.")
        .defaultValue(0.0)
        .sliderRange(0, 359)
        .visible(() -> bounce.get() && useCustomYaw.get())
        .build()
    );

    private final Setting<Boolean> highwayObstaclePasser = sgObstaclePasser.add(new BoolSetting.Builder()
        .name("highway-obstacle-passer")
        .description("Uses baritone to pass obstacles.")
        .defaultValue(false)
        .visible(bounce::get)
        .build()
    );

    private final Setting<Boolean> useCustomStartPos = sgObstaclePasser.add(new BoolSetting.Builder()
        .name("use-custom-start-position")
        .description("Enable and set this ONLY if you are on a ringroad or don't want to be locked to a highway. Otherwise (0, 0) is the start position and will be automatically used.")
        .defaultValue(false)
        .visible(() -> bounce.get() && highwayObstaclePasser.get())
        .build()
    );

    private final Setting<BlockPos> startPos = sgObstaclePasser.add(new BlockPosSetting.Builder()
        .name("start-position")
        .description("The start position to use when using a custom start position.")
        .defaultValue(new BlockPos(0, 0, 0))
        .visible(() -> bounce.get() && highwayObstaclePasser.get() && useCustomStartPos.get())
        .build()
    );

    private final Setting<Boolean> awayFromStartPos = sgObstaclePasser.add(new BoolSetting.Builder()
        .name("away-from-start-position")
        .description("If true, will go away from the start position instead of towards it. The start pos is (0,0) if it is not set to a custom start pos.")
        .defaultValue(true)
        .visible(() -> bounce.get() && highwayObstaclePasser.get())
        .build()
    );

    private final Setting<Double> distance = sgObstaclePasser.add(new DoubleSetting.Builder()
        .name("distance")
        .description("The distance to set the baritone goal for path realignment.")
        .defaultValue(10.0)
        .visible(() -> bounce.get() && highwayObstaclePasser.get())
        .build()
    );

    private final Setting<Integer> targetY = sgObstaclePasser.add(new IntSetting.Builder()
        .name("y-level")
        .description("The Y level to bounce at. This must be correct or bounce will not start properly.")
        .defaultValue(120)
        .visible(() -> bounce.get() && highwayObstaclePasser.get())
        .build()
    );

    private final Setting<Boolean> avoidPortalTraps = sgObstaclePasser.add(new BoolSetting.Builder()
        .name("avoid-portal-traps")
        .description("Will attempt to detect portal traps on chunk load and avoid them.")
        .defaultValue(false)
        .visible(() -> bounce.get() && highwayObstaclePasser.get())
        .build()
    );

    private final Setting<Double> portalAvoidDistance = sgObstaclePasser.add(new DoubleSetting.Builder()
        .name("portal-avoid-distance")
        .description("The distance to a portal trap where the obstacle passer will takeover and go around it.")
        .defaultValue(20.0)
        .min(0)
        .sliderMax(50)
        .visible(() -> bounce.get() && highwayObstaclePasser.get() && avoidPortalTraps.get())
        .build()
    );

    private final Setting<Integer> portalScanWidth = sgObstaclePasser.add(new IntSetting.Builder()
        .name("portal-scan-width")
        .description("The width on the axis of the highway that will be scanned for portal traps.")
        .defaultValue(5)
        .min(3)
        .sliderMax(10)
        .visible(() -> bounce.get() && highwayObstaclePasser.get() && avoidPortalTraps.get())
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

    private boolean startSprinting;
    private BlockPos portalTrap;
    private boolean paused;
    private boolean elytraToggled;
    private Vec3 lastPos;
    private Vec3 lastUnstuckPos;
    private int stuckTimer;
    private BlockPos tempPath;
    private boolean waitingForChunksToLoad;
    private boolean warnedNoBaritone;

    // Farthest the obstacle passer will search for a realignment goal (5 chunks).
    private static final double MAX_GOAL_DISTANCE = 16 * 5;

    public ElytraFly() {
        super(Categories.Movement, "elytra-fly", "Elytra fly with some more features.");
    }

    // Swaps the worn chestplate with an elytra from the inventory, or vice versa.
    private void swapChest() {
        boolean wearingElytra = mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.ELYTRA;
        FindItemResult result = wearingElytra
            ? InvUtils.find(stack -> stack.getItem() != Items.ELYTRA && stack.has(DataComponents.EQUIPPABLE) && stack.get(DataComponents.EQUIPPABLE).slot() == EquipmentSlot.CHEST)
            : InvUtils.find(Items.ELYTRA);
        if (result.found()) InvUtils.move().from(result.slot()).toArmor(2);
    }

    @Override
    public void onActivate() {
        if (mc.player == null || mc.player.getAbilities().mayfly) return;

        startSprinting = mc.player.isSprinting();
        tempPath = null;
        portalTrap = null;
        paused = false;
        waitingForChunksToLoad = false;
        elytraToggled = false;
        warnedNoBaritone = false;
        lastPos = mc.player.position();
        lastUnstuckPos = mc.player.position();
        stuckTimer = 0;

        if (!bounce.get() || mc.player.position().multiply(1, 0, 1).length() < 100) return;

        if (baritoneReady() && BaritoneAPI.getProvider().getPrimaryBaritone().getElytraProcess().currentDestination() == null) {
            BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoal(null);
        }

        if (!useCustomStartPos.get()) startPos.set(new BlockPos(0, 0, 0));
        if (useCustomYaw.get()) return;

        // Near the start pos the highway angle is unreliable, so snap the
        // player's own yaw to the nearest 45-degree axis instead.
        if (mc.player.blockPosition().distSqr(startPos.get()) < 10_000 || !highwayObstaclePasser.get()) {
            yaw.set(angleOnAxis(mc.player.getYRot()));
        } else {
            BlockPos direction = mc.player.blockPosition().subtract(startPos.get());
            double angle = Math.toDegrees(Math.atan2(-direction.getX(), direction.getZ()));
            double snapped = angleOnAxis(angle);
            if (!awayFromStartPos.get()) snapped += 180;
            yaw.set(snapped);
        }
    }

    @Override
    public void onDeactivate() {
        if (mc.player == null) return;

        if (bounce.get() && baritoneReady()
            && BaritoneAPI.getProvider().getPrimaryBaritone().getElytraProcess().currentDestination() == null) {
            BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoal(null);
        }

        mc.player.setSprinting(startSprinting);

        if (toggleElytra.get() && !fakeFly.get()
            && !mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem().toString().contains("chestplate")) {
            swapChest();
        }
    }

    /** True while the module should be driving flight (not paused for Baritone). */
    public boolean enabled() {
        return isActive() && !paused && mc.player != null
            && (fakeFly.get() || mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.ELYTRA);
    }

    /** Used by the pose/glide mixins so fake-fly renders as fall-flying. */
    public boolean canPacketEfly() {
        return isActive() && fakeFly.get() && mc.player != null && !mc.player.onGround()
            && InvUtils.findInHotbar(Items.ELYTRA).found();
    }

    public boolean bounceActive() {
        return isActive() && bounce.get();
    }

    /** Re-sends the start-flying packet when a bounce landing ends the glide. */
    public boolean recastElytra() {
        if (mc.player == null || !enabled()) return false;
        sendStartFlyingPacket();
        return true;
    }

    private boolean baritoneReady() {
        if (BaritoneUtils.IS_AVAILABLE) return true;
        if (highwayObstaclePasser.get() && !warnedNoBaritone) {
            warnedNoBaritone = true;
            warning("Highway obstacle passer needs Baritone, which is not loaded. Bounce will run without it.");
        }
        return false;
    }

    @EventHandler
    private void onReceivePacket(PacketEvent.Receive event) {
        // Keep the inventory screen from closing mid fake-fly swap.
        if (event.packet instanceof ClientboundContainerClosePacket) event.cancel();
    }

    @EventHandler
    private void onPlayerMove(PlayerMoveEvent event) {
        if (mc.player == null || event.type != MoverType.SELF) return;
        if (!enabled() || !bounce.get() || !motionYBoost.get()) return;
        if (onlyWhileColliding.get() && !mc.player.horizontalCollision) return;

        if (lastPos != null && mc.player.onGround() && mc.player.isSprinting()) {
            double speedBps = mc.player.position().subtract(lastPos).multiply(20, 0, 20).length();
            Timer timer = Modules.get().get(Timer.class);
            if (timer != null && timer.isActive()) speedBps *= timer.getMultiplier();

            if (speedBps < speed.get()) {
                if (speedBps > 20 || tunnelBounce.get()) ((IVec3) event.movement).meteor$setY(0);
                Vec3 velocity = mc.player.getDeltaMovement();
                mc.player.setDeltaMovement(velocity.x, 0.0, velocity.z);
            }
        }

        lastPos = mc.player.position();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.player.getAbilities().mayfly) return;

        if (toggleElytra.get() && !fakeFly.get() && !elytraToggled) {
            if (mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() != Items.ELYTRA) swapChest();
            else elytraToggled = true;
        }

        if (enabled()) mc.player.setSprinting(true);

        if (bounce.get()) tickBounce();

        if (!enabled()) return;
        if (fakeFly.get()) tickFakeFly();
        else sendStartFlyingPacket();
    }

    private void tickBounce() {
        boolean passer = highwayObstaclePasser.get() && baritoneReady();

        if (tempPath != null) {
            if (mc.player.blockPosition().distSqr(tempPath) < 500) {
                tempPath = null;
                if (passer) BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoal(null);
            } else {
                if (passer) BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(tempPath));
                return;
            }
        }

        // While Baritone is walking us back onto the highway, don't fight it.
        if (passer && BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().getGoal() != null) return;

        if (mc.player.distanceToSqr(lastUnstuckPos) < 25) stuckTimer++;
        else {
            stuckTimer = 0;
            lastUnstuckPos = mc.player.position();
        }

        boolean offHighway = passer
            && mc.player.position().length() > 100 // ignore queue coordinates right after joining
            && (mc.player.getY() < targetY.get() || mc.player.getY() > targetY.get() + 2
                || (mc.player.horizontalCollision && !mc.player.minorHorizontalCollision)
                || (portalTrap != null && portalTrap.distSqr(mc.player.blockPosition()) < portalAvoidDistance.get() * portalAvoidDistance.get())
                || waitingForChunksToLoad
                || stuckTimer > 50);

        if (offHighway) {
            waitingForChunksToLoad = false;
            paused = true;
            BlockPos goal = mc.player.blockPosition();
            double searchDistance = distance.get();

            if (portalTrap != null) {
                searchDistance += mc.player.position().distanceTo(portalTrap.getCenter());
                portalTrap = null;
                info("Pathing around portal.");
            }

            // Walk the goal farther along the highway line until it sits on
            // solid ground with air above and no portal in the way.
            while (true) {
                if (searchDistance > MAX_GOAL_DISTANCE) {
                    tempPath = goal;
                    BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(goal));
                    return;
                }

                Vec3 direction = yawToDirection(yaw.get());
                Vec3 fromStart = mc.player.position().subtract(startPos.get().getCenter());
                double along = fromStart.multiply(new Vec3(1, 0, 1)).dot(direction);
                Vec3 onLine = startPos.get().getCenter().add(direction.scale(along));
                Vec3 candidate = onLine.add(direction.scale(searchDistance));
                goal = new BlockPos((int) Math.floor(candidate.x), targetY.get(), (int) Math.floor(candidate.z));
                searchDistance++;

                // Unloaded chunks read as void air; wait for them instead of pathing blind.
                if (mc.level.getBlockState(goal).getBlock() == Blocks.VOID_AIR) {
                    waitingForChunksToLoad = true;
                    return;
                }

                if (mc.level.getBlockState(goal.below()).isRedstoneConductor(mc.level, goal.below())
                    && mc.level.getBlockState(goal).getBlock() != Blocks.NETHER_PORTAL
                    && mc.level.getBlockState(goal).isAir()) break;
            }

            BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(goal));
            return;
        }

        paused = false;
        if (!enabled()) return;

        if (!fakeFly.get() && mc.player.onGround()
            && (!motionYBoost.get() || Utils.getPlayerSpeed().multiply(1, 0, 1).length() < speed.get())) {
            mc.player.jumpFromGround();
        }

        if (lockYaw.get()) mc.player.setYRot(yaw.get().floatValue());
        if (lockPitch.get()) mc.player.setXRot(pitch.get().floatValue());
    }

    private void tickFakeFly() {
        FindItemResult elytra = InvUtils.findInHotbar(Items.ELYTRA);
        if (!elytra.found()) return;

        // Briefly swap the hotbar elytra into the chest slot server-side,
        // start gliding, then swap back so the chestplate stays worn.
        swapChestSlotWithHotbar(elytra.slot());
        sendStartFlyingPacket();

        if (bounce.get() && mc.player.onGround()
            && (!motionYBoost.get() || Utils.getPlayerSpeed().multiply(1, 0, 1).length() < speed.get())) {
            mc.player.jumpFromGround();
        }

        swapChestSlotWithHotbar(elytra.slot());
    }

    private void swapChestSlotWithHotbar(int hotbarSlot) {
        ItemStack chestItem = mc.player.getInventory().getItem(38);
        ItemStack hotbarItem = mc.player.getInventory().getItem(hotbarSlot);

        Int2ObjectMap<HashedStack> changedSlots = new Int2ObjectOpenHashMap<>();
        changedSlots.put(6, HashedStack.create(hotbarItem, mc.getConnection().decoratedHashOpsGenenerator()));
        changedSlots.put(hotbarSlot + 36, HashedStack.create(chestItem, mc.getConnection().decoratedHashOpsGenenerator()));

        mc.player.connection.send(new ServerboundContainerClickPacket(
            mc.player.containerMenu.containerId,
            mc.player.containerMenu.getStateId(),
            (short) 6,
            (byte) hotbarSlot,
            ContainerInput.SWAP,
            changedSlots,
            HashedStack.EMPTY
        ));
    }

    private void sendStartFlyingPacket() {
        if (mc.player == null) return;
        mc.player.connection.send(new ServerboundPlayerCommandPacket(
            mc.player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
    }

    private static final List<Identifier> EQUIP_SOUNDS = List.of(
        Identifier.parse("minecraft:item.armor.equip_generic"),
        Identifier.parse("minecraft:item.armor.equip_netherite"),
        Identifier.parse("minecraft:item.armor.equip_elytra"),
        Identifier.parse("minecraft:item.armor.equip_diamond"),
        Identifier.parse("minecraft:item.armor.equip_gold"),
        Identifier.parse("minecraft:item.armor.equip_iron"),
        Identifier.parse("minecraft:item.armor.equip_chain"),
        Identifier.parse("minecraft:item.armor.equip_leather"),
        Identifier.parse("minecraft:item.elytra.flying")
    );

    @EventHandler
    private void onPlaySound(PlaySoundEvent event) {
        if (!fakeFly.get()) return;
        if (EQUIP_SOUNDS.contains(event.sound.getIdentifier())) event.cancel();
    }

    @EventHandler
    private void onChunkData(ChunkDataEvent event) {
        if (!avoidPortalTraps.get() || !highwayObstaclePasser.get() || mc.player == null || mc.level == null) return;

        ChunkPos chunkPos = event.chunk().getPos();
        BlockPos center = chunkPos.getMiddleBlockPosition(targetY.get());
        Vec3 direction = yawToDirection(yaw.get());

        // Only scan chunks that sit on (or near) the highway line.
        if (distanceToLine(Vec3.atLowerCornerOf(center), direction, mc.player.position()) > 21) return;

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = targetY.get(); y < targetY.get() + 3; y++) {
                    BlockPos pos = new BlockPos(chunkPos.x() * 16 + x, y, chunkPos.z() * 16 + z);
                    if (distanceToLine(Vec3.atLowerCornerOf(pos), direction, mc.player.position()) > portalScanWidth.get()) continue;
                    if (mc.level.getBlockState(pos).getBlock() != Blocks.NETHER_PORTAL) continue;

                    // A portal backed by a solid block (or another portal) is a trap.
                    BlockPos behind = new BlockPos(
                        (int) Math.floor(pos.getX() + direction.x), pos.getY(),
                        (int) Math.floor(pos.getZ() + direction.z));
                    boolean backed = mc.level.getBlockState(behind).isRedstoneConductor(mc.level, behind)
                        || mc.level.getBlockState(behind).getBlock() == Blocks.NETHER_PORTAL;
                    if (!backed) continue;

                    if (portalTrap == null
                        || (portalTrap.distSqr(behind) > 100
                            && mc.player.blockPosition().distSqr(behind) < mc.player.blockPosition().distSqr(portalTrap))) {
                        portalTrap = behind;
                    }
                }
            }
        }
    }

    // --- small geometry helpers (original) ---

    private static Vec3 yawToDirection(double yawDegrees) {
        double radians = Math.toRadians(yawDegrees);
        return new Vec3(-Math.sin(radians), 0, Math.cos(radians));
    }

    private static double angleOnAxis(double yawDegrees) {
        double normalized = yawDegrees % 360;
        if (normalized < 0) normalized += 360;
        return Math.round(normalized / 45.0) * 45;
    }

    private static double distanceToLine(Vec3 point, Vec3 direction, Vec3 linePoint) {
        Vec3 flatPoint = point.multiply(1, 0, 1);
        Vec3 flatLinePoint = linePoint.multiply(1, 0, 1);
        Vec3 flatDirection = direction.multiply(1, 0, 1);
        Vec3 offset = flatPoint.subtract(flatLinePoint);
        Vec3 projection = flatDirection.scale(offset.dot(flatDirection) / flatDirection.lengthSqr());
        return offset.subtract(projection).length();
    }
}
