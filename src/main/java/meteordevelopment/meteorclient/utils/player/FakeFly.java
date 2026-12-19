/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Chestplate fake-fly behavior inspired by ElytraFlyPlusPlus from Jeff
 * (miles352/meteor-stashhunting-addon). Jeff ships no license file, so this
 * is an original reimplementation of the observed behavior, credited to
 * miles352. Shared by ElytraFly and ControlFly. See README-BAILEY.md.
 */

package meteordevelopment.meteorclient.utils.player;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** Chestplate fake-fly: briefly swap a hotbar elytra into the chest slot
 *  server-side, start gliding, then swap back so the chestplate stays worn
 *  and the elytra takes almost no durability damage. */
public final class FakeFly {
    private static final Minecraft mc = Minecraft.getInstance();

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

    private FakeFly() {}

    public static boolean hasHotbarElytra() {
        return mc.player != null && InvUtils.findInHotbar(Items.ELYTRA).found();
    }

    /** One fake-fly tick: swap elytra in, start flying, swap back.
     *  Returns false if no elytra is in the hotbar. */
    public static boolean tick() {
        if (mc.player == null) return false;
        FindItemResult elytra = InvUtils.findInHotbar(Items.ELYTRA);
        if (!elytra.found()) return false;

        swapChestSlotWithHotbar(elytra.slot());
        sendStartFlyingPacket();
        swapChestSlotWithHotbar(elytra.slot());
        return true;
    }

    public static void sendStartFlyingPacket() {
        if (mc.player == null) return;
        mc.player.connection.send(new ServerboundPlayerCommandPacket(
            mc.player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
    }

    public static boolean isEquipSound(Identifier id) {
        return EQUIP_SOUNDS.contains(id);
    }

    private static void swapChestSlotWithHotbar(int hotbarSlot) {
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
}
