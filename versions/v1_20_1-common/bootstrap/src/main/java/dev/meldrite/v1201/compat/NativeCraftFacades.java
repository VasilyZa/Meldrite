package dev.meldrite.v1201.compat;

import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.bridge.NativeWorldPort;

public final class NativeCraftFacades {
    private NativeCraftFacades() {}
    public static void install(FacadeContext context, NativeEntityPort entities, NativeWorldPort worlds) {
        context.installCreators(
                delegate -> {
                    net.minecraft.world.entity.Entity nativeEntity = entities.require(delegate.identity().handle());
                    return cached(nativeEntity, context, () -> create(nativeEntity, delegate, context, entities));
                },
                delegate -> cached(entities.require(delegate.identity().handle()), context,
                        () -> new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer(delegate, context, entities)),
                delegate -> new org.bukkit.craftbukkit.v1_20_R1.CraftWorld(delegate, context, worlds));
        context.installBlockCreator(delegate -> new org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock(delegate, context, worlds));
        NativeEntityExtensions.bind(context, entities);
    }
    static org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity create(net.minecraft.world.entity.Entity nativeEntity,
            dev.meldrite.craft.EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) {
        if (nativeEntity instanceof net.minecraft.world.entity.decoration.ArmorStand) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftArmorStand(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.item.ItemEntity) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftItem(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.ChestBoat) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftChestBoat(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.Boat) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftBoat(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.MinecartChest) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMinecartChest(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.MinecartHopper) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMinecartHopper(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.MinecartFurnace) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMinecartFurnace(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.MinecartTNT) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMinecartTNT(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.MinecartCommandBlock) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMinecartCommand(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.MinecartSpawner) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMinecartMobSpawner(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart minecart) return minecart.getMinecartType() == net.minecraft.world.entity.vehicle.AbstractMinecart.Type.RIDEABLE
                ? new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMinecartRideable(delegate, context, entities)
                : new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMinecart(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.CaveSpider) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftCaveSpider(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Spider) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSpider(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Blaze) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftBlaze(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Silverfish) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSilverfish(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Giant) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftGiant(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.item.FallingBlockEntity) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftFallingBlock(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.ExperienceOrb) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftExperienceOrb(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.item.PrimedTnt) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTNTPrimed(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.boss.EnderDragonPart) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEnderDragonPart(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEnderDragon(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.boss.wither.WitherBoss) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftWither(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Creeper) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftCreeper(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.MagmaCube) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMagmaCube(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Slime) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSlime(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.ElderGuardian) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftElderGuardian(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Guardian) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftGuardian(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Phantom) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPhantom(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Ghast) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftGhast(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.EnderMan) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEnderman(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.warden.Warden) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftWarden(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.hoglin.Hoglin) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftHoglin(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.piglin.Piglin) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPiglin(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.piglin.PiglinBrute) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPiglinBrute(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Endermite) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEndermite(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.allay.Allay) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAllay(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.ambient.Bat) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftBat(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.npc.Villager) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftVillager(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.npc.WanderingTrader) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftWanderingTrader(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Zoglin) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftZoglin(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.ZombieVillager) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftVillagerZombie(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Husk) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftHusk(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Drowned) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftDrowned(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.ZombifiedPiglin) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPigZombie(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Zombie) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftZombie(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.WitherSkeleton) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftWitherSkeleton(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Stray) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftStray(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Skeleton) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSkeleton(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.AbstractSkeleton) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAbstractSkeleton(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Vex) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftVex(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Evoker) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEvoker(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Illusioner) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftIllusioner(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Pillager) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPillager(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Vindicator) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftVindicator(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Ravager) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftRavager(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Witch) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftWitch(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.IronGolem) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftIronGolem(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.SnowGolem) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSnowman(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Shulker) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftShulker(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Cod) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftCod(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.frog.Tadpole) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTadpole(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Salmon) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSalmon(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.TropicalFish) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTropicalFish(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Pufferfish) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPufferFish(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.GlowSquid) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftGlowSquid(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Squid) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSquid(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Dolphin) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftDolphin(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.AbstractSchoolingFish) return new io.papermc.paper.entity.PaperSchoolableFish(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.AbstractFish) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftFish(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.WaterAnimal) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftWaterMob(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Chicken) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftChicken(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.MushroomCow) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMushroomCow(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.PolarBear) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPolarBear(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.Strider) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftStrider(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Cow) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftCow(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Pig) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPig(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Sheep) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSheep(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Wolf) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftWolf(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Cat) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftCat(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Ocelot) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftOcelot(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Parrot) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftParrot(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Rabbit) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftRabbit(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Panda) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPanda(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Fox) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftFox(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Bee) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftBee(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.goat.Goat) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftGoat(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.axolotl.Axolotl) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAxolotl(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.frog.Frog) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftFrog(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Turtle) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTurtle(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.sniffer.Sniffer) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSniffer(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.TraderLlama) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTraderLlama(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.Llama) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftLlama(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.Horse) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftHorse(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.Donkey) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftDonkey(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.Mule) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMule(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.SkeletonHorse) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSkeletonHorse(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.ZombieHorse) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftZombieHorse(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.camel.Camel) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftCamel(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.AbstractChestedHorse) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftChestedHorse(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.horse.AbstractHorse) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAbstractHorse(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.TamableAnimal) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTameableAnimal(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.npc.AbstractVillager) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAbstractVillager(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPiglinAbstract(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.ambient.AmbientCreature) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAmbient(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.FlyingMob) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftFlying(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.Animal) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAnimals(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.AgeableMob) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAgeable(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.animal.AbstractGolem) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftGolem(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.PathfinderMob) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftCreature(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.Mob) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMob(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.ShulkerBullet) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftShulkerBullet(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.LlamaSpit) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftLlamaSpit(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.DragonFireball) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftDragonFireball(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.SmallFireball) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSmallFireball(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.WitherSkull) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftWitherSkull(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.LargeFireball) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftLargeFireball(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.ThrownTrident) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTrident(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.SpectralArrow) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSpectralArrow(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.FireworkRocketEntity) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftFirework(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.FishingHook) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftFishHook(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.ThrownPotion potion) {
            var item = potion.getItem().getItem();
            if (item == net.minecraft.world.item.Items.LINGERING_POTION) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftLingeringPotion(delegate, context, entities);
            if (item == net.minecraft.world.item.Items.SPLASH_POTION) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSplashPotion(delegate, context, entities);
            return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftThrownPotion(delegate, context, entities);
        }
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.Snowball) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftSnowball(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.ThrownEgg) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEgg(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.ThrownEnderpearl) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEnderPearl(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.ThrownExperienceBottle) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftThrownExpBottle(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.Arrow) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTippedArrow(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.Display.BlockDisplay) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftBlockDisplay(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.Display.ItemDisplay) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftItemDisplay(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.Display.TextDisplay) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftTextDisplay(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.Interaction) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftInteraction(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.decoration.GlowItemFrame) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftGlowItemFrame(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.decoration.ItemFrame) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftItemFrame(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.decoration.Painting) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftPainting(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.decoration.LeashFenceKnotEntity) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftLeash(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.Marker) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftMarker(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.AreaEffectCloud) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftAreaEffectCloud(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.EvokerFangs) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEvokerFangs(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.LightningBolt) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftLightningStrike(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.Display) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftDisplay(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.decoration.HangingEntity) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftHanging(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEnderCrystal(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.EyeOfEnder) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEnderSignal(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.projectile.Projectile) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftProjectile(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.player.Player) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftHumanEntity(delegate, context, entities);
        if (nativeEntity instanceof net.minecraft.world.entity.LivingEntity) return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftLivingEntity(delegate, context, entities);
        return new org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity(delegate, context, entities);
    }

    private static org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity cached(net.minecraft.world.entity.Entity nativeEntity,
            FacadeContext context, java.util.function.Supplier<org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity> creator) {
        var state = NativeEntityExtensions.state(nativeEntity);
        var existing = state.meldrite$getCachedBukkitEntity();
        if (existing != null && existing.meldrite$isCurrentFor(context, nativeEntity)) return existing;
        var entity = creator.get();
        state.meldrite$setCachedBukkitEntity(entity);
        return entity;
    }
}
