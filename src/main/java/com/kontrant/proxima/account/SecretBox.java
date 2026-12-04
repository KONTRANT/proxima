package com.kontrant.proxima.account;

import com.sun.jna.platform.win32.Crypt32Util;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

/**
 * Seals tokens and proxy passwords for accounts.json and proxies.json.
 * <ul>
 *   <li>Windows: DPAPI, so only this Windows user on this PC can read them back.</li>
 *   <li>Elsewhere: AES-256-GCM with a random key in {@code secret.key} next to the data files, created readable by the
 *   owner only (POSIX 600). This protects the data files on their own (backups, copies, screenshots of the file), not
 *   against a program running as the same user, which can read the key too.</li>
 * </ul>
 * Older "plain:" (base64) values are still read and are sealed again on the next save.
 */
final class SecretBox {
    enum Method { DPAPI, AES, PLAIN }

    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    private static final String DPAPI = "dpapi:";
    private static final String AES = "aesgcm:";
    private static final String PLAIN = "plain:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static Path keyFile;
    private static byte[] key;

    private SecretBox() {
    }

    /** Where the AES key lives (not used on Windows). Called once with the data folder. */
    static synchronized void useKeyFile(Path file) {
        if (!file.equals(keyFile)) {
            keyFile = file;
            key = null;
        }
    }

    /** How new values are sealed: DPAPI on Windows, otherwise AES, or plain text only if no key can be made. */
    static Method method() {
        if (WINDOWS) return Method.DPAPI;
        return aesKey() != null ? Method.AES : Method.PLAIN;
    }

    static String seal(String plain) {
        return seal(plain, method());
    }

    static String seal(String plain, Method method) {
        if (plain == null || plain.isEmpty()) return "";
        byte[] bytes = plain.getBytes(StandardCharsets.UTF_8);
        switch (method) {
            case DPAPI -> {
                return DPAPI + Base64.getEncoder().encodeToString(Crypt32Util.cryptProtectData(bytes));
            }
            case AES -> {
                byte[] secret = aesKey();
                if (secret == null) throw new IllegalStateException("no AES key");
                try {
                    byte[] iv = new byte[IV_BYTES];
                    RANDOM.nextBytes(iv);
                    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                    cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(secret, "AES"), new GCMParameterSpec(TAG_BITS, iv));
                    byte[] sealed = cipher.doFinal(bytes);
                    byte[] out = new byte[iv.length + sealed.length];
                    System.arraycopy(iv, 0, out, 0, iv.length);
                    System.arraycopy(sealed, 0, out, iv.length, sealed.length);
                    return AES + Base64.getEncoder().encodeToString(out);
                } catch (GeneralSecurityException error) {
                    throw new IllegalStateException("AES unavailable (" + error.getClass().getSimpleName() + ")");
                }
            }
            default -> {
                return PLAIN + Base64.getEncoder().encodeToString(bytes);
            }
        }
    }

    /** True for a value written in an older or weaker format than {@link #method()} would write now. */
    static boolean needsReseal(String sealed) {
        return sealed != null && sealed.startsWith(PLAIN) && method() != Method.PLAIN;
    }

    /** Never puts the secret into the exception message. */
    static String open(String sealed) throws IOException {
        if (sealed == null || sealed.isEmpty()) return "";
        try {
            if (sealed.startsWith(PLAIN)) {
                return new String(Base64.getDecoder().decode(sealed.substring(PLAIN.length())), StandardCharsets.UTF_8);
            }
            if (sealed.startsWith(DPAPI)) {
                if (!WINDOWS) throw new IOException("encrypted with Windows DPAPI");
                byte[] data = Base64.getDecoder().decode(sealed.substring(DPAPI.length()));
                return new String(Crypt32Util.cryptUnprotectData(data), StandardCharsets.UTF_8);
            }
            if (sealed.startsWith(AES)) {
                byte[] secret = aesKey();
                if (secret == null) throw new IOException("the key file cannot be read");
                byte[] data = Base64.getDecoder().decode(sealed.substring(AES.length()));
                if (data.length <= IV_BYTES) throw new IOException("damaged value");
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(secret, "AES"), new GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES));
                return new String(cipher.doFinal(data, IV_BYTES, data.length - IV_BYTES), StandardCharsets.UTF_8);
            }
        } catch (IOException error) {
            throw error;
        } catch (GeneralSecurityException | RuntimeException error) {
            // DPAPI refuses data sealed by another Windows user or PC; AES refuses data sealed with another key.
            throw new IOException("cannot decrypt (" + error.getClass().getSimpleName() + ")");
        }
        throw new IOException("unknown secret format");
    }

    /** The AES key, created on first use; null when there is no key file location or it cannot be written. */
    private static synchronized byte[] aesKey() {
        if (key != null) return key;
        if (keyFile == null) return null;
        try {
            if (!Files.isRegularFile(keyFile)) create(keyFile);
            byte[] read = Base64.getDecoder().decode(Files.readString(keyFile, StandardCharsets.US_ASCII).strip());
            if (read.length != 32) return null;
            key = read;
            return key;
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    /** Writes a new random key, owner-only, without ever replacing a key another game instance just made. */
    private static void create(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        byte[] fresh = new byte[32];
        RANDOM.nextBytes(fresh);
        Path temp;
        try {
            temp = Files.createTempFile(file.getParent(), "secret", ".tmp",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } catch (UnsupportedOperationException notPosix) {
            temp = Files.createTempFile(file.getParent(), "secret", ".tmp");
        }
        try {
            Files.writeString(temp, Base64.getEncoder().encodeToString(fresh), StandardCharsets.US_ASCII);
            try {
                // A hard link fails atomically when the name exists (a rename would silently replace it on POSIX).
                Files.createLink(file, temp);
            } catch (UnsupportedOperationException noLinks) {
                Files.move(temp, file);
            }
        } catch (FileAlreadyExistsException otherInstanceWon) {
            // Another instance created it first; use that one.
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
