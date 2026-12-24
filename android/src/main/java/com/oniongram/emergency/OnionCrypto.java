package com.oniongram.emergency;

import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Zero-Knowledge E2EE cryptography for Onionresh Emergency Mode:
 * - Identity & Key Exchange: ECDH (P-256 / secp256r1)
 * - Key Derivation: SHA-256("onionresh-e2ee-v1" || ECDH_secret) -> 256-bit AES key
 * - Authenticated Encryption: AES-256-GCM (96-bit random IV, 128-bit auth tag)
 */
public final class OnionCrypto {

    private OnionCrypto() {}

    public static final class Identity {
        public final String onionId;
        public final String pubKeyB64;
        public final String privKeyB64;

        public Identity(String onionId, String pubKeyB64, String privKeyB64) {
            this.onionId = onionId;
            this.pubKeyB64 = pubKeyB64;
            this.privKeyB64 = privKeyB64;
        }
    }

    public static final class EncryptedPayload {
        public final String ciphertextB64;
        public final String ivB64;

        public EncryptedPayload(String ciphertextB64, String ivB64) {
            this.ciphertextB64 = ciphertextB64;
            this.ivB64 = ivB64;
        }
    }

    public static Identity generateIdentity() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        KeyPair kp = kpg.generateKeyPair();
        byte[] pubBytes = kp.getPublic().getEncoded();
        byte[] privBytes = kp.getPrivate().getEncoded();

        String pubB64 = Base64.encodeToString(pubBytes, Base64.NO_WRAP);
        String privB64 = Base64.encodeToString(privBytes, Base64.NO_WRAP);
        String hash = sha256Hex(pubBytes).toUpperCase();
        String onionId = "ON-" + hash.substring(0, 8);
        return new Identity(onionId, pubB64, privB64);
    }

    private static byte[] deriveAesKey(String myPrivB64, String peerPubB64) throws Exception {
        KeyFactory kf = KeyFactory.getInstance("EC");
        PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.decode(myPrivB64, Base64.NO_WRAP)));
        PublicKey pub = kf.generatePublic(new X509EncodedKeySpec(Base64.decode(peerPubB64, Base64.NO_WRAP)));

        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(priv);
        ka.doPhase(pub, true);
        byte[] shared = ka.generateSecret();

        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update("onionresh-e2ee-v1".getBytes(StandardCharsets.UTF_8));
        md.update(shared);
        return md.digest();
    }

    public static EncryptedPayload encrypt(String myPrivB64, String peerPubB64, String plaintext) throws Exception {
        byte[] key = deriveAesKey(myPrivB64, peerPubB64);
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

        return new EncryptedPayload(
                Base64.encodeToString(ct, Base64.NO_WRAP),
                Base64.encodeToString(iv, Base64.NO_WRAP)
        );
    }

    public static String decrypt(String myPrivB64, String peerPubB64, String ciphertextB64, String ivB64) throws Exception {
        byte[] key = deriveAesKey(myPrivB64, peerPubB64);
        byte[] iv = Base64.decode(ivB64, Base64.NO_WRAP);
        byte[] ct = Base64.decode(ciphertextB64, Base64.NO_WRAP);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] pt = cipher.doFinal(ct);
        return new String(pt, StandardCharsets.UTF_8);
    }

    public static String sha256Hex(String input) {
        if (input == null) return "";
        return sha256Hex(input.getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
