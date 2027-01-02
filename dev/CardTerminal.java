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
 * Plays card-1, a terminal and its merchant, to try the API on your own machine. It shares no code
 * with the bank, like a real card.
 */
public class CardTerminal {

    // Git ignores target, so the private keys cannot be committed. Real ones are kept apart: a shop
    // that stored its key in the terminal would lose both in one theft.
    private static final Path FOLDER = Path.of(System.getenv().getOrDefault("KEY_FOLDER", "target"));
    private static final String BANK = System.getenv().getOrDefault("BANK_URL", "http://localhost:8080");

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("new-key")) {
            createKeys();
        } else if (args.length == 3 && args[0].equals("pay")) {
            pay(args[1], Long.parseLong(args[2]));
        } else if (args.length == 4 && args[0].equals("collect")) {
            collect(args[1], Long.parseLong(args[2]), Long.parseLong(args[3]));
        } else {
            System.out.println("Use: new-key, or: pay <code> <amount>, or: collect <code> <holdId> <amount>");
        }
    }

    private static void createKeys() throws GeneralSecurityException, IOException {
        System.out.printf("""
                The private keys of the card, terminal and merchant are in %s. Now give the bank the public keys:

                docker compose exec postgres psql -U postgres \
                -c "UPDATE card SET public_key = '%s' WHERE token = 'card-1'; \
                INSERT INTO terminal (id, merchant_id, public_key) VALUES ('terminal-1', 3, '%s') \
                ON CONFLICT (id) DO UPDATE SET public_key = excluded.public_key; \
                UPDATE merchant SET public_key = '%s' WHERE account_id = 3"
                """, FOLDER, createKey("card-1"), createKey("terminal-1"), createKey("merchant-3"));
    }

    private static String createKey(String owner) throws GeneralSecurityException, IOException {
        KeyPair keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Files.write(keyOf(owner), keys.getPrivate().getEncoded());
        return Base64.getEncoder().encodeToString(keys.getPublic().getEncoded());
    }

    private static Path keyOf(String owner) {
        return FOLDER.resolve(owner + ".key");
    }

    private static void pay(String code, long amount) throws Exception {
        long signedAt = Instant.now().getEpochSecond();
        // The card proves that the customer pays, and the terminal where the request comes from.
        String text = "terminal-1\n%s\ncard-1\n3\n%d\n%d".formatted(code, amount, signedAt);
        String json = """
                {"terminalId": "terminal-1", "code": "%s", "cardToken": "card-1", "merchantId": 3, "amount": %d,
                 "signedAt": %d, "signature": "%s",
                 "terminalSignature": "%s"}
                """.formatted(code, amount, signedAt, sign("card-1", text), sign("terminal-1", text));
        send("/card-payments", json);
    }

    private static void collect(String code, long hold, long amount) throws Exception {
        String signature = sign("merchant-3", "collect\n3\n%s\n%d\n%d".formatted(code, hold, amount));
        send("/card-collections", """
                {"merchantId": 3, "code": "%s", "holdId": %d, "amount": %d,
                 "signature": "%s"}
                """.formatted(code, hold, amount, signature));
    }

    private static void send(String path, String json) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BANK + path))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)).build();
        HttpResponse<String> answer = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        System.out.println(json + answer.statusCode() + " " + answer.body());
    }

    private static String sign(String owner, String text) throws GeneralSecurityException, IOException {
        PKCS8EncodedKeySpec key = new PKCS8EncodedKeySpec(Files.readAllBytes(keyOf(owner)));
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(KeyFactory.getInstance("Ed25519").generatePrivate(key));
        signer.update(text.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signer.sign());
    }
}
