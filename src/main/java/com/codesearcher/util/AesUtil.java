package com.codesearcher.util;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class AesUtil {

    public static String encrypt(String plain, String key) {
        if (plain == null || plain.isEmpty()) return plain;
        try {
            Cipher c = Cipher.getInstance("AES/ECB/PKCS5Padding");
            c.init(Cipher.ENCRYPT_MODE, buildKey(key));
            byte[] enc = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(enc);
        } catch (Exception e) {
            throw new RuntimeException("AES encrypt failed", e);
        }
    }

    public static String decrypt(String cipherText, String key) {
        if (cipherText == null || cipherText.isEmpty()) return cipherText;
        try {
            Cipher c = Cipher.getInstance("AES/ECB/PKCS5Padding");
            c.init(Cipher.DECRYPT_MODE, buildKey(key));
            byte[] dec = c.doFinal(Base64.getDecoder().decode(cipherText));
            return new String(dec, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("AES decrypt failed", e);
        }
    }

    private static SecretKeySpec buildKey(String key) {
        byte[] raw = key.getBytes(StandardCharsets.UTF_8);
        byte[] padded = new byte[16];
        System.arraycopy(raw, 0, padded, 0, Math.min(raw.length, 16));
        return new SecretKeySpec(padded, "AES");
    }
}
