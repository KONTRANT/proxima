package com.kontrant.proxima.account;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountStoreTest {
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void unreadableFileKeepsWhatIsInMemory(@TempDir Path dir) throws Exception {
        AccountStore store = new AccountStore(dir);
        AccountEntry account = new AccountEntry();
        account.name = "Player123";
        account.uuid = ID;
        store.putAccount(account);
        store.save();

        Files.writeString(dir.resolve("accounts.json"), "{ not json", StandardCharsets.UTF_8);
        store.load();
        assertEquals(1, store.accounts().size(), "a damaged file must not empty the list (the next save would wipe it)");
    }

    @Test
    void wrongFieldTypesSkipTheEntryInsteadOfFailing(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("proxies.json"),
                "{\"proxies\":[{\"name\":\"bad\",\"host\":\"1.2.3.4\",\"port\":\"abc\"},"
                        + "{\"name\":\"good\",\"host\":\"1.2.3.4\",\"port\":1080}]}", StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("accounts.json"),
                "{\"accounts\":[{\"name\":\"x\",\"uuid\":\"" + ID + "\",\"expired\":{}}]}", StandardCharsets.UTF_8);
        AccountStore store = new AccountStore(dir);
        store.load();
        assertEquals(1, store.proxies().size());
        assertEquals("good", store.proxies().get(0).name);
        assertTrue(store.accounts().isEmpty());
    }

    @Test
    void saveLeavesNoTempFiles(@TempDir Path dir) throws Exception {
        AccountStore store = new AccountStore(dir);
        store.save();
        try (var files = Files.list(dir)) {
            assertTrue(files.noneMatch(file -> file.getFileName().toString().endsWith(".tmp")));
        }
    }

    @Test
    void oldBase64SecretsAreSealedAgainOnLoad(@TempDir Path dir) throws Exception {
        String plain = SecretBox.seal("proxy-pass", SecretBox.Method.PLAIN);
        Files.writeString(dir.resolve("proxies.json"),
                "{\"proxies\":[{\"name\":\"p\",\"host\":\"1.2.3.4\",\"port\":1080,\"username\":\"u\",\"password\":\""
                        + plain + "\"}]}", StandardCharsets.UTF_8);
        AccountStore store = new AccountStore(dir);
        store.load();
        store.resealIfNeeded();
        String saved = Files.readString(dir.resolve("proxies.json"), StandardCharsets.UTF_8);
        if (SecretBox.method() != SecretBox.Method.PLAIN) assertTrue(!saved.contains("plain:"), saved);
        assertEquals("proxy-pass", store.proxy("p").password);
    }
}
