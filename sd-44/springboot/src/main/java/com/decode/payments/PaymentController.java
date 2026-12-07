package com.decode.payments;

import org.springframework.http.ResponseEntity;
import org.springframework.util.DigestUtils;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/** SOLUTION: same payment API, now with an Idempotency-Key header. */
@RestController
public class PaymentController {
    private final PaymentGateway gateway;
    private final IdempotencyStore keys;

    public PaymentController(PaymentGateway gateway, IdempotencyStore keys) { this.gateway = gateway; this.keys = keys; }

    @PostMapping("/payments")
    public ResponseEntity<String> pay(@RequestHeader("Idempotency-Key") String key, @RequestBody Map<String, Object> body) {
        String hash = DigestUtils.md5DigestAsHex(body.toString().getBytes(StandardCharsets.UTF_8));

        if (!keys.tryStart(key, hash)) {                                   // seen this key before
            Map<String, Object> row = keys.find(key);
            if (!hash.equals(row.get("REQUEST_HASH")))
                return ResponseEntity.unprocessableEntity().body("{\"error\":\"key reused with a different request\"}");
            if ("IN_PROGRESS".equals(row.get("STATUS")))
                return ResponseEntity.status(409).body("{\"error\":\"same payment is in progress, retry in a moment\"}");
            return ResponseEntity.status((Integer) row.get("RESPONSE_CODE"))
                    .header("Idempotent-Replayed", "true").body((String) row.get("RESPONSE_BODY")); // saved answer, no new charge
        }

        try {
            String paymentId = gateway.charge((String) body.get("user"), (Integer) body.get("amount"), key);  // pass the key on
            String response = "{\"paymentId\":\"" + paymentId + "\",\"status\":\"PAID\"}";
            keys.complete(key, 201, response);
            return ResponseEntity.status(201).body(response);
        } catch (RuntimeException e) {
            keys.forget(key);                                              // nothing charged: let the client retry
            throw e;
        }
    }
}
