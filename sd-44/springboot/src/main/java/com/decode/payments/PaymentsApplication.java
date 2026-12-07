/*
 * Video 44: Idempotency (Decode System Design)
 * PROBLEM:  Rahul taps Pay twice, or the "paid" response is lost and the app retries: charged twice.
 * SOLUTION: Idempotency-Key header + a key table with a unique key (PostgreSQL), saved response replayed,
 *           24 h dedupe window, and the same key passed on to the payment gateway.
 * Run: mvn spring-boot:run
 */
package com.decode.payments;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

@SpringBootApplication
@EnableScheduling
public class PaymentsApplication {

    public static void main(String[] args) { System.exit(SpringApplication.exit(SpringApplication.run(PaymentsApplication.class, args))); }

    private final PaymentGateway gateway;
    private final org.springframework.core.env.Environment env;
    public PaymentsApplication(PaymentGateway gateway, org.springframework.core.env.Environment env) { this.gateway = gateway; this.env = env; }

    @EventListener(ApplicationReadyEvent.class)
    public void demo() throws Exception {
        String base = "http://localhost:" + env.getProperty("local.server.port");
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setReadTimeout(1000);                                   // the app gives up after 1 s
        RestClient http = RestClient.builder().baseUrl(base).requestFactory(f).build();
        Map<String, Object> order = Map.of("user", "Rahul", "amount", 20000);

        // ---- PROBLEM 1: double tap ----
        ExecutorService two = Executors.newFixedThreadPool(2);
        Callable<String> tap = () -> http.post().uri("/naive/payments").body(order).retrieve().body(String.class);
        two.invokeAll(java.util.List.of(tap, tap));
        System.out.println("PROBLEM  Pay tapped twice:       gateway charges = " + gateway.charges.get() + ", Rahul paid " + gateway.rupeesCharged.get());

        // ---- PROBLEM 2: lost response, app retries ----
        reset(); gateway.slowMillis = 1500;
        try { http.post().uri("/naive/payments").body(order).retrieve().body(String.class); }
        catch (Exception e) { System.out.println("PROBLEM  response lost (timeout), app retries ..."); }
        gateway.slowMillis = 0;
        Thread.sleep(700);
        http.post().uri("/naive/payments").body(order).retrieve().body(String.class);
        System.out.println("PROBLEM  lost response + retry:  gateway charges = " + gateway.charges.get() + ", Rahul paid " + gateway.rupeesCharged.get());

        // ---- SOLUTION 1: double tap, same key ----
        reset();
        String key = UUID.randomUUID().toString();               // made ONCE when the checkout screen opens
        Callable<String> keyedTap = () -> {
            try { return http.post().uri("/payments").header("Idempotency-Key", key).body(order).retrieve().toEntity(String.class).getStatusCode().value() + ""; }
            catch (HttpClientErrorException e) { return e.getStatusCode().value() + " " + e.getResponseBodyAsString(); }
        };
        gateway.slowMillis = 300;
        var results = two.invokeAll(java.util.List.of(keyedTap, keyedTap));
        gateway.slowMillis = 0;
        var answers = new java.util.ArrayList<String>(); for (var r : results) answers.add(r.get()); java.util.Collections.sort(answers);
        System.out.println("SOLUTION Pay tapped twice:       answers = " + String.join(" | ", answers));
        System.out.println("SOLUTION                         gateway charges = " + gateway.charges.get() + ", Rahul paid " + gateway.rupeesCharged.get());

        // ---- SOLUTION 2: lost response, retry with the SAME key ----
        reset(); gateway.slowMillis = 1500;
        String key2 = UUID.randomUUID().toString();
        try { http.post().uri("/payments").header("Idempotency-Key", key2).body(order).retrieve().body(String.class); }
        catch (Exception e) { System.out.println("SOLUTION response lost (timeout), app retries with the same key ..."); }
        gateway.slowMillis = 0;
        Thread.sleep(700);
        var again = http.post().uri("/payments").header("Idempotency-Key", key2).body(order).retrieve().toEntity(String.class);
        System.out.println("SOLUTION retry answer:           " + again.getStatusCode().value() + " " + again.getBody()
                + " (Idempotent-Replayed: " + again.getHeaders().getFirst("Idempotent-Replayed") + ")");
        System.out.println("SOLUTION lost response + retry:  gateway charges = " + gateway.charges.get() + ", Rahul paid " + gateway.rupeesCharged.get());

        // ---- same key, different amount = client bug ----
        try { http.post().uri("/payments").header("Idempotency-Key", key2).body(Map.of("user", "Rahul", "amount", 25000)).retrieve().body(String.class); }
        catch (HttpClientErrorException e) { System.out.println("SOLUTION same key, new amount:   " + e.getStatusCode().value() + " " + e.getResponseBodyAsString()); }

        two.shutdown();
    }

    private void reset() { gateway.charges.set(0); gateway.rupeesCharged.set(0); }
}
