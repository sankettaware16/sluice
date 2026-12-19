package dev.sluice.core;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Two-scope settings: a project value overrides the user value for the same key. */
public final class Settings {
    private final Map<String, String> user = new ConcurrentHashMap<>();
    private final Map<String, String> project = new ConcurrentHashMap<>();

    public void setUser(String key, String value) { user.put(key, value); }
    public void setProject(String key, String value) { project.put(key, value); }
    public void clearProjectOverride(String key) { project.remove(key); }

    public Optional<String> get(String key) {
        String p = project.get(key);
        return Optional.ofNullable(p != null ? p : user.get(key));
    }
}
