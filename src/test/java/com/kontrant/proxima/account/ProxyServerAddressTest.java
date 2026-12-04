package com.kontrant.proxima.account;

import org.junit.jupiter.api.Test;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProxyServerAddressTest {
    @Test
    void picksIpv4EvenWhenIpv6ComesFirst() throws Exception {
        InetAddress[] cloudflare = {
                InetAddress.getByName("2606:4700::6811:112a"),
                InetAddress.getByName("104.17.17.42"),
        };
        assertEquals("104.17.17.42", ProxyServerAddress.firstIpv4(cloudflare).getHostAddress());
        assertNull(ProxyServerAddress.firstIpv4(new InetAddress[]{InetAddress.getByName("2606:4700::6811:112a")}));
    }

    @Test
    void ipv4TargetKeepsTheHostNameWithoutReverseLookup() throws Exception {
        Inet4Address ip = (Inet4Address) InetAddress.getByName("172.65.197.160");
        InetSocketAddress address = new ProxyServerAddress("mc.hypixel.net", 25565, ip).asInetSocketAddress();
        assertFalse(address.isUnresolved());
        assertEquals("mc.hypixel.net", address.getHostString());
        assertEquals("172.65.197.160", address.getAddress().getHostAddress());
    }

    @Test
    void withoutIpv4TheNameGoesToTheProxy() {
        InetSocketAddress address = new ProxyServerAddress("v6only.example", 25565, null).asInetSocketAddress();
        assertTrue(address.isUnresolved());
        assertEquals("v6only.example", address.getHostString());
    }

    @Test
    void byDefaultANameIsLeftForTheProxyToResolve() {
        ProxyEntry proxy = new ProxyEntry();
        ProxyServerAddress address = ProxyServerAddress.forProxy("name-that-must-not-be-resolved.invalid", 25565, proxy);
        assertNull(address.ipv4(), "remote DNS: no local lookup");
        assertTrue(address.asInetSocketAddress().isUnresolved());
    }

    @Test
    void anIpv4LiteralIsUsedAsIs() {
        ProxyServerAddress address = ProxyServerAddress.forProxy("45.1.2.3", 25565, new ProxyEntry());
        assertEquals("45.1.2.3", address.ipv4().getHostAddress());
    }

    @Test
    void localDnsResolvesHereForIpv4OnlyProxies() {
        ProxyEntry proxy = new ProxyEntry();
        proxy.localDns = true;
        ProxyServerAddress address = ProxyServerAddress.forProxy("localhost", 25565, proxy);
        assertEquals("127.0.0.1", address.ipv4().getHostAddress());
    }
}
