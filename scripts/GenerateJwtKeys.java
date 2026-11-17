import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;

class GenerateJwtKeys {
    public static void main(String[] args) throws Exception {
        Path directory = Path.of(args.length == 0 ? ".secrets" : args[0]);
        Files.createDirectories(directory);
        Path privatePath = directory.resolve("private.pem");
        Path publicPath = directory.resolve("public.pem");
        if (Files.exists(privatePath) || Files.exists(publicPath)) {
            throw new IllegalStateException("As chaves ja existem; rotacao deve ser explicita.");
        }
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        Files.writeString(privatePath, pem("PRIVATE KEY", pair.getPrivate().getEncoded()));
        Files.writeString(publicPath, pem("PUBLIC KEY", pair.getPublic().getEncoded()));
        System.out.println("Chaves locais criadas em " + directory.toAbsolutePath());
    }
    static String pem(String type, byte[] bytes) {
        return "-----BEGIN " + type + "-----\n"
            + Base64.getMimeEncoder(64, new byte[]{10}).encodeToString(bytes)
            + "\n-----END " + type + "-----\n";
    }
}
