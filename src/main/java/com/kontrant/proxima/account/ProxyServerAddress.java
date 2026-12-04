package com.kontrant.proxima.account;

import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;

/**
 * Target of a proxied connection. By default the name goes to the proxy unresolved, so the proxy does the DNS lookup
 * (remote DNS). With {@link ProxyEntry#localDns} (for IPv4-only proxies that fail when a name resolves to IPv6) the
 * host is resolved here and its IPv4 address is sent instead. The host name stays attached (handshake, messages).
 */
public record ProxyServerAddress(String host, int port, Inet4Address ipv4) implements ResolvedServerAddress {
    private static final java.util.regex.Pattern IPV4 =
            java.util.regex.Pattern.compile("(25[0-5]|2[0-4][0-9]|1?[0-9]?[0-9])([.](25[0-5]|2[0-4][0-9]|1?[0-9]?[0-9])){3}");

    /** The target as this proxy should get it: an IPv4 literal as is, a name resolved here only with localDns. */
    public static ProxyServerAddress forProxy(String host, int port, ProxyEntry proxy) {
        if (IPV4.matcher(host).matches()) {
            try {
                // A literal never triggers a DNS lookup.
                return new ProxyServerAddress(host, port, (Inet4Address) InetAddress.getByName(host));
            } catch (UnknownHostException | ClassCastException error) {
                return new ProxyServerAddress(host, port, null);
            }
        }
        if (proxy != null && proxy.localDns) return of(host, port);
        return new ProxyServerAddress(host, port, null);
    }

    public static ProxyServerAddress of(String host, int port) {
        try {
            return new ProxyServerAddress(host, port, firstIpv4(InetAddress.getAllByName(host)));
        } catch (UnknownHostException error) {
            return new ProxyServerAddress(host, port, null);
        }
    }

    static Inet4Address firstIpv4(InetAddress[] addresses) {
        for (InetAddress address : addresses) {
            if (address instanceof Inet4Address ipv4) return ipv4;
        }
        return null;
    }

    @Override
    public String getHostName() {
        return host;
    }

    @Override
    public String getHostIp() {
        return ipv4 == null ? host : ipv4.getHostAddress();
    }

    @Override
    public int getPort() {
        return port;
    }

    @Override
    public InetSocketAddress asInetSocketAddress() {
        if (ipv4 == null) return InetSocketAddress.createUnresolved(host, port);
        try {
            return new InetSocketAddress(InetAddress.getByAddress(host, ipv4.getAddress()), port);
        } catch (UnknownHostException error) {
            return new InetSocketAddress(ipv4, port);
        }
    }
}
