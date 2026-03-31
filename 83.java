import javax.crypto.*;
import javax.crypto.spec.*;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.spec.*;
import java.util.*;

public class FileCrypto {
    private static final String ALGORITHM = "AES/CBC/PKCS5Padding";
    private static final int KEY_LENGTH = 256;
    private static final int SALT_LENGTH = 16;
    private static final int IV_LENGTH = 16;
    private static final int ITERATIONS = 65536;

    public static void main(String[] args) {
        if (args.length != 3 || (!args[0].equals("-e") && !args[0].equals("-d"))) {
            System.out.println("Usage: java FileCrypto -e|-d <inputFile> <outputFile>");
            return;
        }

        try {
            char[] password = System.console().readPassword("Enter password: ");
            if (args[0].equals("-e")) {
                encryptFile(password, Paths.get(args[1]), Paths.get(args[2]));
            } else {
                decryptFile(password, Paths.get(args[1]), Paths.get(args[2]));
            }
            Arrays.fill(password, ' ');
            System.out.println("Operation completed successfully");
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
        }
    }

    public static void encryptFile(char[] password, Path inputPath, Path outputPath) 
            throws IOException, GeneralSecurityException {
        byte[] salt = new byte[SALT_LENGTH];
        SecureRandom.getInstanceStrong().nextBytes(salt);

        SecretKey key = deriveKey(password, salt);
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(Cipher.ENCRYPT_MODE, key);

        byte[] iv = cipher.getIV();
        
        try (OutputStream out = Files.newOutputStream(outputPath);
             BufferedOutputStream bout = new BufferedOutputStream(out)) {
            
            bout.write(salt);
            bout.write(iv);
            
            try (InputStream in = Files.newInputStream(inputPath);
                 CipherInputStream cin = new CipherInputStream(in, cipher)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = cin.read(buffer)) != -1) {
                    bout.write(buffer, 0, bytesRead);
                }
            }
        }
    }

    public static void decryptFile(char[] password, Path inputPath, Path outputPath) 
            throws IOException, GeneralSecurityException {
        try (InputStream in = Files.newInputStream(inputPath);
             BufferedInputStream bin = new BufferedInputStream(in)) {
            
            byte[] salt = bin.readNBytes(SALT_LENGTH);
            byte[] iv = bin.readNBytes(IV_LENGTH);
            
            SecretKey key = deriveKey(password, salt);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new IvParameterSpec(iv));

            try (OutputStream out = Files.newOutputStream(outputPath);
                 CipherOutputStream cout = new CipherOutputStream(out, cipher)) {
                
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = bin.read(buffer)) != -1) {
                    cout.write(buffer, 0, bytesRead);
                }
            }
        }
    }

    private static SecretKey deriveKey(char[] password, byte[] salt) 
            throws NoSuchAlgorithmException, InvalidKeySpecException {
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        KeySpec spec = new PBEKeySpec(
            password, 
            salt, 
            ITERATIONS, 
            KEY_LENGTH
        );
        return new SecretKeySpec(factory.generateSecret(spec).getEncoded(), "AES");
    }
}