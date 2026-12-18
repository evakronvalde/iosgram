package org.telegram.ui.iosgram.assistant;

import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.TextUtils;
import android.util.Base64;

import org.telegram.messenger.FileLog;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Hardware-backed Android Keystore (AES-256-GCM) wrapper for assistant API keys and bot tokens
 * stored inside {@code SharedPreferences}.
 *
 * <p>Uses standard platform APIs (minSdk 23, no deprecated {@code androidx.security:security-crypto}).
 * Encrypted values are prefixed with {@value #PREFIX}. Legacy plaintext entries are read
 * seamlessly and migrated to ciphertext on first access.
 */
final class IosgramAssistantVault {

    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "iosgram_assistant_vault_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String PREFIX = "enc1:";
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private static final Object LOCK = new Object();

    private IosgramAssistantVault() {
    }

    static String read(SharedPreferences prefs, String key) {
        if (prefs == null || TextUtils.isEmpty(key)) return "";
        final String raw = prefs.getString(key, "");
        if (TextUtils.isEmpty(raw)) return "";
        final String trimmed = raw.trim();
        if (trimmed.isEmpty()) return "";
        if (!trimmed.startsWith(PREFIX)) {
            // Transparently migrate legacy plaintext value into Keystore-encrypted ciphertext.
            final String enc = encrypt(trimmed);
            if (enc != null) {
                prefs.edit().putString(key, enc).apply();
            }
            return trimmed;
        }
        final String plain = decrypt(trimmed);
        return plain != null ? plain.trim() : "";
    }

    static void write(SharedPreferences prefs, String key, String value) {
        if (prefs == null || TextUtils.isEmpty(key)) return;
        final String clean = value == null ? "" : value.trim();
        if (clean.isEmpty()) {
            prefs.edit().remove(key).apply();
            return;
        }
        final String enc = encrypt(clean);
        if (enc != null) {
            prefs.edit().putString(key, enc).apply();
        } else {
            // Fallback to MODE_PRIVATE SharedPreferences if Keystore is unavailable on a device;
            // next successful read() will migrate it to ciphertext automatically.
            prefs.edit().putString(key, clean).apply();
        }
    }

    static String encrypt(String plaintext) {
        if (TextUtils.isEmpty(plaintext)) return null;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null;
        synchronized (LOCK) {
            try {
                final SecretKey key = getOrCreateKey();
                if (key == null) return null;
                final Cipher cipher = Cipher.getInstance(TRANSFORMATION);
                cipher.init(Cipher.ENCRYPT_MODE, key);
                final byte[] iv = cipher.getIV();
                if (iv == null || iv.length != GCM_IV_BYTES) return null;
                final byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
                final byte[] blob = new byte[iv.length + ct.length];
                System.arraycopy(iv, 0, blob, 0, iv.length);
                System.arraycopy(ct, 0, blob, iv.length, ct.length);
                return PREFIX + Base64.encodeToString(blob, Base64.NO_WRAP);
            } catch (Throwable e) {
                FileLog.e(e);
                return null;
            }
        }
    }

    static String decrypt(String encoded) {
        if (TextUtils.isEmpty(encoded) || !encoded.startsWith(PREFIX)) return null;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null;
        synchronized (LOCK) {
            try {
                final byte[] blob = Base64.decode(encoded.substring(PREFIX.length()), Base64.NO_WRAP);
                if (blob == null || blob.length <= GCM_IV_BYTES + 16) return null;
                final SecretKey key = getExistingKey();
                if (key == null) return null;
                final Cipher cipher = Cipher.getInstance(TRANSFORMATION);
                final GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_BITS, blob, 0, GCM_IV_BYTES);
                cipher.init(Cipher.DECRYPT_MODE, key, spec);
                final byte[] plain = cipher.doFinal(blob, GCM_IV_BYTES, blob.length - GCM_IV_BYTES);
                return new String(plain, StandardCharsets.UTF_8);
            } catch (Throwable e) {
                FileLog.e(e);
                return null;
            }
        }
    }

    private static SecretKey getExistingKey() {
        try {
            final KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            final KeyStore.Entry entry = ks.getEntry(KEY_ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) {
                return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return null;
    }

    private static SecretKey getOrCreateKey() {
        final SecretKey existing = getExistingKey();
        if (existing != null) return existing;
        try {
            final KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
            final KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build();
            kg.init(spec);
            return kg.generateKey();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }
}
