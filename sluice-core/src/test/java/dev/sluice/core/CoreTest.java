package dev.sluice.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoreTest {
    @Test void busDeliversToMatchingTypeAndUnsubscribes() {
        EventBus bus = new EventBus();
        List<String> seen = new ArrayList<>();
        Runnable off = bus.subscribe(String.class, seen::add);
        bus.publish("a"); bus.publish(1);
        off.run(); bus.publish("b");
        assertEquals(List.of("a"), seen);
    }

    @Test void failingHandlerDoesNotBlockOthers() {
        EventBus bus = new EventBus();
        List<String> seen = new ArrayList<>();
        bus.subscribe(String.class, s -> { throw new IllegalStateException(); });
        bus.subscribe(String.class, seen::add);
        bus.publish("x");
        assertEquals(List.of("x"), seen);
    }

    @Test void projectOverridesUser() {
        Settings s = new Settings();
        s.setUser("k", "u");
        assertEquals("u", s.get("k").orElseThrow());
        s.setProject("k", "p");
        assertEquals("p", s.get("k").orElseThrow());
        s.clearProjectOverride("k");
        assertEquals("u", s.get("k").orElseThrow());
        assertTrue(s.get("none").isEmpty());
    }
}
