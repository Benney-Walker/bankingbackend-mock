package com.bynexlabs.bankingbackendmock.security;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Signs and checks Ed25519 signatures with the JDK alone, the way the company backend signs
 * device configs. The apps take the raw 32-byte public key, which is the tail of the X.509 form.
 */
public class Ed25519Signer {

    private static final String ALGORITHM = "Ed25519";
    private static final int RAW_PUBLIC_KEY_LENGTH = 32;

    private final PrivateKey privateKey;
    private final PublicKey publicKey;
    private final byte[] publicKeyX509;

    /** Both keys as standard base64: the private key in PKCS#8, the public key in X.509. */
    public Ed25519Signer(String privateKeyPkcs8Base64, String publicKeyX509Base64) {
        try {
            KeyFactory keyFactory = KeyFactory.getInstance(ALGORITHM);
            this.privateKey = keyFactory.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKeyPkcs8Base64)));
            this.publicKeyX509 = Base64.getDecoder().decode(publicKeyX509Base64);
            this.publicKey = keyFactory.generatePublic(new X509EncodedKeySpec(publicKeyX509));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("mock.company signing keys are not a valid Ed25519 pair", e);
        }
    }

    public byte[] sign(byte[] data) {
        try {
            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initSign(privateKey);
            signature.update(data);
            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ed25519 signing failed", e);
        }
    }

    /** False for a wrong signature or one that can't be read; never throws for bad input. */
    public boolean verify(byte[] data, byte[] signatureBytes) {
        try {
            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initVerify(publicKey);
            signature.update(data);
            return signature.verify(signatureBytes);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    public String publicKeyX509Base64() {
        return Base64.getEncoder().encodeToString(publicKeyX509);
    }

    public String publicKeyRawBase64() {
        byte[] raw = Arrays.copyOfRange(publicKeyX509, publicKeyX509.length - RAW_PUBLIC_KEY_LENGTH,
                publicKeyX509.length);
        return Base64.getEncoder().encodeToString(raw);
    }
}
