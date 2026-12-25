package com.example.fleamarketsystem.service;

import com.example.fleamarketsystem.entity.AppOrder;
import com.stripe.exception.StripeException;
import com.stripe.model.*;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class StripeService {
    public static final String INTEGRATION = "flea-market-kouki-v2";
    private final String secretKey;
    private final String webhookSecret;
    private final String baseUrl;

    public StripeService(@Value("${stripe.secret-key}") String secretKey,
                         @Value("${stripe.webhook-secret}") String webhookSecret,
                         @Value("${app.base-url}") String baseUrl) {
        this.secretKey = secretKey;
        this.webhookSecret = webhookSecret;
        URI uri = URI.create(baseUrl);
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme()) &&
                     ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()))))) {
            throw new IllegalArgumentException("APP_BASE_URLにはHTTPSまたはlocalhostのHTTPを指定してください。");
        }
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        if (!secretKey.isBlank() && !secretKey.startsWith("sk_test_")) {
            throw new IllegalArgumentException("この教材はStripeテスト環境専用です。");
        }
        if (!webhookSecret.isBlank() && !webhookSecret.startsWith("whsec_")) {
            throw new IllegalArgumentException("STRIPE_WEBHOOK_SECRETの形式が不正です。");
        }
    }

    public boolean enabled() {
        return secretKey.startsWith("sk_test_") && webhookSecret.startsWith("whsec_");
    }
    public void requireEnabled() {
        if (!enabled()) throw new IllegalStateException("StripeテストキーとWebhook署名キーを設定してください。");
    }
    private RequestOptions options(String idempotencyKey) {
        requireEnabled();
        var builder = RequestOptions.builder().setApiKey(secretKey).setConnectTimeout(5000).setReadTimeout(15000);
        if (idempotencyKey != null) builder.setIdempotencyKey(idempotencyKey);
        return builder.build();
    }

    // JPYは最小通貨単位が1円。100倍しない。
    public static long amountJpy(BigDecimal price) {
        long value = price.longValueExact();
        if (value < 100 || value > 9_999_999) throw new IllegalArgumentException("価格は100〜9,999,999円の整数です。");
        return value;
    }
    public static long feeJpy(BigDecimal price) {
        return BigDecimal.valueOf(amountJpy(price)).multiply(new BigDecimal("0.10"))
                .setScale(0, RoundingMode.DOWN).longValueExact();
    }

    // Accounts v1のcontroller propertiesを使い、本人確認はStripeの画面で実施。
    public Account createConnectedAccount(String key) throws StripeException {
        Map<String, Object> params = Map.of(
                "country", "JP",
                "controller", Map.of(
                        "fees", Map.of("payer", "application"),
                        "losses", Map.of("payments", "application"),
                        "requirement_collection", "stripe",
                        "stripe_dashboard", Map.of("type", "express")),
                "capabilities", Map.of(
                        "card_payments", Map.of("requested", true),
                        "transfers", Map.of("requested", true)),
                "metadata", Map.of("integration", INTEGRATION, "connect_key", key));
        return Account.create(params, options("connect-" + key));
    }
    public Account retrieveAccount(String id) throws StripeException {
        return Account.retrieve(id, options(null));
    }
    public boolean ready(Account account) {
        return Boolean.TRUE.equals(account.getDetailsSubmitted()) &&
                Boolean.TRUE.equals(account.getChargesEnabled()) &&
                Boolean.TRUE.equals(account.getPayoutsEnabled()) &&
                account.getCapabilities() != null && "active".equals(account.getCapabilities().getTransfers());
    }
    public String onboardingUrl(String accountId) throws StripeException {
        AccountLink link = AccountLink.create(Map.of(
                "account", accountId, "type", "account_onboarding",
                "return_url", baseUrl + "/my-page/connect",
                "refresh_url", baseUrl + "/my-page/connect?refresh=1"), options(null));
        return link.getUrl();
    }

    public Session createCheckout(AppOrder order) throws StripeException {
        // 金額・送金先・手数料はDBのスナップショットのみを使用する。
        Map<String, Object> metadata = Map.of("integration", INTEGRATION, "order_key", order.getCheckoutKey());
        Map<String, Object> params = Map.of(
                "mode", "payment",
                "payment_method_types", List.of("card"),
                "client_reference_id", order.getCheckoutKey(),
                "success_url", baseUrl + "/orders/" + order.getId() + "/result",
                "cancel_url", baseUrl + "/orders/" + order.getId() + "/result",
                "metadata", metadata,
                "line_items", List.of(Map.of(
                        "quantity", 1L,
                        "price_data", Map.of("currency", "jpy", "unit_amount", amountJpy(order.getPrice()),
                                "product_data", Map.of("name", order.getItem().getName())))),
                "payment_intent_data", Map.of(
                        "application_fee_amount", order.getApplicationFee(),
                        "transfer_data", Map.of("destination", order.getDestinationAccountId()),
                        "metadata", metadata));
        return Session.create(params, options("checkout-" + order.getCheckoutKey()));
    }
    public Session retrieveCheckout(String id) throws StripeException {
        return Session.retrieve(id, options(null));
    }
    public Session expireCheckout(Session session) throws StripeException {
        return session.expire(options("expire-" + session.getId()));
    }

    public Event verifyEvent(String raw, String signature) throws StripeException {
        requireEnabled();
        return Webhook.constructEvent(raw, signature, webhookSecret);
    }

    // 決済確定時はStripeからPaymentIntentを再取得し、実際の決済条件まで照合する。
    public PaymentIntent retrievePaidIntent(Session session) throws StripeException {
        if (!"paid".equals(session.getPaymentStatus()) || session.getPaymentIntent() == null) return null;
        return PaymentIntent.retrieve(session.getPaymentIntent(), options(null));
    }

    public static void verifySession(AppOrder order, Session session) {
        Map<String, String> meta = session.getMetadata();
        if (!Boolean.FALSE.equals(session.getLivemode()) || !"payment".equals(session.getMode())
                || !"jpy".equals(session.getCurrency())
                || !Objects.equals(session.getAmountTotal(), amountJpy(order.getPrice()))
                || meta == null || !INTEGRATION.equals(meta.get("integration"))
                || !order.getCheckoutKey().equals(meta.get("order_key"))
                || !order.getCheckoutKey().equals(session.getClientReferenceId())
                || (order.getCheckoutSessionId() != null && !order.getCheckoutSessionId().equals(session.getId()))) {
            throw new IllegalStateException("決済セッションと注文の照合に失敗しました。");
        }
    }
    public static void verifyPaidIntent(AppOrder order, Session session, PaymentIntent intent) {
        if (intent == null || !Boolean.FALSE.equals(intent.getLivemode()) ||
                !"succeeded".equals(intent.getStatus()) || !"jpy".equals(intent.getCurrency()) ||
                !Objects.equals(intent.getId(), session.getPaymentIntent()) ||
                !Objects.equals(intent.getAmountReceived(), amountJpy(order.getPrice())) ||
                !Objects.equals(intent.getApplicationFeeAmount(), order.getApplicationFee()) ||
                intent.getTransferData() == null ||
                !order.getDestinationAccountId().equals(intent.getTransferData().getDestination()) ||
                intent.getMetadata() == null || !order.getCheckoutKey().equals(intent.getMetadata().get("order_key"))) {
            throw new IllegalStateException("決済金額・通貨・送金先・手数料の照合に失敗しました。");
        }
    }
}
