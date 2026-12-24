package com.minesource.sourceminions.item;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * HMAC signature for special items. A player cannot forge a minion/fuel/upgrade item
 * (for example with /give and custom data) because the signature depends on a secret
 * key that never leaves data/secret.key.
 */
public final class Signer {

    private final SecretKeySpec key;

    public Signer(Path secretFile) throws IOException {
        byte[] secret;
        if (Files.exists(secretFile)) {
            secret = Base64.getDecoder().decode(Files.readString(secretFile, StandardCharsets.UTF_8).trim());
        } else {
            secret = new byte[32];
            new SecureRandom().nextBytes(secret);
            Files.createDirectories(secretFile.getParent());
            Files.writeString(secretFile, Base64.getEncoder().encodeToString(secret), StandardCharsets.UTF_8);
        }
        this.key = new SecretKeySpec(secret, "HmacSHA256");
    }

    public String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            byte[] out = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(out).substring(0, 24);
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC unavailable", ex);
        }
    }

    public boolean verify(String data, String sig) {
        if (sig == null) {
            return false;
        }
        return MessageDigest.isEqual(sign(data).getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8));
    }
}
