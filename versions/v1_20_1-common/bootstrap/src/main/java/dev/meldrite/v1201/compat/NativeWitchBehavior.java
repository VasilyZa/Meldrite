package dev.meldrite.v1201.compat;

import dev.meldrite.v1201.hook.WitchEntityPaperAccessMixin;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Witch;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;

public final class NativeWitchBehavior {
    private NativeWitchBehavior() {}
    public static net.minecraft.world.item.ItemStack prepare(Witch witch, net.minecraft.world.item.ItemStack potion) {
        return CraftItemStack.asNMSCopy(com.destroystokyo.paper.event.entity.WitchReadyPotionEvent.process(
                (org.bukkit.entity.Witch) NativeEntityExtensions.bukkit(witch), CraftItemStack.asCraftMirror(potion)));
    }
    public static java.util.List<net.minecraft.world.effect.MobEffectInstance> consume(Witch witch, net.minecraft.world.item.ItemStack potion) {
        var event = new com.destroystokyo.paper.event.entity.WitchConsumePotionEvent(
                (org.bukkit.entity.Witch) NativeEntityExtensions.bukkit(witch), CraftItemStack.asCraftMirror(potion));
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled() ? java.util.List.of() : net.minecraft.world.item.alchemy.PotionUtils.getMobEffects(CraftItemStack.asNMSCopy(event.getPotion()));
    }
    public static void drink(Witch witch, org.bukkit.inventory.ItemStack potion) {
        NativeEntityExtensions.requireThread(witch);
        var ready = com.destroystokyo.paper.event.entity.WitchReadyPotionEvent.process(
                (org.bukkit.entity.Witch) NativeEntityExtensions.bukkit(witch), potion);
        witch.setItemSlot(EquipmentSlot.MAINHAND, CraftItemStack.asNMSCopy(ready));
        ((WitchEntityPaperAccessMixin) witch).meldrite$setDrinkTimeLeft(witch.getMainHandItem().getUseDuration());
        witch.setUsingItem(true);
        if (!witch.isSilent()) witch.level().playSound(null, witch.getX(), witch.getY(), witch.getZ(), SoundEvents.WITCH_DRINK,
                witch.getSoundSource(), 1, .8f + witch.getRandom().nextFloat() * .4f);
        var speed = witch.getAttribute(Attributes.MOVEMENT_SPEED);
        var penalty = WitchEntityPaperAccessMixin.meldrite$drinkingSpeedPenalty();
        speed.removeModifier(penalty); speed.addTransientModifier(penalty);
    }
    public static void attack(Witch witch, net.minecraft.world.entity.LivingEntity target) {
        NativeEntityExtensions.requireThread(witch);
        if (witch.isDrinkingPotion()) return;
        var velocity = target.getDeltaMovement();
        double dx = target.getX() + velocity.x - witch.getX();
        double dy = target.getEyeY() - 1.100000023841858 - witch.getY();
        double dz = target.getZ() + velocity.z - witch.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        var potion = net.minecraft.world.item.alchemy.Potions.HARMING;
        if (target instanceof net.minecraft.world.entity.raid.Raider) {
            potion = target.getHealth() <= 4 ? net.minecraft.world.item.alchemy.Potions.HEALING : net.minecraft.world.item.alchemy.Potions.REGENERATION;
            witch.setTarget(null);
        } else if (distance >= 8 && !target.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN)) {
            potion = net.minecraft.world.item.alchemy.Potions.SLOWNESS;
        } else if (target.getHealth() >= 8 && !target.hasEffect(net.minecraft.world.effect.MobEffects.POISON)) {
            potion = net.minecraft.world.item.alchemy.Potions.POISON;
        } else if (distance <= 3 && !target.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS) && witch.getRandom().nextFloat() < .25f) {
            potion = net.minecraft.world.item.alchemy.Potions.WEAKNESS;
        }
        var stack = net.minecraft.world.item.alchemy.PotionUtils.setPotion(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SPLASH_POTION), potion);
        var event = new com.destroystokyo.paper.event.entity.WitchThrowPotionEvent((org.bukkit.entity.Witch) NativeEntityExtensions.bukkit(witch),
                (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(target), CraftItemStack.asCraftMirror(stack));
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;
        var projectile = new net.minecraft.world.entity.projectile.ThrownPotion(witch.level(), witch);
        projectile.setItem(CraftItemStack.asNMSCopy(event.getPotion()));
        projectile.setXRot(projectile.getXRot() + 20);
        projectile.shoot(dx, dy + distance * .2, dz, .75f, 8);
        if (!witch.isSilent()) witch.level().playSound(null, witch.getX(), witch.getY(), witch.getZ(), SoundEvents.WITCH_THROW,
                witch.getSoundSource(), 1, .8f + witch.getRandom().nextFloat() * .4f);
        witch.level().addFreshEntity(projectile);
    }
}
