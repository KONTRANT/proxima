package com.kontrant.proxima.account;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ProxyAuthTest {
    private static ProxyEntry proxy(String name, String user) {
        ProxyEntry proxy = new ProxyEntry();
        proxy.name = name;
        proxy.host = "45.1.2.3";
        proxy.port = 1080;
        proxy.username = user;
        proxy.password = name + "-pass";
        return proxy;
    }

    @Test
    void theOnlyProxyOnThatAddressAnswers() {
        ProxyEntry a = proxy("a", "alice");
        assertSame(a, ProxyAuth.choose(List.of(a), null, null, "45.1.2.3", null, 1080));
        assertNull(ProxyAuth.choose(List.of(a), null, null, "45.1.2.3", null, 1081));
    }

    @Test
    void sameAddressDifferentUsersUsesTheRequestsOwnProxy() {
        ProxyEntry a = proxy("a", "alice");
        ProxyEntry b = proxy("b", "bob");
        assertSame(b, ProxyAuth.choose(List.of(a, b), b, null, "45.1.2.3", null, 1080));
        assertSame(a, ProxyAuth.choose(List.of(a, b), a, null, "45.1.2.3", null, 1080));
    }

    @Test
    void sameAddressFallsBackToTheSessionsProxy() {
        ProxyEntry a = proxy("a", "alice");
        ProxyEntry b = proxy("b", "bob");
        assertSame(b, ProxyAuth.choose(List.of(a, b), null, b.copy(), "45.1.2.3", null, 1080));
    }

    @Test
    void ambiguousAddressAnswersNobodyInsteadOfGuessing() {
        ProxyEntry a = proxy("a", "alice");
        ProxyEntry b = proxy("b", "bob");
        assertNull(ProxyAuth.choose(List.of(a, b), null, null, "45.1.2.3", null, 1080));
    }
}
