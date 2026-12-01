package dev.meldrite.v1201.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ChatType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** The native dynamic chat registry lets unchanged clients render plugin-formatted signed chat without another prefix. */
public final class NativeChatTypes {
    public static final ResourceKey<ChatType> RAW = ResourceKey.create(Registries.CHAT_TYPE, new ResourceLocation("meldrite", "raw"));
    private NativeChatTypes() { }

}
