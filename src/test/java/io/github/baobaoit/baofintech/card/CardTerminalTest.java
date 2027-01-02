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
        SignatureKey key = SignatureKey.parse(instructions.split("'")[1]);
        assertThat(key.signed(payment.textToSign(signature.signedAt()), signature.value())).isTrue();
    }

    @Test
    void sendsACollection() throws IOException {
        CompletableFuture<byte[]> received = new CompletableFuture<>();
        HttpServer bank = startBank("/card-collections", received);
        String answer = run(bank, "collect", "C1", "5", "60000");
        bank.stop(0);

        assertThat(answer).contains("\n200 ");
        assertThat(JsonMapper.shared().readTree(received.join())).isEqualTo(JsonMapper.shared()
                .readTree("{\"merchantId\": 3, \"code\": \"C1\", \"holdId\": 5, \"amount\": 60000}"));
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
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), "dev/CardTerminal.java"));
        command.addAll(List.of(arguments));
        ProcessBuilder program = new ProcessBuilder(command).redirectErrorStream(true);
        program.environment().put("CARD_KEY", folder.resolve("card-1.key").toString());
        program.environment().put("BANK_URL", "http://localhost:" + bank.getAddress().getPort());
        return new String(program.start().getInputStream().readAllBytes());
    }
}
