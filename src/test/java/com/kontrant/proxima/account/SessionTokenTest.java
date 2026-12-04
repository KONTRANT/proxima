package com.kontrant.proxima.account;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionTokenTest {
    private static final String TOKEN = "eyJhbGciOiJIUzI1NiJ9.secret-part.sig";

    @Test
    void profileWithDashlessIdIsParsed() throws IOException {
        SessionToken.Profile profile = SessionToken.parseProfile(
                "{\"id\":\"069a79f444e94726a5befca90e38aaf5\",\"name\":\"Notch\",\"skins\":[]}");
        assertEquals("Notch", profile.name());
        assertEquals(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"), profile.uuid());
    }

    @Test
    void unreadableProfileIsRejectedWithoutEchoingTheBody() {
        IOException error = assertThrows(IOException.class, () -> SessionToken.parseProfile("{\"name\":\"secret-body\"}"));
        assertFalse(error.getMessage().contains("secret-body"));
        assertThrows(IOException.class, () -> SessionToken.parseProfile("{\"id\":\"zz\",\"name\":\"x\"}"));
        assertThrows(IOException.class, () -> SessionToken.parseProfile("not json"));
    }

    @Test
    void statusMapsToMessage() {
        assertEquals("Session token is invalid or expired.", SessionToken.statusMessage(401));
        assertEquals("This account does not own Minecraft.", SessionToken.statusMessage(404));
        assertTrue(SessionToken.statusMessage(500).contains("500"));
        assertEquals("Session token is invalid or expired.", SessionToken.describe(new SessionToken.Refused(401)));
    }

    @Test
    void networkErrorNamesOnlyTheExceptionType() {
        String reason = SessionToken.describe(new RuntimeException(new java.net.ConnectException(TOKEN)));
        assertEquals("Could not reach the proxy or Minecraft services (ConnectException).", reason);
    }

    @Test
    void sessionAccountRoundTripsSealed() {
        AccountEntry account = new AccountEntry();
        account.name = "Player123";
        account.uuid = UUID.fromString("00000000-0000-0000-0000-000000000001");
        account.proxy = "vps-1";
        account.type = AccountEntry.SESSION;
        account.sessionToken = TOKEN;
        account.sessionExpired = true;

        JsonObject saved = AccountStore.writeAccount(account, SecretBox.Method.PLAIN);
        assertEquals("session", saved.get("type").getAsString());
        assertFalse(saved.toString().contains(TOKEN));
        assertTrue(saved.get("token").getAsString().startsWith("plain:"));

        AccountEntry loaded = AccountStore.readAccount(saved);
        assertNotNull(loaded);
        assertTrue(loaded.session());
        assertEquals(TOKEN, loaded.sessionToken);
        assertEquals("vps-1", loaded.proxy);
        assertNull(loaded.auth);
        assertTrue(loaded.canLogin());
        assertTrue(loaded.sessionExpired());
        assertFalse(loaded.tokenValid());
    }

    @Test
    void oldEntryWithoutTypeIsMicrosoft() {
        JsonObject old = new JsonObject();
        old.addProperty("name", "old");
        old.addProperty("uuid", "00000000-0000-0000-0000-000000000002");
        old.addProperty("proxy", "");
        old.addProperty("auth", "");
        AccountEntry loaded = AccountStore.readAccount(old);
        assertNotNull(loaded);
        assertFalse(loaded.session());
        assertNull(loaded.sessionToken);
        assertEquals("microsoft", AccountStore.writeAccount(loaded, SecretBox.Method.PLAIN).get("type").getAsString());
    }
}
