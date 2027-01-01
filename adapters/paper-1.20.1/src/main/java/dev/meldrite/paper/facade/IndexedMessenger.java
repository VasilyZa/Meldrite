package dev.meldrite.paper.facade;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.messaging.PluginMessageListenerRegistration;
import org.bukkit.plugin.messaging.StandardMessenger;

/** Publish only channel names. Looking up listener registrations can invoke plugin hashCode on Netty. */
public final class IndexedMessenger extends StandardMessenger {
    private record Snapshot(Set<String> channels) { }
    private final AtomicReference<Snapshot> incoming = new AtomicReference<>(new Snapshot(Set.of()));

    public boolean hasIncomingChannel(String wireChannel) {
        // StandardMessenger normalizes the name twice during dispatch, including the BungeeCord alias.
        return incoming.get().channels().contains(wireChannel);
    }

    private void publish() {
        // StandardMessenger takes its incoming lock while copying keys. Re-read on a competing
        // publication so an older copy cannot overwrite a newer one, even across an empty set.
        Snapshot previous;
        do {
            previous = incoming.get();
        } while (!incoming.compareAndSet(previous, new Snapshot(super.getIncomingChannels())));
    }

    @Override public PluginMessageListenerRegistration registerIncomingPluginChannel(
            Plugin plugin, String channel, PluginMessageListener listener) {
        try { return super.registerIncomingPluginChannel(plugin, channel, listener); }
        finally { publish(); }
    }

    @Override public void unregisterIncomingPluginChannel(Plugin plugin, String channel, PluginMessageListener listener) {
        try { super.unregisterIncomingPluginChannel(plugin, channel, listener); }
        finally { publish(); }
    }

    @Override public void unregisterIncomingPluginChannel(Plugin plugin, String channel) {
        try { super.unregisterIncomingPluginChannel(plugin, channel); }
        finally { publish(); }
    }

    @Override public void unregisterIncomingPluginChannel(Plugin plugin) {
        try { super.unregisterIncomingPluginChannel(plugin); }
        finally { publish(); }
    }
}
