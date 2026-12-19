package dev.sluice.core.http;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CookieJarTest {

    @Test void storeAndRetrieveCookie() {
        CookieJar jar = new CookieJar();
        jar.store("example.com", "sid=abc123; Path=/; HttpOnly");
        List<CookieJar.StoredCookie> cookies = jar.getCookies("example.com", "/", false);
        assertEquals(1, cookies.size());
        assertEquals("sid", cookies.get(0).name());
        assertEquals("abc123", cookies.get(0).value());
    }

    @Test void cookieMatchesSubdomain() {
        CookieJar jar = new CookieJar();
        jar.store("example.com", "token=xyz; Domain=example.com; Path=/");
        List<CookieJar.StoredCookie> cookies = jar.getCookies("sub.example.com", "/", false);
        assertEquals(1, cookies.size());
    }

    @Test void secureCookieNotReturnedForInsecure() {
        CookieJar jar = new CookieJar();
        jar.store("example.com", "sec=val; Secure; Path=/");
        assertTrue(jar.getCookies("example.com", "/", false).isEmpty());
        assertEquals(1, jar.getCookies("example.com", "/", true).size());
    }

    @Test void cookieHeaderFormatted() {
        CookieJar jar = new CookieJar();
        jar.store("example.com", "a=1; Path=/");
        jar.store("example.com", "b=2; Path=/");
        String header = jar.cookieHeader("example.com", "/", false);
        assertTrue(header.contains("a=1"));
        assertTrue(header.contains("b=2"));
        assertTrue(header.contains("; "));
    }

    @Test void clearRemovesAll() {
        CookieJar jar = new CookieJar();
        jar.store("example.com", "a=1; Path=/");
        jar.store("other.com", "b=2; Path=/");
        assertEquals(2, jar.size());
        jar.clear();
        assertEquals(0, jar.size());
    }

    @Test void cookieUpdatedOnDuplicate() {
        CookieJar jar = new CookieJar();
        jar.store("example.com", "sid=old; Path=/");
        jar.store("example.com", "sid=new; Path=/");
        List<CookieJar.StoredCookie> cookies = jar.getCookies("example.com", "/", false);
        assertEquals(1, cookies.size());
        assertEquals("new", cookies.get(0).value());
    }

    @Test void pathScopeRespected() {
        CookieJar jar = new CookieJar();
        jar.store("example.com", "tok=val; Path=/api");
        assertTrue(jar.getCookies("example.com", "/api/users", false).size() > 0);
        assertTrue(jar.getCookies("example.com", "/other", false).isEmpty());
    }
}
