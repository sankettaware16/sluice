package dev.sluice.core.proxy;

import java.util.List;
import java.util.regex.Pattern;

/** Include/exclude scope; exclude wins; an empty include list means nothing is in scope. */
public final class PatternScope implements ScopeMatcher {
    /** Any null/zero field matches everything. host is a regex, path a prefix. */
    public record Rule(String scheme, Pattern host, int port, String pathPrefix) {
        boolean matches(String s, String h, int p, String path) {
            return (scheme == null || scheme.equalsIgnoreCase(s))
                && (host == null || host.matcher(h).matches())
                && (port == 0 || port == p)
                && (pathPrefix == null || path.startsWith(pathPrefix));
        }
    }

    private final List<Rule> include;
    private final List<Rule> exclude;

    public PatternScope(List<Rule> include, List<Rule> exclude) {
        this.include = List.copyOf(include);
        this.exclude = List.copyOf(exclude);
    }

    public List<Rule> include() { return include; }
    public List<Rule> exclude() { return exclude; }

    @Override public boolean inScope(String scheme, String host, int port, String path) {
        for (Rule r : exclude) if (r.matches(scheme, host, port, path)) return false;
        for (Rule r : include) if (r.matches(scheme, host, port, path)) return true;
        return false;
    }
}
