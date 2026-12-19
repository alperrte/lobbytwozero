package com.ltz.auth.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.ltz.auth.application.port.VerificationCodeMail;
import com.ltz.auth.infrastructure.config.DevSmtpProperties;

/**
 * Dev SMTP adaptörü EHLO adını ve Message-ID alan adını yapılandırılmış gönderen adresinden alır; Angus Mail'in
 * varsayılan davranışı olan ters DNS sorgusuna (InetAddress.getCanonicalHostName) düşmez. DNS yanıtsız makinelerde
 * o sorgu her çağrıda saniyelerce bloke olur ve e-posta teslimini geciktirirdi. Doğrulama zamanlamaya değil,
 * sunucunun gördüğü adlara dayanır; bu yüzden makineden bağımsız ve deterministiktir.
 */
class DevSmtpLocalNameTest {

    private static final String SENDER = "no-reply@ltz.local";

    /** EHLO adı ve Message-ID alan adı gönderen adresinden gelir. */
    @Test
    void ehloAdiVeMessageIdAlanAdiYapilandirilmisGondericiAdresindenGelir() throws Exception {
        List<String> transcript = new CopyOnWriteArrayList<>();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread smtp = Thread.ofPlatform().daemon().start(() -> serveOneMessage(server, transcript));
            DevSmtpVerificationMailAdapter adapter = new DevSmtpVerificationMailAdapter(new DevSmtpProperties(
                    "127.0.0.1", server.getLocalPort(), Duration.ofSeconds(3), Duration.ofSeconds(5), SENDER));

            adapter.sendVerificationCode(new VerificationCodeMail(UUID.randomUUID(), UUID.randomUUID(),
                    "alici@example.test", "123456", Duration.ofMinutes(10)));

            smtp.join(TimeUnit.SECONDS.toMillis(10));
        }

        assertThat(transcript).anyMatch(line -> line.equalsIgnoreCase("EHLO ltz.local"))
                .anyMatch(line -> line.regionMatches(true, 0, "Message-ID:", 0, 11) && line.endsWith("@ltz.local>"))
                .contains("MAIL FROM:<" + SENDER + ">");
    }

    /** Tek bir mesajlık sahte SMTP oturumu yürütür ve satırları kaydeder. */
    private static void serveOneMessage(ServerSocket server, List<String> transcript) {
        try (Socket socket = server.accept();
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            reply(out, "220 fake-smtp ready");
            boolean data = false;
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                transcript.add(line);
                if (data) {
                    if (line.equals(".")) {
                        data = false;
                        reply(out, "250 queued");
                    }
                } else if (line.regionMatches(true, 0, "EHLO", 0, 4)) {
                    reply(out, "250 fake-smtp");
                } else if (line.regionMatches(true, 0, "DATA", 0, 4)) {
                    data = true;
                    reply(out, "354 end with <CRLF>.<CRLF>");
                } else if (line.regionMatches(true, 0, "QUIT", 0, 4)) {
                    reply(out, "221 bye");
                    return;
                } else {
                    reply(out, "250 ok");
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** SMTP yanıt satırını yazar. */
    private static void reply(BufferedWriter out, String line) throws IOException {
        out.write(line);
        out.write("\r\n");
        out.flush();
    }
}
