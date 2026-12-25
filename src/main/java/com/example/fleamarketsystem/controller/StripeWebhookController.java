package com.example.fleamarketsystem.controller;

import com.example.fleamarketsystem.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stripe.exception.StripeException;
import com.stripe.exception.SignatureVerificationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Set;

@RestController
public class StripeWebhookController {
    private static final Logger log = LoggerFactory.getLogger(StripeWebhookController.class);
    private static final Set<String> EVENTS = Set.of("checkout.session.completed", "checkout.session.expired");
    private final StripeService stripe;
    private final AppOrderService orders;
    private final ObjectMapper mapper;
    public StripeWebhookController(StripeService stripe, AppOrderService orders, ObjectMapper mapper) {
        this.stripe = stripe; this.orders = orders; this.mapper = mapper;
    }

    @PostMapping("/orders/stripe-webhook")
    public ResponseEntity<Void> webhook(@RequestBody String raw, @RequestHeader(value="Stripe-Signature", required=false) String signature) {
        if (!stripe.enabled()) return ResponseEntity.status(503).build();
        if (signature == null) return ResponseEntity.badRequest().build();
        try {
            var event = stripe.verifyEvent(raw, signature);
            if (!Boolean.FALSE.equals(event.getLivemode())) return ResponseEntity.badRequest().build();
            if (!EVENTS.contains(event.getType())) return ResponseEntity.ok().build();
            // 署名検証に成功した生JSONからIDのみ読み取り、SDKで最新のSessionを再取得する。
            var object = mapper.readTree(raw).path("data").path("object");
            if (!StripeService.INTEGRATION.equals(object.path("metadata").path("integration").asText())) return ResponseEntity.ok().build();
            String id = object.path("id").asText();
            if (!id.startsWith("cs_test_")) return ResponseEntity.badRequest().build();
            orders.processWebhook(id);
            return ResponseEntity.ok().build();
        } catch (SignatureVerificationException | com.fasterxml.jackson.core.JsonProcessingException e) {
            return ResponseEntity.badRequest().build();
        } catch (StripeException | RuntimeException e) {
            // 処理失敗は成功応答しない。Stripeの再配信・手動同期で回復できるようにする。
            log.warn("Stripe webhook processing failed: {}", e.getClass().getSimpleName());
            return ResponseEntity.status(500).build();
        }
    }
}
