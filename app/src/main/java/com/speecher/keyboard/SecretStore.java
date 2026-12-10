package com.speecher.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Keeps the API key encrypted on the phone. The AES key lives in the Android Keystore
 * (hardware-backed on most phones, never leaves it), so the stored preference is only
 * ciphertext. Old plain-text keys from version 1.0 are migrated on first read.
 */
final class SecretStore {
    private static final String ALIAS = "speecher_api_key";
    private static final String PREF_ENC = "groq_key_enc";
    private static final int IV_LEN = 12;
    private static String cache;   // decrypt once per process, not on every key press

    private SecretStore() {}

    static synchronized String get(Context c) {
        if (cache != null) return cache;
        cache = read(c);
        return cache;
    }

    private static String read(Context c) {
        SharedPreferences p = Ui.prefs(c);
        String plain = p.getString(Ui.KEY_API, null);
        if (plain != null) {            // version 1.0 stored it in plain text: encrypt and forget it
            put(c, plain);
            return plain.trim();
        }
        String enc = p.getString(PREF_ENC, "");
        if (enc.isEmpty()) return "";
        try {
            ByteBuffer b = ByteBuffer.wrap(Base64.decode(enc, Base64.NO_WRAP));
            byte[] iv = new byte[IV_LEN];
            b.get(iv);
            byte[] ct = new byte[b.remaining()];
            b.get(ct);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return "";                  // unreadable (keystore reset): the user pastes the key again
        }
    }

    static synchronized void put(Context c, String value) {
        SharedPreferences.Editor e = Ui.prefs(c).edit().remove(Ui.KEY_API);
        value = value == null ? "" : value.trim();
        cache = value;
        if (value.isEmpty()) {
            e.remove(PREF_ENC).commit();
            return;
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] out = ByteBuffer.allocate(iv.length + ct.length).put(iv).put(ct).array();
            e.putString(PREF_ENC, Base64.encodeToString(out, Base64.NO_WRAP)).commit();
        } catch (Exception ex) {
            throw new IllegalStateException("Could not encrypt the API key", ex);
        }
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return g.generateKey();
    }
}
