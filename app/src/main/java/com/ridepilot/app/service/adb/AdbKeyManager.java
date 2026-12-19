package com.ridepilot.app.service.adb;

import android.content.Context;

import java.util.Base64;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

import javax.crypto.Cipher;

/**
 * Generates and stores RidePilot's own RSA-2048 ADB keypair and self-signed X.509 certificate
 * in app-private storage. Never hardcodes private keys or spoofs external package identities.
 */
public final class AdbKeyManager {

    private static final String KEY_DIR = "adb_identity";
    private static final String PRIVATE_KEY_FILE = "ridepilot_adb_private.pkcs8";
    private static final String PUBLIC_KEY_FILE = "ridepilot_adb_public.x509";
    private static final int ANDROID_RSA_MODULUS_BYTES = 256;
    private static final int ANDROID_RSA_MODULUS_WORDS = ANDROID_RSA_MODULUS_BYTES / 4;

    private static final byte[] SHA1_ASN1_PREFIX = new byte[]{
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private final KeyPair keyPair;
    private final X509Certificate certificate;
    private final String adbPublicKeyBase64;
    private final String sha256Fingerprint;

    private AdbKeyManager(
            KeyPair keyPair,
            X509Certificate certificate,
            String adbPublicKeyBase64,
            String sha256Fingerprint
    ) {
        this.keyPair = keyPair;
        this.certificate = certificate;
        this.adbPublicKeyBase64 = adbPublicKeyBase64;
        this.sha256Fingerprint = sha256Fingerprint;
    }

    public static synchronized AdbKeyManager loadOrCreate(Context context) throws Exception {
        KeyPair kp = null;
        if (context != null) {
            File dir = new File(context.getFilesDir(), KEY_DIR);
            File privFile = new File(dir, PRIVATE_KEY_FILE);
            File pubFile = new File(dir, PUBLIC_KEY_FILE);
            if (privFile.exists() && pubFile.exists()) {
                byte[] privBytes = readAll(privFile);
                byte[] pubBytes = readAll(pubFile);
                KeyFactory kf = KeyFactory.getInstance("RSA");
                PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(privBytes));
                PublicKey pub = kf.generatePublic(new X509EncodedKeySpec(pubBytes));
                kp = new KeyPair(pub, priv);
            } else {
                kp = generateRsa2048KeyPair();
                if (!dir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                }
                writeAll(privFile, kp.getPrivate().getEncoded());
                writeAll(pubFile, kp.getPublic().getEncoded());
            }
        } else {
            kp = generateRsa2048KeyPair();
        }
        return fromKeyPair(kp);
    }

    public static AdbKeyManager inMemoryForTest() throws Exception {
        return fromKeyPair(generateRsa2048KeyPair());
    }

    private static AdbKeyManager fromKeyPair(KeyPair kp) throws Exception {
        X509Certificate cert = buildSelfSignedCertificate(kp);
        RSAPublicKey rsaPub = (RSAPublicKey) kp.getPublic();
        String adbPub = encodeAdbPublicKey(rsaPub, "ridepilot@wireless-adb");
        String fingerprint = sha256Hex(cert.getEncoded());
        return new AdbKeyManager(kp, cert, adbPub, fingerprint);
    }

    public PrivateKey getPrivateKey() {
        return keyPair.getPrivate();
    }

    public X509Certificate getCertificate() {
        return certificate;
    }

    public String getAdbPublicKeyLine() {
        return adbPublicKeyBase64;
    }

    public String getSha256Fingerprint() {
        return sha256Fingerprint;
    }

    /**
     * Signs a 20-byte ADB AUTH token using PKCS#1 v1.5 SHA-1 DigestInfo framing.
     */
    public byte[] signAuthToken(byte[] token) throws Exception {
        if (token == null || token.length != 20) {
            throw new IllegalArgumentException("ADB AUTH token must be 20 bytes.");
        }
        byte[] digestInfo = new byte[SHA1_ASN1_PREFIX.length + token.length];
        System.arraycopy(SHA1_ASN1_PREFIX, 0, digestInfo, 0, SHA1_ASN1_PREFIX.length);
        System.arraycopy(token, 0, digestInfo, SHA1_ASN1_PREFIX.length, token.length);
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, keyPair.getPrivate());
        return cipher.doFinal(digestInfo);
    }

    private static KeyPair generateRsa2048KeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048, new SecureRandom());
        return kpg.generateKeyPair();
    }

    /**
     * Encodes an RSA-2048 public key in Android adbd's 524-byte RSAPublicKey wire struct.
     */
    private static String encodeAdbPublicKey(RSAPublicKey pub, String userHostLabel) {
        BigInteger n = pub.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger r = BigInteger.ONE.shiftLeft(ANDROID_RSA_MODULUS_WORDS * 32);
        BigInteger rr = r.multiply(r).mod(n);
        BigInteger rem = n.remainder(r32);
        int n0inv = -rem.modInverse(r32).intValue();

        ByteBuffer buf = ByteBuffer.allocate(4 + 4 + ANDROID_RSA_MODULUS_BYTES + ANDROID_RSA_MODULUS_BYTES + 4)
                .order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(ANDROID_RSA_MODULUS_WORDS);
        buf.putInt(n0inv);

        BigInteger curN = n;
        for (int i = 0; i < ANDROID_RSA_MODULUS_WORDS; i++) {
            buf.putInt(curN.remainder(r32).intValue());
            curN = curN.shiftRight(32);
        }
        BigInteger curRr = rr;
        for (int i = 0; i < ANDROID_RSA_MODULUS_WORDS; i++) {
            buf.putInt(curRr.remainder(r32).intValue());
            curRr = curRr.shiftRight(32);
        }
        buf.putInt(pub.getPublicExponent().intValue());

        String encoded = Base64.getEncoder().encodeToString(buf.array());
        return encoded + " " + userHostLabel;
    }

    private static X509Certificate buildSelfSignedCertificate(KeyPair kp) throws Exception {
        byte[] serialBytes = new byte[8];
        new SecureRandom().nextBytes(serialBytes);
        serialBytes[0] &= 0x7F;
        if (serialBytes[0] == 0) serialBytes[0] = 0x01;

        byte[] sha256WithRsaAlg = derSeq(
                derOid(new byte[]{0x2A, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xF7, 0x0D, 0x01, 0x01, 0x0B}),
                new byte[]{0x05, 0x00}
        );
        byte[] cnAttr = derSeq(
                derOid(new byte[]{0x55, 0x04, 0x03}),
                derUtf8("RidePilot Wireless ADB")
        );
        byte[] nameSeq = derSeq(derTag(0x31, cnAttr));
        byte[] validity = derSeq(derUtcTime("250101000000Z"), derUtcTime("350101000000Z"));
        byte[] version = derTag(0xA0, derInteger(new byte[]{0x02}));
        byte[] spki = kp.getPublic().getEncoded();

        byte[] tbs = derSeq(
                version,
                derInteger(serialBytes),
                sha256WithRsaAlg,
                nameSeq,
                validity,
                nameSeq,
                spki
        );

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(kp.getPrivate());
        sig.update(tbs);
        byte[] signatureBytes = sig.sign();

        byte[] bitStringSig = new byte[signatureBytes.length + 1];
        bitStringSig[0] = 0x00;
        System.arraycopy(signatureBytes, 0, bitStringSig, 1, signatureBytes.length);

        byte[] certDer = derSeq(tbs, sha256WithRsaAlg, derTag(0x03, bitStringSig));
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        return (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(certDer));
    }

    private static byte[] derSeq(byte[]... parts) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            body.write(p, 0, p.length);
        }
        return derTag(0x30, body.toByteArray());
    }

    private static byte[] derInteger(byte[] value) {
        return derTag(0x02, value);
    }

    private static byte[] derOid(byte[] oidBytes) {
        return derTag(0x06, oidBytes);
    }

    private static byte[] derUtf8(String text) {
        return derTag(0x0C, text.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] derUtcTime(String utc) {
        return derTag(0x17, utc.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] derTag(int tag, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int len = content.length;
        if (len < 128) {
            out.write(len);
        } else if (len <= 0xFF) {
            out.write(0x81);
            out.write(len);
        } else {
            out.write(0x82);
            out.write((len >> 8) & 0xFF);
            out.write(len & 0xFF);
        }
        out.write(content, 0, len);
        return out.toByteArray();
    }

    private static String sha256Hex(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder(digest.length * 3);
        for (int i = 0; i < digest.length; i++) {
            if (i > 0) sb.append(':');
            sb.append(String.format("%02X", digest[i] & 0xFF));
        }
        return sb.toString();
    }

    private static byte[] readAll(File file) throws Exception {
        try (FileInputStream fis = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static void writeAll(File file, byte[] bytes) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(bytes);
        }
    }
}
