package dev.meldrite.v1201.hook;

public interface ExperienceOrbEntityStateAccess extends dev.meldrite.v1201.compat.ExperienceOrbNativeAccess {
    int meldrite$getOrbAge();
    void meldrite$setOrbAge(int value);
    int meldrite$getAmount();
    void meldrite$setAmount(int value);
    java.util.UUID meldrite$getTriggerEntityId();
    void meldrite$setTriggerEntityId(java.util.UUID value);
    java.util.UUID meldrite$getSourceEntityId();
    void meldrite$setSourceEntityId(java.util.UUID value);
    org.bukkit.entity.ExperienceOrb.SpawnReason meldrite$getSpawnReason();
    void meldrite$setSpawnReason(org.bukkit.entity.ExperienceOrb.SpawnReason value);
}
