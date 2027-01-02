package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.github.baobaoit.baofintech.signature.SignatureKey;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs the program of the README in its own process, and checks what it sends with the rules of the bank. */
class CardTerminalTest {

    @TempDir
    Path folder;

    @Test
    void sendsAPaymentThatTheBankAcceptsAsSigned() throws IOException {
        CompletableFuture<byte[]> received = new CompletableFuture<>();
        HttpServer bank = startBank("/card-payments", received);
        String instructions = run(bank, "new-key");
        String answer = run(bank, "pay", "A1", "80000");
        bank.stop(0);

        assertThat(answer).contains("\n200 ");
        JsonNode sent = JsonMapper.shared().readTree(received.join());
        CardPayment payment = new CardPayment(sent.get("terminalId").asString(), sent.get("code").asString(),
                new CardToken(sent.get("cardToken").asString()), sent.get("merchantId").asLong(),
                sent.get("amount").asLong());
        CardSignature signature = new CardSignature(sent.get("signedAt").asLong(), sent.get("signature").asString());
        assertThat(payment).isEqualTo(new CardPayment("terminal-1", "A1", new CardToken("card-1"), 3, 80_000));
        String text = payment.textToSign(signature.signedAt());
        assertThat(savedKey(instructions, "card SET public_key = '").signed(text, signature.value())).isTrue();
        assertThat(savedKey(instructions, "'terminal-1', 3, '")
                .signed(text, sent.get("terminalSignature").asString())).isTrue();
    }

    @Test
    void sendsACollectionThatTheMerchantSigned() throws IOException {
        CompletableFuture<byte[]> received = new CompletableFuture<>();
        HttpServer bank = startBank("/card-collections", received);
        String instructions = run(bank, "new-key");
        String answer = run(bank, "collect", "C1", "5", "60000");
        bank.stop(0);

        assertThat(answer).contains("\n200 ");
        JsonNode sent = JsonMapper.shared().readTree(received.join());
        String signature = sent.path("signature").asString();
        assertThat(sent).isEqualTo(JsonMapper.shared().readTree("""
                {"merchantId": 3, "code": "C1", "holdId": 5, "amount": 60000, "signature": "%s"}
                """.formatted(signature)));
        assertThat(savedKey(instructions, "merchant SET public_key = '")
                .signed(new CardCollection(3, "C1", 5, 60_000).textToSign(), signature)).isTrue();
    }

    // The key is in the SQL that the program prints, after the given words and before the next quote.
    private static SignatureKey savedKey(String instructions, String before) {
        return SignatureKey.parse(instructions.split(Pattern.quote(before))[1].split("'")[0]);
    }

    private static HttpServer startBank(String path, CompletableFuture<byte[]> received) throws IOException {
        HttpServer bank = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        bank.createContext(path, exchange -> {
            received.complete(exchange.getRequestBody().readAllBytes());
            exchange.sendResponseHeaders(200, -1);
        });
        bank.start();
        return bank;
    }

    private String run(HttpServer bank, String... arguments) throws IOException {
        return run(folder, "http://localhost:" + bank.getAddress().getPort(), arguments);
    }

    static String run(Path folder, String bankUrl, String... arguments) throws IOException {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), "dev/CardTerminal.java"));
        command.addAll(List.of(arguments));
        ProcessBuilder program = new ProcessBuilder(command).redirectErrorStream(true);
        program.environment().put("KEY_FOLDER", folder.toString());
        program.environment().put("BANK_URL", bankUrl);
        return new String(program.start().getInputStream().readAllBytes());
    }
}
