package dev.sluice.core;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** In-process publish/subscribe bus; components talk through it, never by direct reference. */
public final class EventBus {
    private final Map<Class<?>, List<Consumer<Object>>> handlers = new ConcurrentHashMap<>();

    /** Registers a handler; the returned action removes it again. */
    public <T> Runnable subscribe(Class<T> type, Consumer<? super T> handler) {
        Consumer<Object> wrapper = e -> handler.accept(type.cast(e));
        handlers.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>()).add(wrapper);
        return () -> handlers.get(type).remove(wrapper);
    }

    /** Delivers to handlers of the event's class and its supertypes; a failing handler does not block others. */
    public void publish(Object event) {
        handlers.forEach((type, list) -> {
            if (type.isInstance(event)) {
                for (Consumer<Object> h : list) {
                    try { h.accept(event); } catch (RuntimeException ignored) { }
                }
            }
        });
    }
}
