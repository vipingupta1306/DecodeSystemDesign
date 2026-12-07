package com.decode.payments.problem;

import com.decode.payments.PaymentGateway;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** PROBLEM: every request charges. Two clicks = two charges. A retry after a lost response = two charges. */
@RestController
public class NaivePaymentController {
    private final PaymentGateway gateway;
    public NaivePaymentController(PaymentGateway gateway) { this.gateway = gateway; }

    @PostMapping("/naive/payments")
    public Map<String, Object> pay(@RequestBody Map<String, Object> body) {
        String id = gateway.charge((String) body.get("user"), (Integer) body.get("amount"), null);
        return Map.of("paymentId", id, "status", "PAID");
    }
}
