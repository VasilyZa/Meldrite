package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;

/** Packet aliases shared by the old CraftBukkit scoreboard/NMS paths. */
public final class LegacyScoreboardPacketAliasesMixin {
    private LegacyScoreboardPacketAliasesMixin() {}

    @Mixin(ClientboundSetDisplayObjectivePacket.class)
    public abstract static class Display {
        public int b() { return ((ClientboundSetDisplayObjectivePacket) (Object) this).getSlot(); }
        public String e() { return ((ClientboundSetDisplayObjectivePacket) (Object) this).getObjectiveName(); }
    }

    @Mixin(ClientboundSetObjectivePacket.class)
    public abstract static class Objective {
        public String b() { return ((ClientboundSetObjectivePacket) (Object) this).getObjectiveName(); }
        public int f() { return ((ClientboundSetObjectivePacket) (Object) this).getMethod(); }
    }

    @Mixin(ClientboundPlayerInfoRemovePacket.class)
    public abstract static class Remove {
        public List<UUID> b() { return ((ClientboundPlayerInfoRemovePacket) (Object) this).profileIds(); }
    }

    @Mixin(ClientboundSetPlayerTeamPacket.class)
    public abstract static class Team {
        public ClientboundSetPlayerTeamPacket.Action e() { return ((ClientboundSetPlayerTeamPacket) (Object) this).getTeamAction(); }
        public String f() { return ((ClientboundSetPlayerTeamPacket) (Object) this).getName(); }
        public Collection<String> g() { return ((ClientboundSetPlayerTeamPacket) (Object) this).getPlayers(); }
        public Optional<ClientboundSetPlayerTeamPacket.Parameters> h() { return ((ClientboundSetPlayerTeamPacket) (Object) this).getParameters(); }
        public ClientboundSetPlayerTeamPacket.Action b() { return ((ClientboundSetPlayerTeamPacket) (Object) this).getPlayerAction(); }
    }
}
