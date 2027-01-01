package dev.meldrite.v1201.hook;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(PlayerList.class)
public interface PlayerManagerDataAccess {
    @Accessor("playerIo") PlayerDataStorage meldrite$saveHandler();
    @Accessor("playersByUUID") Map<UUID, ServerPlayer> meldrite$playersByUuid();
}
