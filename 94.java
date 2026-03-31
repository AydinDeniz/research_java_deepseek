import javax.crypto.*;
import javax.crypto.spec.*;
import java.security.*;
import java.util.*;
import java.io.*;

public class CryptoHelper {
    private static final String ALGORITHM;
    private static final SecretKey SECRET_KEY;

    static {
        try {
            Properties props = new Properties();
            InputStream is = CryptoHelper.class.getResourceAsStream("/application.properties");
            if (is == null) throw new FileNotFoundException("Missing application.properties");
            props.load(is);
            
            ALGORITHM = props.getProperty("algorithm.mode");
            String key = props.getProperty("secret.key");
            String baseAlgo = ALGORITHM.split("/")[0];
            
            byte[] keyBytes = Base64.getDecoder().decode(key);
            SECRET_KEY = new SecretKeySpec(keyBytes, baseAlgo);
        } catch (Exception e) {
            throw new RuntimeException("Crypto config error", e);
        }
    }

    public static byte[] encrypt(byte[] plaintext) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(Cipher.ENCRYPT_MODE, SECRET_KEY);
        
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try {
            AlgorithmParameters params = cipher.getParameters();
            IvParameterSpec ivSpec = params.getParameterSpec(IvParameterSpec.class);
            bos.write(ivSpec.getIV());
        } catch (Exception ignored) {}
        
        bos.writeBytes(cipher.doFinal(plaintext));
        return bos.toByteArray();
    }

    public static byte[] decrypt(byte[] ciphertext) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        int ivLen = getIVLength(cipher);
        
        if (ivLen > 0 && ciphertext.length >= ivLen) {
            IvParameterSpec ivSpec = new IvParameterSpec(ciphertext, 0, ivLen);
            cipher.init(Cipher.DECRYPT_MODE, SECRET_KEY, ivSpec);
            return cipher.doFinal(ciphertext, ivLen, ciphertext.length - ivLen);
        } else {
            cipher.init(Cipher.DECRYPT_MODE, SECRET_KEY);
            return cipher.doFinal(ciphertext);
        }
    }

    private static int getIVLength(Cipher cipher) {
        try {
            return cipher.getParameters().getParameterSpec(IvParameterSpec.class).getIV().length;
        } catch (Exception e) {
            return 0;
        }
    }

    // Test main
    public static void main(String[] args) throws Exception {
        String test = "SecretMessage";
        byte[] encrypted = encrypt(test.getBytes());
        System.out.println("Encrypted: " + Base64.getEncoder().encodeToString(encrypted));
        byte[] decrypted = decrypt(encrypted);
        System.out.println("Decrypted: " + new String(decrypted));
    }
}