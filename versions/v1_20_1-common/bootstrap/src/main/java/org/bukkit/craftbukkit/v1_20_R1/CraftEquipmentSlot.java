package org.bukkit.craftbukkit.v1_20_R1;

public final class CraftEquipmentSlot {
    private CraftEquipmentSlot() { }
    public static org.bukkit.inventory.EquipmentSlot getSlot(net.minecraft.world.entity.EquipmentSlot slot) { return switch (slot) { case MAINHAND -> org.bukkit.inventory.EquipmentSlot.HAND; case OFFHAND -> org.bukkit.inventory.EquipmentSlot.OFF_HAND; default -> org.bukkit.inventory.EquipmentSlot.valueOf(slot.name()); }; }
    public static net.minecraft.world.entity.EquipmentSlot getNMS(org.bukkit.inventory.EquipmentSlot slot) { return switch (slot) { case HAND -> net.minecraft.world.entity.EquipmentSlot.MAINHAND; case OFF_HAND -> net.minecraft.world.entity.EquipmentSlot.OFFHAND; default -> net.minecraft.world.entity.EquipmentSlot.valueOf(slot.name()); }; }
    public static org.bukkit.inventory.EquipmentSlot getHand(net.minecraft.world.InteractionHand hand) { return hand == net.minecraft.world.InteractionHand.MAIN_HAND ? org.bukkit.inventory.EquipmentSlot.HAND : org.bukkit.inventory.EquipmentSlot.OFF_HAND; }
    public static net.minecraft.world.InteractionHand getHand(org.bukkit.inventory.EquipmentSlot hand) { return switch (hand) { case HAND -> net.minecraft.world.InteractionHand.MAIN_HAND; case OFF_HAND -> net.minecraft.world.InteractionHand.OFF_HAND; default -> throw new IllegalArgumentException("Equipment slot is not a hand: " + hand); }; }
}
