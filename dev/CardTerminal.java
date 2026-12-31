import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;

/**
 * Plays card-1 and the terminal of a merchant, to try the API on your own machine. It shares no code
 * with the bank, like a real card.
 */
public class CardTerminal {

    // Git ignores target, so the private key cannot be committed. A real card never lets it out.
    private static final Path KEY = Path.of(System.getenv().getOrDefault("CARD_KEY", "target/card-1.key"));
    private static final String BANK = System.getenv().getOrDefault("BANK_URL", "http://localhost:8080");

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("new-key")) {
            createKey();
        } else if (args.length == 3 && args[0].equals("pay")) {
            pay(args[1], Long.parseLong(args[2]));
        } else if (args.length == 4 && args[0].equals("collect")) {
            send("/card-collections", """
                    {"merchantId": 3, "code": "%s", "holdId": %d, "amount": %d}
                    """.formatted(args[1], Long.parseLong(args[2]), Long.parseLong(args[3])));
        } else {
            System.out.println("Use: new-key, or: pay <code> <amount>, or: collect <code> <holdId> <amount>");
        }
    }

    private static void createKey() throws GeneralSecurityException, IOException {
        KeyPair keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Files.write(KEY, keys.getPrivate().getEncoded());
        System.out.printf("""
                The private key is in %s. Now give the bank the public key:

                docker compose exec postgres psql -U postgres \
                -c "UPDATE card SET public_key = '%s' WHERE token = 'card-1'"
                """, KEY, Base64.getEncoder().encodeToString(keys.getPublic().getEncoded()));
    }

    private static void pay(String code, long amount) throws Exception {
        long signedAt = Instant.now().getEpochSecond();
        String signature = sign("terminal-1\n%s\ncard-1\n3\n%d\n%d".formatted(code, amount, signedAt));
        String json = """
                {"terminalId": "terminal-1", "code": "%s", "cardToken": "card-1", "merchantId": 3, "amount": %d,
                 "signedAt": %d, "signature": "%s"}
                """.formatted(code, amount, signedAt, signature);
        send("/card-payments", json);
    }

    private static void send(String path, String json) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BANK + path))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)).build();
        HttpResponse<String> answer = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        System.out.println(json + answer.statusCode() + " " + answer.body());
    }

    private static String sign(String text) throws GeneralSecurityException, IOException {
        PKCS8EncodedKeySpec key = new PKCS8EncodedKeySpec(Files.readAllBytes(KEY));
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(KeyFactory.getInstance("Ed25519").generatePrivate(key));
        signer.update(text.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signer.sign());
    }
}
