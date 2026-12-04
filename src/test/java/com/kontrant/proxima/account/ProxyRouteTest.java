package com.kontrant.proxima.account;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProxyRouteTest {
    private static final UUID ALT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private static AccountEntry account(String proxy) {
        AccountEntry account = new AccountEntry();
        account.name = "Player123";
        account.uuid = ALT;
        account.proxy = proxy;
        return account;
    }

    private static ProxyEntry proxy(String name, String host, int port) {
        ProxyEntry proxy = new ProxyEntry();
        proxy.name = name;
        proxy.host = host;
        proxy.port = port;
        return proxy;
    }

    @Test
    void accountWithProxyGoesThroughIt() {
        ProxyRoute route = ProxyRoute.decide(List.of(account("vps-1")), List.of(proxy("vps-1", "45.1.2.3", 1080)), ALT, false);
        assertEquals(ProxyRoute.Kind.PROXY, route.kind());
        assertEquals("45.1.2.3:1080", route.proxy().address());
    }

    @Test
    void missingProxyBlocksInsteadOfGoingDirect() {
        ProxyRoute route = ProxyRoute.decide(List.of(account("vps-9")), List.of(proxy("vps-1", "45.1.2.3", 1080)), ALT, false);
        assertEquals(ProxyRoute.Kind.BLOCKED, route.kind());
        assertNull(route.proxy());
        assertTrue(route.error().contains("vps-9"));
    }

    @Test
    void invalidProxyAddressBlocks() {
        assertEquals(ProxyRoute.Kind.BLOCKED,
                ProxyRoute.decide(List.of(account("vps-1")), List.of(proxy("vps-1", " ", 1080)), ALT, false).kind());
        assertEquals(ProxyRoute.Kind.BLOCKED,
                ProxyRoute.decide(List.of(account("vps-1")), List.of(proxy("vps-1", "45.1.2.3", 0)), ALT, false).kind());
    }

    @Test
    void secondProxyModBlocks() {
        ProxyRoute route = ProxyRoute.decide(List.of(account("vps-1")), List.of(proxy("vps-1", "45.1.2.3", 1080)), ALT, true);
        assertEquals(ProxyRoute.Kind.BLOCKED, route.kind());
        assertTrue(route.error().contains("ProxyServerUpdated"));
    }

    @Test
    void directAccountsAndUnknownSessionsGoDirect() {
        assertSame(ProxyRoute.DIRECT, ProxyRoute.decide(List.of(account("")), List.of(), ALT, true));
        assertSame(ProxyRoute.DIRECT, ProxyRoute.decide(List.of(account("vps-1")), List.of(), OTHER, false));
    }

    @Test
    void keyChangesWithProxyAddressButNotPassword() {
        ProxyEntry first = proxy("vps-1", "45.1.2.3", 1080);
        ProxyRoute a = ProxyRoute.decide(account("vps-1"), List.of(first), false);
        ProxyEntry samePlaceNewPassword = first.copy();
        samePlaceNewPassword.password = "changed";
        ProxyRoute b = ProxyRoute.decide(account("vps-1"), List.of(samePlaceNewPassword), false);
        ProxyRoute c = ProxyRoute.decide(account("vps-1"), List.of(proxy("vps-1", "45.1.2.4", 1080)), false);
        assertEquals(a.key(ALT), b.key(ALT));
        assertNotEquals(a.key(ALT), c.key(ALT));
        assertNotEquals(a.key(ALT), a.key(OTHER));
    }
}
