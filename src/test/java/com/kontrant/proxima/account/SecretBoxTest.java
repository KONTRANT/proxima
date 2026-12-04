package com.kontrant.proxima.account;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretBoxTest {
    @Test
    void plainRoundTripsAndEmptyStaysEmpty() throws IOException {
        String sealed = SecretBox.seal("pa:ss wörd", SecretBox.Method.PLAIN);
        assertTrue(sealed.startsWith("plain:"));
        assertFalse(sealed.contains("pa:ss"));
        assertEquals("pa:ss wörd", SecretBox.open(sealed));
        assertEquals("", SecretBox.seal("", SecretBox.Method.PLAIN));
        assertEquals("", SecretBox.open(""));
    }

    @Test
    void unknownFormatIsRejectedWithoutEchoingIt() {
        IOException error = assertThrows(IOException.class, () -> SecretBox.open("token-abc123"));
        assertFalse(error.getMessage().contains("abc123"));
    }

    @Test
    void aesRoundTripsWithAFreshIvEachTime(@TempDir Path dir) throws IOException {
        SecretBox.useKeyFile(dir.resolve("secret.key"));
        String first = SecretBox.seal("refresh-token-value", SecretBox.Method.AES);
        String second = SecretBox.seal("refresh-token-value", SecretBox.Method.AES);
        assertTrue(first.startsWith("aesgcm:"));
        assertFalse(first.contains("refresh"));
        assertNotEquals(first, second);
        assertEquals("refresh-token-value", SecretBox.open(first));
        assertTrue(Files.isRegularFile(dir.resolve("secret.key")));
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(dir.resolve("secret.key"))));
        }
    }

    @Test
    void aesValueFromAnotherKeyIsRefused(@TempDir Path one, @TempDir Path two) throws IOException {
        SecretBox.useKeyFile(one.resolve("secret.key"));
        String sealed = SecretBox.seal("secret", SecretBox.Method.AES);
        SecretBox.useKeyFile(two.resolve("secret.key"));
        IOException error = assertThrows(IOException.class, () -> SecretBox.open(sealed));
        assertFalse(error.getMessage().contains("secret"));
    }
}
