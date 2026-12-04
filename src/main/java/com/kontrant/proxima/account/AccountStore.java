package com.kontrant.proxima.account;

import com.kontrant.proxima.ProximaClient;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * accounts.json and proxies.json in one folder shared by every game instance on this PC (see {@link #globalDirectory}).
 * Another instance may change them at any time, so they are reloaded when their timestamps change. Tokens and proxy
 * passwords are sealed with {@link SecretBox}; nothing secret is ever logged.
 */
final class AccountStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path accountsFile;
    private final Path proxiesFile;
    private final List<AccountEntry> accounts = new ArrayList<>();
    private final List<ProxyEntry> proxies = new ArrayList<>();
    private long loadedStamp;
    private long lastCheckMillis;
    /** Something was read in an older format (base64 "plain:") and should be sealed again. */
    private boolean needsReseal;

    /**
     * One folder shared by every game instance on this PC:
     * %APPDATA%\Proxima on Windows, ~/Library/Application Support/Proxima on macOS and
     * $XDG_CONFIG_HOME/proxima (default ~/.config/proxima) elsewhere.
     */
    static Path globalDirectory() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String home = System.getProperty("user.home");
        String appData = System.getenv("APPDATA");
        if (os.startsWith("windows") && appData != null && !appData.isBlank()) return Path.of(appData, "Proxima");
        if (os.startsWith("mac")) return Path.of(home, "Library", "Application Support", "Proxima");
        String xdg = System.getenv("XDG_CONFIG_HOME");
        Path config = xdg != null && !xdg.isBlank() ? Path.of(xdg) : Path.of(home, ".config");
        return config.resolve("proxima");
    }

    AccountStore(Path directory) {
        this.accountsFile = directory.resolve("accounts.json");
        this.proxiesFile = directory.resolve("proxies.json");
        SecretBox.useKeyFile(directory.resolve("secret.key"));
    }

    /** Saves once when a value was read in an older format, so it is stored encrypted from now on. */
    synchronized void resealIfNeeded() {
        if (!needsReseal) return;
        save();
        needsReseal = false;
        ProximaClient.LOGGER.info("Accounts: saved secrets were sealed again ({})", SecretBox.method());
    }

    /** Reloads when another instance saved since; checks the files at most once a second unless forced. */
    synchronized void reloadIfChanged(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastCheckMillis < 1_000L) return;
        lastCheckMillis = now;
        if (stamp() != loadedStamp) load();
    }

    private long stamp() {
        long stamp = 0L;
        for (Path file : new Path[]{accountsFile, proxiesFile}) {
            try {
                stamp = stamp * 31L + Files.getLastModifiedTime(file).toMillis() + Files.size(file);
            } catch (IOException error) {
                stamp = stamp * 31L - 1L;
            }
        }
        return stamp;
    }

    synchronized void load() {
        // A file that exists but cannot be read right now (another instance is writing it, or it is damaged) keeps
        // what is in memory; clearing here would make the next save() overwrite the file with an empty list.
        JsonObject accountsJson = read(accountsFile);
        JsonObject proxiesJson = read(proxiesFile);
        if ((accountsJson == null && Files.isRegularFile(accountsFile))
                || (proxiesJson == null && Files.isRegularFile(proxiesFile))) {
            loadedStamp = stamp(); // try again when the file changes, not every second
            return;
        }
        accounts.clear();
        proxies.clear();
        if (accountsJson != null && accountsJson.get("accounts") instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (!(element instanceof JsonObject object)) continue;
                AccountEntry account = readAccount(object);
                if (account != null) accounts.add(account);
                if (SecretBox.needsReseal(rawString(object, "auth")) || SecretBox.needsReseal(rawString(object, "token"))) {
                    needsReseal = true;
                }
            }
        }
        if (proxiesJson != null && proxiesJson.get("proxies") instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (!(element instanceof JsonObject object)) continue;
                ProxyEntry proxy = readProxy(object);
                if (proxy != null) proxies.add(proxy);
                if (SecretBox.needsReseal(rawString(object, "password"))) needsReseal = true;
            }
        }
        loadedStamp = stamp();
    }

    /** One saved proxy; null when it has no name or a field has the wrong type (a hand-edited file). */
    private static ProxyEntry readProxy(JsonObject object) {
        ProxyEntry proxy = new ProxyEntry();
        try {
            proxy.name = string(object, "name");
            proxy.host = string(object, "host");
            proxy.port = object.has("port") ? object.get("port").getAsInt() : 1080;
            proxy.username = string(object, "username");
            proxy.localDns = object.has("localDns") && object.get("localDns").getAsBoolean();
        } catch (RuntimeException error) {
            ProximaClient.LOGGER.warn("Accounts: a saved proxy cannot be read ({})", error.getClass().getSimpleName());
            return null;
        }
        try {
            proxy.password = SecretBox.open(string(object, "password"));
        } catch (IOException | RuntimeException error) {
            ProximaClient.LOGGER.warn("Accounts: password of proxy {} cannot be read; enter it again.", proxy.name);
        }
        return proxy.name.isBlank() ? null : proxy;
    }

    /** One saved account; null when its UUID is unreadable. */
    static AccountEntry readAccount(JsonObject object) {
        AccountEntry account = new AccountEntry();
        try {
            account.name = string(object, "name");
            account.uuid = UUID.fromString(string(object, "uuid"));
            account.proxy = string(object, "proxy");
            if (AccountEntry.SESSION.equals(string(object, "type"))) account.type = AccountEntry.SESSION;
            account.sessionExpired = object.has("expired") && object.get("expired").getAsBoolean();
        } catch (RuntimeException error) {
            // Unreadable UUID or a field of the wrong type (a hand-edited file): skip the entry instead of failing.
            return null;
        }
        try {
            String auth = SecretBox.open(string(object, "auth"));
            account.auth = auth.isEmpty() ? null : JsonParser.parseString(auth).getAsJsonObject();
            String token = SecretBox.open(string(object, "token"));
            account.sessionToken = token.isEmpty() ? null : token;
        } catch (IOException | RuntimeException error) {
            ProximaClient.LOGGER.warn("Accounts: saved login of {} cannot be read ({}); add the account again.",
                    account.name, error.getClass().getSimpleName());
        }
        account.tokenExpiresAt = MicrosoftLogin.tokenExpiry(account.auth);
        return account;
    }

    /** One account as saved; the login and the session token are sealed with {@code method}. */
    static JsonObject writeAccount(AccountEntry account, SecretBox.Method method) {
        JsonObject object = new JsonObject();
        object.addProperty("name", account.name);
        object.addProperty("uuid", account.uuid.toString());
        object.addProperty("proxy", account.proxy == null ? "" : account.proxy);
        object.addProperty("type", account.type);
        object.addProperty("auth", account.auth == null ? "" : SecretBox.seal(account.auth.toString(), method));
        if (account.session()) {
            object.addProperty("token", SecretBox.seal(account.sessionToken, method));
            object.addProperty("expired", account.sessionExpired);
        }
        return object;
    }

    synchronized void save() {
        SecretBox.Method method = SecretBox.method();
        String storage = switch (method) {
            case DPAPI -> "windows-dpapi";
            case AES -> "aes-gcm";
            case PLAIN -> "plain-text";
        };
        JsonObject accountsJson = new JsonObject();
        accountsJson.addProperty("storage", storage);
        JsonArray accountArray = new JsonArray();
        for (AccountEntry account : accounts) {
            accountArray.add(writeAccount(account, method));
        }
        accountsJson.add("accounts", accountArray);
        write(accountsFile, accountsJson);

        JsonObject proxiesJson = new JsonObject();
        proxiesJson.addProperty("storage", storage);
        JsonArray proxyArray = new JsonArray();
        for (ProxyEntry proxy : proxies) {
            JsonObject object = new JsonObject();
            object.addProperty("name", proxy.name);
            object.addProperty("host", proxy.host);
            object.addProperty("port", proxy.port);
            object.addProperty("username", proxy.username == null ? "" : proxy.username);
            object.addProperty("password", SecretBox.seal(proxy.password, method));
            object.addProperty("localDns", proxy.localDns);
            proxyArray.add(object);
        }
        proxiesJson.add("proxies", proxyArray);
        write(proxiesFile, proxiesJson);
        loadedStamp = stamp();
    }

    synchronized List<AccountEntry> accounts() {
        reloadIfChanged(false);
        return List.copyOf(accounts);
    }

    synchronized List<ProxyEntry> proxies() {
        reloadIfChanged(false);
        return List.copyOf(proxies);
    }

    synchronized ProxyEntry proxy(String name) {
        for (ProxyEntry proxy : proxies) {
            if (proxy.name.equals(name)) return proxy;
        }
        return null;
    }

    synchronized AccountEntry account(UUID uuid) {
        for (AccountEntry account : accounts) {
            if (account.uuid.equals(uuid)) return account;
        }
        return null;
    }

    /** Adds the account, or replaces the saved login of the same UUID (its proxy stays). */
    synchronized AccountEntry putAccount(AccountEntry added) {
        AccountEntry existing = account(added.uuid);
        if (existing == null) {
            accounts.add(added);
            return added;
        }
        existing.name = added.name;
        existing.auth = added.auth;
        existing.tokenExpiresAt = added.tokenExpiresAt;
        existing.type = added.type;
        existing.sessionToken = added.sessionToken;
        existing.sessionExpired = added.sessionExpired;
        return existing;
    }

    /** Moves the account to {@code index} in the list order (the order every list shows). */
    synchronized void moveAccount(UUID uuid, int index) {
        AccountEntry account = account(uuid);
        if (account == null) return;
        accounts.remove(account);
        accounts.add(Math.max(0, Math.min(index, accounts.size())), account);
    }

    synchronized void removeAccount(UUID uuid) {
        accounts.removeIf(account -> account.uuid.equals(uuid));
    }

    /** Saves a new proxy or replaces {@code oldName}; accounts follow a rename. */
    synchronized void putProxy(String oldName, ProxyEntry proxy) {
        proxies.removeIf(existing -> existing.name.equals(oldName) || existing.name.equals(proxy.name));
        proxies.add(proxy);
        if (oldName != null && !oldName.isEmpty() && !oldName.equals(proxy.name)) {
            for (AccountEntry account : accounts) {
                if (oldName.equals(account.proxy)) account.proxy = proxy.name;
            }
        }
    }

    /** Accounts still pointing at the deleted proxy can no longer connect (fail-closed) until another is picked. */
    synchronized void removeProxy(String name) {
        proxies.removeIf(proxy -> proxy.name.equals(name));
    }

    private static JsonObject read(Path file) {
        if (!Files.isRegularFile(file)) return null;
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException error) {
            ProximaClient.LOGGER.warn("Accounts: {} cannot be read ({})", file.getFileName(), error.getClass().getSimpleName());
            return null;
        }
    }

    private static void write(Path file, JsonObject json) {
        Path temp = null;
        try {
            Files.createDirectories(file.getParent());
            // A unique temp file: several game instances may save at the same moment.
            temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            Files.writeString(temp, GSON.toJson(json), StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException error) {
            ProximaClient.LOGGER.warn("Accounts: {} cannot be saved ({})", file.getFileName(), error.getClass().getSimpleName());
            // Do not leave a copy of the (sealed) tokens behind when the move failed.
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // Nothing more to do; the next save creates a new temp file.
                }
            }
        }
    }

    /** The raw value or null; never throws (used only to spot old formats). */
    private static String rawString(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }
}
