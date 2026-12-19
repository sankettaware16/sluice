package dev.sluice.core.msg;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Ordered, case-preserving, duplicate-allowing header list with case-insensitive lookup. */
public record HttpHeaders(List<Header> entries) {
    public record Header(String name, String value) { }

    public static final HttpHeaders EMPTY = new HttpHeaders(List.of());

    public HttpHeaders { entries = List.copyOf(entries); }

    public Optional<String> first(String name) {
        for (Header h : entries) if (h.name().equalsIgnoreCase(name)) return Optional.of(h.value());
        return Optional.empty();
    }

    public List<String> all(String name) {
        List<String> out = new ArrayList<>();
        for (Header h : entries) if (h.name().equalsIgnoreCase(name)) out.add(h.value());
        return out;
    }

    public HttpHeaders add(String name, String value) {
        List<Header> l = new ArrayList<>(entries);
        l.add(new Header(name, value));
        return new HttpHeaders(l);
    }

    /** Replaces the first occurrence in place (keeping position), removes later duplicates, or appends. */
    public HttpHeaders set(String name, String value) {
        List<Header> l = new ArrayList<>();
        boolean done = false;
        for (Header h : entries) {
            if (h.name().equalsIgnoreCase(name)) {
                if (!done) { l.add(new Header(h.name(), value)); done = true; }
            } else l.add(h);
        }
        if (!done) l.add(new Header(name, value));
        return new HttpHeaders(l);
    }

    public HttpHeaders remove(String name) {
        return new HttpHeaders(entries.stream().filter(h -> !h.name().equalsIgnoreCase(name)).toList());
    }
}
