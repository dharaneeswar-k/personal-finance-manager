package app.money.backup;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Locks a backup with his password: PBKDF2 (SHA-256) makes the key, AES-256-GCM locks the file and notices every changed byte.
 * The file is: MONEYBK1, rounds (4 bytes), salt (16), nonce (12), then the locked data. infra/open_backup.py opens it without this app.
 */
final class Safe {
    private static final byte[] MARK = "MONEYBK1".getBytes(StandardCharsets.US_ASCII);
    private static final int ROUNDS = 600_000, MOST_ROUNDS = 2_000_000, SALT = 16, NONCE = 12, HEAD = 8 + 4 + SALT + NONCE, TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Safe() {}

    /** What is needed to lock files, without the password itself. */
    record Lock(byte[] salt, int rounds, byte[] secret) {
        @Override
        public String toString() {
            return "Lock"; // never in a log
        }
    }

    static final class WrongPassword extends Exception {}

    static final class NotABackup extends Exception {}

    static Lock lockFor(String password) {
        byte[] salt = random(SALT);
        return new Lock(salt, ROUNDS, secret(password, salt, ROUNDS));
    }

    static byte[] close(byte[] plain, Lock lock) {
        byte[] nonce = random(NONCE);
        byte[] head = ByteBuffer.allocate(HEAD).put(MARK).putInt(lock.rounds()).put(lock.salt()).put(nonce).array();
        try {
            byte[] locked = cipher(Cipher.ENCRYPT_MODE, lock.secret(), nonce, head).doFinal(plain);
            return ByteBuffer.allocate(HEAD + locked.length).put(head).put(locked).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] open(byte[] file, String password) throws WrongPassword, NotABackup {
        if (file.length < HEAD + TAG_BITS / 8 || !Arrays.equals(file, 0, MARK.length, MARK, 0, MARK.length)) throw new NotABackup();
        byte[] head = Arrays.copyOf(file, HEAD), salt = new byte[SALT], nonce = new byte[NONCE];
        ByteBuffer in = ByteBuffer.wrap(head, MARK.length, HEAD - MARK.length);
        int rounds = in.getInt();
        in.get(salt).get(nonce);
        if (rounds < 1 || rounds > MOST_ROUNDS) throw new NotABackup();
        try {
            return cipher(Cipher.DECRYPT_MODE, secret(password, salt, rounds), nonce, head).doFinal(file, HEAD, file.length - HEAD);
        } catch (GeneralSecurityException e) {
            throw new WrongPassword(); // or the file was damaged, which looks the same
        }
    }

    private static Cipher cipher(int mode, byte[] secret, byte[] nonce, byte[] head) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(secret, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
        c.updateAAD(head);
        return c;
    }

    private static byte[] secret(String password, byte[] salt, int rounds) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, rounds, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] random(int size) {
        byte[] out = new byte[size];
        RANDOM.nextBytes(out);
        return out;
    }
}
