package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

/** The config plugin binds each constant-specific includes method to native Mod categories and items. */
@Mixin(targets = {
        "org.bukkit.enchantments.EnchantmentTarget$1",
        "org.bukkit.enchantments.EnchantmentTarget$2",
        "org.bukkit.enchantments.EnchantmentTarget$3",
        "org.bukkit.enchantments.EnchantmentTarget$4",
        "org.bukkit.enchantments.EnchantmentTarget$5",
        "org.bukkit.enchantments.EnchantmentTarget$6",
        "org.bukkit.enchantments.EnchantmentTarget$7",
        "org.bukkit.enchantments.EnchantmentTarget$8",
        "org.bukkit.enchantments.EnchantmentTarget$9",
        "org.bukkit.enchantments.EnchantmentTarget$10",
        "org.bukkit.enchantments.EnchantmentTarget$11",
        "org.bukkit.enchantments.EnchantmentTarget$12",
        "org.bukkit.enchantments.EnchantmentTarget$13",
        "org.bukkit.enchantments.EnchantmentTarget$14",
        "org.bukkit.enchantments.EnchantmentTarget$15"
}, remap = false)
public abstract class NativeEnchantmentTargetMixin { }
