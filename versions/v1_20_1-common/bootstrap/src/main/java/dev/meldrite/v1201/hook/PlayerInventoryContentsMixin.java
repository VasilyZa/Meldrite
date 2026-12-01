package dev.meldrite.v1201.hook;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import dev.meldrite.v1201.bridge.PlayerInventoryViewersAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** CraftBukkit container access: snapshot the container while retaining native item references. */
@Mixin(Inventory.class)
public abstract class PlayerInventoryContentsMixin implements PlayerInventoryViewersAccess {
    @Shadow @Final public NonNullList<ItemStack> items;
    @Shadow @Final public NonNullList<ItemStack> armor;
    @Shadow @Final public NonNullList<ItemStack> offhand;
    @Shadow @Final private List<NonNullList<ItemStack>> compartments;
    private final List<Player> meldrite$viewers = new ArrayList<>();

    public List<ItemStack> getContents() {
        var contents = new ArrayList<ItemStack>(items.size() + armor.size() + offhand.size());
        for (var compartment : compartments) contents.addAll(compartment);
        return contents;
    }

    public List<ItemStack> getArmorContents() { return armor; }

    @Override
    public List<Player> meldrite$getViewers() { return List.copyOf(meldrite$viewers); }

    public void onOpen(Player player) {
        if (player != null && !meldrite$viewers.contains(player)) meldrite$viewers.add(player);
    }

    public void onClose(Player player) { meldrite$viewers.remove(player); }
}
