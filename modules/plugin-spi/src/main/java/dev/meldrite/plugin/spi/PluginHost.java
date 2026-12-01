package dev.meldrite.plugin.spi;
/** Profile-owned callbacks; the common controller commits states only after they succeed. */
public interface PluginHost extends AutoCloseable {
    PluginIdentity identity();
    PluginScope scope();
    /** Supply the activation scope before enable callbacks register resources. */
    default PluginScope prepareEnable() {
        PluginScope scope = scope();
        if (scope.isClosed()) throw new IllegalStateException("PLUGIN_SCOPE_CLOSED: " + identity().id());
        return scope;
    }
    /** Release the loaded host when it is unloaded or has failed permanently. */
    @Override default void close() throws Exception { scope().close(); }
    default java.util.Optional<Throwable> preparationFailure(){return java.util.Optional.empty();}
    void construct() throws Exception;
    void load() throws Exception;
    void enable() throws Exception;
    void disable() throws Exception;
}
