package com.kontrant.proxima.account;

import java.util.List;
import java.util.UUID;

/**
 * How the current session may connect. An account with a proxy goes only through that proxy: when the proxy is missing
 * or cannot be used the route is BLOCKED and nothing connects (fail-closed), never directly.
 */
public record ProxyRoute(Kind kind, ProxyEntry proxy, String error) {
    public enum Kind { DIRECT, PROXY, BLOCKED }

    public static final ProxyRoute DIRECT = new ProxyRoute(Kind.DIRECT, null, null);

    static ProxyRoute decide(List<AccountEntry> accounts, List<ProxyEntry> proxies, UUID session, boolean otherProxyOn) {
        AccountEntry account = null;
        for (AccountEntry candidate : accounts) {
            if (candidate.uuid.equals(session)) account = candidate;
        }
        return decide(account, proxies, otherProxyOn);
    }

    /**
     * Route for one account; null (not in the list) or no proxy means direct. {@code otherProxyOn}: ProxyServerUpdated
     * would add its own proxy to the same connection.
     */
    static ProxyRoute decide(AccountEntry account, List<ProxyEntry> proxies, boolean otherProxyOn) {
        if (account == null || account.direct()) return DIRECT;
        ProxyEntry proxy = null;
        for (ProxyEntry candidate : proxies) {
            if (candidate.name.equals(account.proxy)) proxy = candidate;
        }
        if (proxy == null) {
            return blocked("The proxy \"" + account.proxy + "\" of " + account.name
                    + " no longer exists. Pick one in Accounts > Matching.");
        }
        if (proxy.host == null || proxy.host.isBlank() || proxy.port < 1 || proxy.port > 65535) {
            return blocked("The proxy \"" + proxy.name + "\" has an invalid address.");
        }
        if (otherProxyOn) {
            return blocked("ProxyServerUpdated's proxy is on; two proxies would be chained. Turn it off with its Proxy "
                    + "button on the multiplayer screen, remove the mod, or set " + account.name + " to direct.");
        }
        return new ProxyRoute(Kind.PROXY, proxy, null);
    }

    private static ProxyRoute blocked(String error) {
        return new ProxyRoute(Kind.BLOCKED, null, "Not connected: " + error);
    }

    /** Changes when the session would have to go through a different proxy (the password is looked up live). */
    String key(UUID session) {
        return session + "|" + kind + (proxy == null ? "" : "|" + proxy.address() + "|" + proxy.username);
    }
}
