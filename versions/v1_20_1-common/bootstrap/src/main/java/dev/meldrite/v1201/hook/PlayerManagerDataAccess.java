package dev.meldrite.v1201.hook;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(PlayerList.class)
public interface PlayerManagerDataAccess {
    @Accessor("playerIo") PlayerDataStorage meldrite$saveHandler();
}
