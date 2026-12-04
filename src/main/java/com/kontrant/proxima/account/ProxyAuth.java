package com.kontrant.proxima.account;

import java.net.Authenticator;
import java.net.InetAddress;
import java.net.PasswordAuthentication;
import java.util.Locale;

/**
 * Answers the JDK's SOCKS5 username/password question (Mojang session/join, Microsoft login) with the matching saved
 * proxy. Other questions go to the authenticator that was installed before.
 */
final class ProxyAuth extends Authenticator {
    /** The proxy a request of this mod on this thread goes through; it wins over a lookup by address. */
    private static final ThreadLocal<ProxyEntry> CURRENT = new ThreadLocal<>();

    interface IoSupplier<T> {
        T get() throws java.io.IOException;
    }

    private final Authenticator previous;

    /** Runs {@code body} with {@code proxy}'s login used for SOCKS questions on this thread. */
    static <T> T with(ProxyEntry proxy, IoSupplier<T> body) throws java.io.IOException {
        ProxyEntry before = push(proxy);
        try {
            return body.get();
        } finally {
            pop(before);
        }
    }

    /** Makes {@code proxy} this thread's proxy; returns the previous one for {@link #pop}. */
    static ProxyEntry push(ProxyEntry proxy) {
        ProxyEntry before = CURRENT.get();
        CURRENT.set(proxy);
        return before;
    }

    static void pop(ProxyEntry before) {
        if (before == null) CURRENT.remove();
        else CURRENT.set(before);
    }

    private ProxyAuth(Authenticator previous) {
        this.previous = previous;
    }

    static void install() {
        Authenticator current = Authenticator.getDefault();
        if (!(current instanceof ProxyAuth)) Authenticator.setDefault(new ProxyAuth(current));
    }

    @Override
    protected PasswordAuthentication getPasswordAuthentication() {
        String protocol = getRequestingProtocol();
        if (protocol != null && protocol.toUpperCase(Locale.ROOT).startsWith("SOCKS")) {
            ProxyEntry proxy = find(getRequestingHost(), getRequestingSite(), getRequestingPort());
            if (proxy != null && proxy.hasLogin()) {
                return new PasswordAuthentication(proxy.username, proxy.password.toCharArray());
            }
        }
        if (previous == null) return null;
        return previous.requestPasswordAuthenticationInstance(getRequestingHost(), getRequestingSite(),
                getRequestingPort(), protocol, getRequestingPrompt(), getRequestingScheme(), getRequestingURL(),
                getRequestorType());
    }

    private static ProxyEntry find(String host, InetAddress site, int port) {
        AccountManager manager = AccountManager.get();
        ProxyRoute session = manager.route();
        return choose(manager.proxies(), CURRENT.get(), session.kind() == ProxyRoute.Kind.PROXY ? session.proxy() : null,
                host, site, port);
    }

    /**
     * The saved proxy whose login answers a SOCKS question for {@code host:port}. Several saved proxies can share one
     * address with different usernames (one VPS, several users), so: the proxy of this mod's own request on this
     * thread first, then the only proxy with that address, then the current session's proxy (the game's own Mojang
     * requests). If it is still ambiguous, nobody is answered: a refused login, never someone else's credentials.
     */
    static ProxyEntry choose(java.util.List<ProxyEntry> proxies, ProxyEntry current, ProxyEntry session,
                             String host, InetAddress site, int port) {
        if (current != null && current.port == port && matches(current, host, site)) return current;
        ProxyEntry only = null;
        int found = 0;
        for (ProxyEntry proxy : proxies) {
            if (proxy.port != port || !matches(proxy, host, site)) continue;
            found++;
            only = proxy;
        }
        if (found == 1) return only;
        if (found > 1 && session != null && session.port == port && matches(session, host, site)) {
            for (ProxyEntry proxy : proxies) {
                if (proxy.name.equals(session.name)) return proxy;
            }
        }
        return null;
    }

    /** Same proxy address; never triggers a reverse DNS lookup. */
    static boolean matches(ProxyEntry proxy, String host, InetAddress site) {
        if (proxy.host.equalsIgnoreCase(host)) return true;
        return site != null && proxy.host.equals(site.getHostAddress());
    }
}
