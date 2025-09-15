package com.example.myapplication;

import android.util.Base64;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.math.BigInteger;
import java.security.*;
import java.security.spec.AlgorithmParameterSpec;
import javax.crypto.spec.DHParameterSpec;
import javax.crypto.spec.DHPublicKeySpec;
import java.util.Arrays;

import javax.crypto.*;
import javax.crypto.interfaces.DHPublicKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class Crypto {
    private Crypto() {}

    public static final class Handshake {
        public final SecretKey aesKey;
        public Handshake(SecretKey k) { this.aesKey = k; }
    }

    // ======== Handshake ========
    public static Handshake serverHandshake(BufferedReader in, BufferedWriter out) throws Exception {
        KeyPair kp = genDhKeyPair();
        String serverPub = encodeBigInt(((DHPublicKey) kp.getPublic()).getY());
        String clientPub = in.readLine();                                               // получить pub клиента
        out.write(serverPub); out.write("\n"); out.flush();                         // отдать свой pub
        SecretKey aes = deriveAes(sharedSecret(kp.getPrivate(), decodeBigInt(clientPub)));
        return new Handshake(aes);
    }

    public static Handshake clientHandshake(BufferedReader in, BufferedWriter out) throws Exception {
        KeyPair kp = genDhKeyPair();
        String clientPub = encodeBigInt(((DHPublicKey) kp.getPublic()).getY());
        out.write(clientPub); out.write("\n"); out.flush();                 // отдать свой pub
        String serverPub = in.readLine();                                       // получить pub сервера
        SecretKey aes = deriveAes(sharedSecret(kp.getPrivate(), decodeBigInt(serverPub)));
        return new Handshake(aes);
    }

    public static String encryptLine(byte[] plainUtf8, Handshake hs) throws Exception {
        byte[] iv = secureRandom(16);
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        AlgorithmParameterSpec ivSpec = new IvParameterSpec(iv);
        c.init(Cipher.ENCRYPT_MODE, hs.aesKey, ivSpec);
        byte[] ct = c.doFinal(plainUtf8);
        byte[] payload = concat(iv, ct);
        return Base64.encodeToString(payload, Base64.NO_WRAP);
    }

    public static byte[] decryptLine(String line, Handshake hs) throws Exception {
        byte[] payload = Base64.decode(line, Base64.DEFAULT);
        byte[] iv = Arrays.copyOfRange(payload, 0, 16);
        byte[] ct = Arrays.copyOfRange(payload, 16, payload.length);
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.DECRYPT_MODE, hs.aesKey, new IvParameterSpec(iv));
        return c.doFinal(ct);
    }
    private static final BigInteger P = new BigInteger(
            "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD1" +
                    "29024E088A67CC74020BBEA63B139B22514A08798E3404DD" +
                    "EF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245" +
                    "E485B576625E7EC6F44C42E9A63A36210000000000090563", 16);
    private static final BigInteger G = BigInteger.valueOf(2);

    private static KeyPair genDhKeyPair() throws Exception {
        DHParameterSpec params = new DHParameterSpec(P, G);
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("DH");
        kpg.initialize(params);
        return kpg.generateKeyPair();
    }

    private static byte[] sharedSecret(PrivateKey priv, BigInteger otherY) throws Exception {
        KeyFactory kf = KeyFactory.getInstance("DH");
        PublicKey otherPub = kf.generatePublic(new DHPublicKeySpec(otherY, P, G));
        KeyAgreement ka = KeyAgreement.getInstance("DH");
        ka.init(priv);
        ka.doPhase(otherPub, true);
        return ka.generateSecret();
    }

    private static SecretKey deriveAes(byte[] shared) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] h = md.digest(shared);
        return new SecretKeySpec(Arrays.copyOf(h, 16), "AES"); // AES-128
    }

    private static String encodeBigInt(BigInteger y) {
        return Base64.encodeToString(y.toByteArray(), Base64.NO_WRAP);
    }
    private static BigInteger decodeBigInt(String b64) {
        return new BigInteger(Base64.decode(b64, Base64.DEFAULT));
    }

    private static byte[] secureRandom(int n) {
        byte[] b = new byte[n]; new SecureRandom().nextBytes(b); return b;
    }
    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }
}
