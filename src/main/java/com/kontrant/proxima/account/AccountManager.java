package com.kontrant.proxima.account;

import com.kontrant.proxima.ProximaClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerRedirectHandler;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Accounts and proxies of this game folder, the connection route of the current session, login and switching. */
public final class AccountManager {
    /** Proxy tests always ping this server. */
    public static final String TEST_SERVER = "hypixel.net";
    private static final String PROXY_MOD_ID = "proxyserverupdated";
    private static final String PROXY_MOD_CLASS = "ru.fiw.proxyserver.ProxyServer";
    private static AccountManager instance;

    private final AccountStore store = new AccountStore(AccountStore.globalDirectory());
    private final Map<String, ProxyProbe.Result> testResults = new ConcurrentHashMap<>();
    private final Set<String> testing = ConcurrentHashMap.newKeySet();
    /** Route key whose Mojang services are in the game; null until the first connect (launcher session, direct). */
    private volatile String appliedKey;
    private volatile boolean busy;

    private AccountManager() {
        store.load();
        store.resealIfNeeded();
        if (!encrypted()) {
            ProximaClient.LOGGER.warn("Accounts: no encryption key could be created; tokens are stored as plain text.");
        }
    }

    public static synchronized AccountManager get() {
        if (instance == null) instance = new AccountManager();
        return instance;
    }

    public static void init() {
        get();
        ProxyAuth.install();
    }

    public List<AccountEntry> accounts() {
        return store.accounts();
    }

    public List<ProxyEntry> proxies() {
        return store.proxies();
    }

    public boolean encrypted() {
        return SecretBox.method() != SecretBox.Method.PLAIN;
    }

    public boolean busy() {
        return busy;
    }

    /**
     * ProxyServerUpdated adds its own SOCKS handler only while its proxy is switched on. When its state cannot be read
     * it counts as on (fail-closed).
     */
    public static boolean otherProxyOn() {
        if (!FabricLoader.getInstance().isModLoaded(PROXY_MOD_ID)) return false;
        try {
            return Class.forName(PROXY_MOD_CLASS).getField("proxyEnabled").getBoolean(null);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return true;
        }
    }

    /** Route of the session that is in the game right now (also after another mod switched it). */
    public ProxyRoute route() {
        return ProxyRoute.decide(store.accounts(), store.proxies(),
                Minecraft.getInstance().getUser().getProfileId(), otherProxyOn());
    }

    public ProxyRoute route(AccountEntry account) {
        return ProxyRoute.decide(account, store.proxies(), otherProxyOn());
    }

    /**
     * Route for downloading this account's face: its own proxy, or direct when it has none (an account that is not in
     * the list uses the current session's route). Null when that route is blocked, so nothing is fetched.
     */
    public SkinLookup.Route skinRoute(java.util.UUID uuid) {
        AccountEntry account = store.account(uuid);
        ProxyRoute route = account == null ? route() : route(account);
        return switch (route.kind()) {
            case BLOCKED -> null;
            case DIRECT -> new SkinLookup.Route(Minecraft.getInstance().getProxy(), null);
            case PROXY -> new SkinLookup.Route(new java.net.Proxy(java.net.Proxy.Type.SOCKS,
                    new java.net.InetSocketAddress(route.proxy().host, route.proxy().port)), route.proxy().copy());
        };
    }

    public AccountEntry current() {
        return store.account(Minecraft.getInstance().getUser().getProfileId());
    }

    public int accountsUsing(String proxyName) {
        int count = 0;
        for (AccountEntry account : store.accounts()) {
            if (proxyName.equals(account.proxy)) count++;
        }
        return count;
    }

    /** "Account: name · Proxy: vps-1" for the title and multiplayer screens. */
    public String statusLine() {
        User user = Minecraft.getInstance().getUser();
        ProxyRoute route = route();
        String proxy = switch (route.kind()) {
            case PROXY -> route.proxy().name;
            case BLOCKED -> "BLOCKED";
            case DIRECT -> current() == null ? "direct (not in the list)" : "direct";
        };
        return "Account: " + user.getName() + " · Proxy: " + proxy;
    }

    /** Account/proxy pair whose first manual join was confirmed in this game session. */
    private volatile String confirmedJoinKey;

    /** True before the first manual join of the current account/proxy pair (a blocked route is refused anyway). */
    public boolean needsJoinConfirm() {
        ProxyRoute route = route();
        if (route.kind() == ProxyRoute.Kind.BLOCKED) return false;
        return !route.key(Minecraft.getInstance().getUser().getProfileId()).equals(confirmedJoinKey);
    }

    public void confirmJoin() {
        confirmedJoinKey = route().key(Minecraft.getInstance().getUser().getProfileId());
    }

    /** "1.2.3.4:1080 (proxy 1)" or "direct (no proxy)" for the join banner. */
    public String usingLine() {
        ProxyRoute route = route();
        return route.kind() == ProxyRoute.Kind.PROXY ? route.proxy().address() + " (" + route.proxy().name + ")"
                : "direct (no proxy)";
    }

    /**
     * Called before every server connection on the render thread. Returns the reason when the connection must not
     * happen; otherwise makes sure the Mojang services use the session's proxy.
     */
    public String prepareConnect(Minecraft client) {
        User user = client.getUser();
        ProxyRoute route = route();
        if (route.kind() == ProxyRoute.Kind.BLOCKED) return route.error();
        String key = route.key(user.getProfileId());
        if (key.equals(appliedKey)) return null;
        if (appliedKey == null && route.kind() == ProxyRoute.Kind.DIRECT) {
            appliedKey = key;
            return null;
        }
        SessionSwitcher.apply(client, user, route);
        appliedKey = key;
        return null;
    }

    // Every change first picks up what other instances saved, then writes the shared files.

    public void setProxy(AccountEntry account, String proxyName) {
        String value = proxyName == null ? "" : proxyName;
        store.reloadIfChanged(true);
        AccountEntry stored = store.account(account.uuid);
        if (stored != null) stored.proxy = value;
        account.proxy = value;
        store.save();
    }

    public void moveAccount(java.util.UUID uuid, int index) {
        store.reloadIfChanged(true);
        store.moveAccount(uuid, index);
        store.save();
    }

    public void removeAccount(AccountEntry account) {
        store.reloadIfChanged(true);
        store.removeAccount(account.uuid);
        store.save();
    }

    public void putProxy(String oldName, ProxyEntry proxy) {
        store.reloadIfChanged(true);
        store.putProxy(oldName, proxy);
        if (oldName != null) testResults.remove(oldName);
        testResults.remove(proxy.name);
        store.save();
    }

    public void removeProxy(String name) {
        store.reloadIfChanged(true);
        store.removeProxy(name);
        testResults.remove(name);
        store.save();
    }

    public ProxyEntry proxy(String name) {
        return store.proxy(name);
    }

    // ---- proxy test ------------------------------------------------------------------------------

    public void test(String proxyName) {
        ProxyEntry proxy = store.proxy(proxyName);
        if (proxy == null || !testing.add(proxyName)) return;
        String server = TEST_SERVER;
        CompletableFuture.runAsync(() -> {
            try {
                // Same target as a join: SRV record first (hypixel.net -> mc.hypixel.net), then as the proxy gets it.
                ServerAddress typed = ServerAddress.parseString(server);
                ServerAddress target = ServerRedirectHandler.createDnsSrvRedirectHandler().lookupRedirect(typed).orElse(typed);
                ProxyServerAddress address = ProxyServerAddress.forProxy(target.getHost(), target.getPort(), proxy);
                ProxyProbe.Result result = ProxyProbe.test(proxy.copy(), address.host(), address.ipv4(), address.port());
                testResults.put(proxyName, result);
                if (result.ok()) {
                    ProximaClient.LOGGER.info("Accounts: proxy test {} -> {}: works, exit {} , {} ms", proxyName, server,
                            result.exitIp() == null ? "unreadable" : result.exitIp(), result.pingMillis());
                } else {
                    ProximaClient.LOGGER.warn("Accounts: proxy test {} -> {} failed: {}", proxyName, server, result.error());
                }
            } finally {
                testing.remove(proxyName);
            }
        }, Util.nonCriticalIoPool());
    }

    public boolean testing(String proxyName) {
        return testing.contains(proxyName);
    }

    public ProxyProbe.Result testResult(String proxyName) {
        return testResults.get(proxyName);
    }

    // ---- login and switching ---------------------------------------------------------------------

    /** A running device-code login; the GUI polls its fields every frame. */
    public static final class LoginTask {
        public volatile String link;
        public volatile String code;
        public volatile String error;
        public volatile AccountEntry added;
        public volatile boolean finished;
        private Thread thread;
        private boolean cancelled;

        public synchronized void cancel() {
            cancelled = true;
            if (thread != null) thread.interrupt();
        }

        /**
         * Saves the result unless the task was cancelled. Cancelling and saving share one lock, so a login that finishes
         * at the moment Cancel is clicked is either saved before the click or not at all.
         */
        synchronized boolean commit(Runnable save) {
            if (cancelled) return false;
            save.run();
            return true;
        }

        synchronized void start(Thread worker) {
            thread = worker;
            worker.setDaemon(true);
            worker.start();
        }
    }

    /** Starts a device-code login whose Microsoft/Xbox/Mojang requests go through {@code proxyName} (empty: direct). */
    public LoginTask startLogin(String proxyName) {
        LoginTask task = new LoginTask();
        String chosen = proxyName == null ? "" : proxyName;
        ProxyEntry proxy = chosen.isEmpty() ? null : store.proxy(chosen);
        if (!chosen.isEmpty() && proxy == null) {
            task.error = "The selected proxy was not found.";
            task.finished = true;
            return task;
        }
        ProxyEntry used = proxy == null ? null : proxy.copy();
        task.start(new Thread(() -> {
            try {
                AccountEntry account = MicrosoftLogin.login(used, deviceCode -> {
                    task.code = deviceCode.getUserCode();
                    task.link = deviceCode.getDirectVerificationUri();
                });
                if (!task.commit(() -> {
                    store.reloadIfChanged(true);
                    boolean isNew = store.account(account.uuid) == null;
                    AccountEntry added = store.putAccount(account);
                    if (isNew) added.proxy = chosen;
                    store.save();
                    task.added = added;
                })) {
                    task.error = "Cancelled.";
                    return;
                }
                AccountEntry saved = task.added;
                ProximaClient.LOGGER.info("Accounts: added {}", saved.name);
            } catch (Throwable error) {
                task.error = MicrosoftLogin.describe(error);
                ProximaClient.LOGGER.warn("Accounts: login failed ({})", task.error);
            } finally {
                task.finished = true;
            }
        }, "Proxima Microsoft login"));
        return task;
    }

    /**
     * Checks a pasted session token through {@code proxyName} (empty: direct) and adds or replaces its account. Polled
     * like a device-code login; the token is never logged.
     */
    public LoginTask addSession(String token, String proxyName) {
        LoginTask task = new LoginTask();
        String chosen = proxyName == null ? "" : proxyName;
        ProxyEntry proxy = chosen.isEmpty() ? null : store.proxy(chosen);
        if (!chosen.isEmpty() && proxy == null) {
            task.error = "The selected proxy was not found.";
            task.finished = true;
            return task;
        }
        if (token == null || token.isBlank()) {
            task.error = "Paste a session token first.";
            task.finished = true;
            return task;
        }
        String trimmed = token.strip();
        ProxyEntry used = proxy == null ? null : proxy.copy();
        task.start(new Thread(() -> {
            try {
                SessionToken.Profile profile = SessionToken.check(trimmed, used);
                if (Thread.currentThread().isInterrupted()) {
                    task.error = "Cancelled.";
                    return;
                }
                AccountEntry account = new AccountEntry();
                account.name = profile.name();
                account.uuid = profile.uuid();
                account.type = AccountEntry.SESSION;
                account.sessionToken = trimmed;
                if (!task.commit(() -> {
                    store.reloadIfChanged(true);
                    boolean isNew = store.account(account.uuid) == null;
                    AccountEntry added = store.putAccount(account);
                    if (isNew) added.proxy = chosen;
                    store.save();
                    task.added = added;
                })) {
                    task.error = "Cancelled.";
                    return;
                }
                AccountEntry saved = task.added;
                ProximaClient.LOGGER.info("Accounts: added {} (session token)", saved.name);
            } catch (Throwable error) {
                task.error = SessionToken.describe(error);
                ProximaClient.LOGGER.warn("Accounts: session token not added ({})", task.error);
            } finally {
                task.finished = true;
            }
        }, "Proxima session token"));
        return task;
    }

    /**
     * Logs in from a pasted Microsoft refresh token through {@code proxyName} (empty: direct) and adds or replaces the
     * normal Microsoft account it produces. Polled like a device-code login; the refresh token is never logged.
     */
    public LoginTask addRefreshToken(String refreshToken, String proxyName) {
        LoginTask task = new LoginTask();
        String chosen = proxyName == null ? "" : proxyName;
        ProxyEntry proxy = chosen.isEmpty() ? null : store.proxy(chosen);
        if (!chosen.isEmpty() && proxy == null) {
            task.error = "The selected proxy was not found.";
            task.finished = true;
            return task;
        }
        if (refreshToken == null || refreshToken.isBlank()) {
            task.error = "Paste a refresh token first.";
            task.finished = true;
            return task;
        }
        String trimmed = refreshToken.strip();
        ProxyEntry used = proxy == null ? null : proxy.copy();
        task.start(new Thread(() -> {
            try {
                AccountEntry account = MicrosoftLogin.loginWithRefreshToken(used, trimmed);
                if (Thread.currentThread().isInterrupted()) {
                    task.error = "Cancelled.";
                    return;
                }
                if (!task.commit(() -> {
                    store.reloadIfChanged(true);
                    boolean isNew = store.account(account.uuid) == null;
                    AccountEntry added = store.putAccount(account);
                    if (isNew) added.proxy = chosen;
                    store.save();
                    task.added = added;
                })) {
                    task.error = "Cancelled.";
                    return;
                }
                AccountEntry saved = task.added;
                ProximaClient.LOGGER.info("Accounts: added {} (refresh token)", saved.name);
            } catch (Throwable error) {
                task.error = MicrosoftLogin.describe(error);
                ProximaClient.LOGGER.warn("Accounts: refresh token not added ({})", task.error);
            } finally {
                task.finished = true;
            }
        }, "Proxima refresh token"));
        return task;
    }

    /**
     * Logs in with the account (tokens refreshed through its proxy when needed). {@code done} gets null on success or
     * the reason, on the render thread.
     */
    public void switchTo(AccountEntry account, Consumer<String> done) {
        run(account, false, true, done);
    }

    /** Forces a token refresh; the session is replaced too when it is the current account and not in a world. */
    public void refresh(AccountEntry account, Consumer<String> done) {
        run(account, true, false, done);
    }

    private void run(AccountEntry account, boolean force, boolean switchSession, Consumer<String> done) {
        Minecraft client = Minecraft.getInstance();
        ProxyRoute route = route(account);
        if (route.kind() == ProxyRoute.Kind.BLOCKED) {
            ProximaClient.LOGGER.warn("Accounts: {} refused. {}", account.name, route.error());
            done.accept(route.error());
            return;
        }
        if (switchSession && client.level != null) {
            ProximaClient.LOGGER.info("Accounts: switch to {} refused while in a world.", account.name);
            done.accept("Leave the server before switching accounts.");
            return;
        }
        if (busy) return;
        if (account.session()) {
            if (switchSession) useSessionToken(client, account, route, done);
            else checkSessionToken(client, account, route, done);
            return;
        }
        busy = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return MicrosoftLogin.session(account, route.proxy() == null ? null : route.proxy().copy(), force);
            } catch (java.io.IOException error) {
                throw new java.util.concurrent.CompletionException(error);
            }
        }, Util.nonCriticalIoPool()).whenComplete((user, error) -> client.execute(() -> {
            busy = false;
            // Keep the refreshed tokens even if another instance changed the files meanwhile.
            store.reloadIfChanged(true);
            store.putAccount(account);
            store.save();
            if (error != null) {
                String reason = MicrosoftLogin.describe(error);
                ProximaClient.LOGGER.warn("Accounts: login of {} failed ({})", account.name, reason);
                done.accept(reason);
                return;
            }
            boolean isCurrent = user.getProfileId().equals(client.getUser().getProfileId());
            if ((switchSession || isCurrent) && client.level == null) {
                SessionSwitcher.apply(client, user, route);
                appliedKey = route.key(user.getProfileId());
                ProximaClient.LOGGER.info("Accounts: now playing as {} ({})", user.getName(),
                        route.kind() == ProxyRoute.Kind.PROXY ? "proxy " + route.proxy().name : "direct");
            } else if (switchSession) {
                done.accept("Leave the server before switching accounts.");
                return;
            }
            done.accept(null);
        }));
    }

    /** A session account has nothing to refresh: its stored token goes into the game as is. Render thread. */
    private void useSessionToken(Minecraft client, AccountEntry account, ProxyRoute route, Consumer<String> done) {
        if (!account.canLogin()) {
            done.accept("The saved session token cannot be read; add the account again.");
            return;
        }
        User user = new User(account.name, account.uuid, account.sessionToken, Optional.empty(), Optional.empty());
        SessionSwitcher.apply(client, user, route);
        appliedKey = route.key(user.getProfileId());
        ProximaClient.LOGGER.info("Accounts: now playing as {} ({}, session token)", user.getName(),
                route.kind() == ProxyRoute.Kind.PROXY ? "proxy " + route.proxy().name : "direct");
        done.accept(null);
    }

    /** "Refresh" of a session account: asks the profile endpoint, through the account's proxy, whether the token works. */
    private void checkSessionToken(Minecraft client, AccountEntry account, ProxyRoute route, Consumer<String> done) {
        if (!account.canLogin()) {
            done.accept("The saved session token cannot be read; add the account again.");
            return;
        }
        busy = true;
        String token = account.sessionToken;
        ProxyEntry proxy = route.proxy() == null ? null : route.proxy().copy();
        CompletableFuture.supplyAsync(() -> {
            try {
                return SessionToken.check(token, proxy);
            } catch (java.io.IOException error) {
                throw new java.util.concurrent.CompletionException(error);
            }
        }, Util.nonCriticalIoPool()).whenComplete((profile, error) -> client.execute(() -> {
            busy = false;
            Throwable cause = error != null && error.getCause() != null ? error.getCause() : error;
            if (error == null) {
                account.name = profile.name();
                account.sessionExpired = false;
            } else if (cause instanceof SessionToken.Refused refused && refused.status == 401) {
                account.sessionExpired = true;
            }
            store.reloadIfChanged(true);
            store.putAccount(account);
            store.save();
            if (error != null) {
                String reason = SessionToken.describe(error);
                ProximaClient.LOGGER.warn("Accounts: session token of {} checked: {}", account.name, reason);
                done.accept(reason);
                return;
            }
            done.accept(null);
        }));
    }
}
