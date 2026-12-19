package dev.sluice.api;

/** Base interface for all Sluice extensions. Loaded via ServiceLoader or jar manifest. */
public interface SluiceExtension {
    /** Called once when the extension is loaded. */
    void initialize(SluiceApi api);

    /** Display name for the extension. */
    String name();

    /** Called when the extension is unloaded. */
    default void unload() { }
}
