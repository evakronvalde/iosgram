package org.telegram.ui.iosgram.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.TextUtils;
import android.util.Base64;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Hardware-backed Android Keystore (AES-256-GCM) credential store for external music provider
 * OAuth tokens and session cookies. Automatically migrates and wipes any legacy plaintext
 * {@code token_<provider>} entries on first read/write. Zero external dependencies, works on
 * API 23..36 (Android 6–16).
 */
final class IosgramMusicTokenStore {

    private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
    private static final String KEY_ALIAS = "iosgram_music_token_aes_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int GCM_IV_BYTES = 12;

    private static final String SECURE_PREFS = "iosgram_music_tokens_enc";
    private static final String LEGACY_PREFS = "iosgram_music_providers";
    private static final String ENC_PREFIX = "v1:";

    private static final ConcurrentHashMap<String, String> memCache = new ConcurrentHashMap<>();
    private static volatile boolean migratedLegacy;

    private IosgramMusicTokenStore() {
    }

    private static SharedPreferences securePrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(SECURE_PREFS, Context.MODE_PRIVATE);
    }

    private static SharedPreferences legacyPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE);
    }

    private static SecretKey getOrCreateKey() throws Exception {
        final KeyStore ks = KeyStore.getInstance(KEYSTORE_PROVIDER);
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) {
            final KeyStore.Entry entry = ks.getEntry(KEY_ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) {
                return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            }
        }
        final KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER);
        final KeyGenParameterSpec.Builder spec = new KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            spec.setUnlockedDeviceRequired(false);
        }
        kg.init(spec.build());
        return kg.generateKey();
    }

    private static void migrateLegacyIfNeeded() {
        if (migratedLegacy) return;
        synchronized (IosgramMusicTokenStore.class) {
            if (migratedLegacy) return;
            migratedLegacy = true;
            try {
                final SharedPreferences legacy = legacyPrefs();
                final java.util.Map<String, ?> all = legacy.getAll();
                if (all == null || all.isEmpty()) return;
                SharedPreferences.Editor legacyEdit = null;
                for (java.util.Map.Entry<String, ?> e : all.entrySet()) {
                    final String k = e.getKey();
                    if (k != null && k.startsWith("token_") && e.getValue() instanceof String) {
                        final String pid = k.substring("token_".length()).toLowerCase(Locale.ROOT);
                        final String raw = ((String) e.getValue()).trim();
                        if (!raw.isEmpty() && TextUtils.isEmpty(securePrefs().getString("enc_" + pid, ""))) {
                            if (writeEncryptedLocked(pid, raw)) {
                                if (legacyEdit == null) legacyEdit = legacy.edit();
                                legacyEdit.remove(k);
                            }
                        } else {
                            if (legacyEdit == null) legacyEdit = legacy.edit();
                            legacyEdit.remove(k);
                        }
                    }
                }
                if (legacyEdit != null) {
                    legacyEdit.apply();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    private static boolean writeEncryptedLocked(String pid, String plain) {
        try {
            final SecretKey key = getOrCreateKey();
            final Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key);
            final byte[] iv = cipher.getIV();
            final byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            final byte[] packed = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, packed, 0, iv.length);
            System.arraycopy(ct, 0, packed, iv.length, ct.length);
            final String encoded = ENC_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP);
            securePrefs().edit().putString("enc_" + pid, encoded).apply();
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    static String get(String providerId) {
        if (TextUtils.isEmpty(providerId)) return "";
        final String pid = providerId.trim().toLowerCase(Locale.ROOT);
        migrateLegacyIfNeeded();
        final String cached = memCache.get(pid);
        if (cached != null) return cached;
        synchronized (IosgramMusicTokenStore.class) {
            final String cached2 = memCache.get(pid);
            if (cached2 != null) return cached2;
            final String enc = securePrefs().getString("enc_" + pid, "");
            if (TextUtils.isEmpty(enc) || !enc.startsWith(ENC_PREFIX)) {
                memCache.put(pid, "");
                return "";
            }
            try {
                final byte[] packed = Base64.decode(enc.substring(ENC_PREFIX.length()), Base64.NO_WRAP);
                if (packed.length <= GCM_IV_BYTES) {
                    memCache.put(pid, "");
                    return "";
                }
                final SecretKey key = getOrCreateKey();
                final Cipher cipher = Cipher.getInstance(TRANSFORMATION);
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, packed, 0, GCM_IV_BYTES));
                final byte[] plain = cipher.doFinal(packed, GCM_IV_BYTES, packed.length - GCM_IV_BYTES);
                final String tok = new String(plain, StandardCharsets.UTF_8).trim();
                memCache.put(pid, tok);
                return tok;
            } catch (Throwable e) {
                FileLog.e(e);
                memCache.put(pid, "");
                return "";
            }
        }
    }

    static boolean has(String providerId) {
        return !TextUtils.isEmpty(get(providerId));
    }

    static boolean set(String providerId, String token) {
        if (TextUtils.isEmpty(providerId)) return false;
        final String pid = providerId.trim().toLowerCase(Locale.ROOT);
        migrateLegacyIfNeeded();
        final String clean = token == null ? "" : token.trim();
        synchronized (IosgramMusicTokenStore.class) {
            // Always ensure legacy plaintext entry is wiped
            if (legacyPrefs().contains("token_" + pid)) {
                legacyPrefs().edit().remove("token_" + pid).apply();
            }
            if (clean.isEmpty()) {
                securePrefs().edit().remove("enc_" + pid).apply();
                memCache.put(pid, "");
                return true;
            }
            final boolean ok = writeEncryptedLocked(pid, clean);
            if (ok) {
                memCache.put(pid, clean);
            }
            return ok;
        }
    }

    static void clearMemoryCache() {
        memCache.clear();
    }
}
