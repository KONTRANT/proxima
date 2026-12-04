package com.kontrant.proxima.account;

/** One SOCKS5 proxy. The password is kept decrypted in memory only. */
public final class ProxyEntry {
    public String name = "";
    public String host = "";
    public int port = 1080;
    public String username = "";
    public String password = "";
    /**
     * Resolve server names on this PC and send the proxy an IPv4 address (for IPv4-only proxies that fail on names that
     * resolve to IPv6). Off by default: the proxy resolves the name, so the lookup does not leave from this PC.
     */
    public boolean localDns;

    public ProxyEntry copy() {
        ProxyEntry copy = new ProxyEntry();
        copy.name = name;
        copy.host = host;
        copy.port = port;
        copy.username = username;
        copy.password = password;
        copy.localDns = localDns;
        return copy;
    }

    public boolean hasLogin() {
        return username != null && !username.isEmpty();
    }

    /** host:port, without credentials, safe to show and log. */
    public String address() {
        return host + ":" + port;
    }
}
