package com.example.fleamarketsystem.service;

import com.example.fleamarketsystem.entity.*;
import com.example.fleamarketsystem.repository.*;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static com.example.fleamarketsystem.service.OrderTransactionService.*;

@Service
public class AppOrderService {
    private final AppOrderRepository orders;
    private final ItemRepository items;
    private final StripeService stripe;
    private final OrderTransactionService transactions;

    public AppOrderService(AppOrderRepository orders, ItemRepository items, StripeService stripe, OrderTransactionService transactions) {
        this.orders = orders; this.items = items; this.stripe = stripe; this.transactions = transactions;
    }

    public AppOrder getBuyerOrder(Long id, User buyer) {
        AppOrder order = orders.findById(id).orElseThrow(() -> new IllegalArgumentException("注文が見つかりません。"));
        if (!order.getBuyer().getId().equals(buyer.getId())) throw new IllegalArgumentException("注文が見つかりません。");
        return order;
    }

    public AppOrder initiatePurchase(Long itemId, User buyer) throws StripeException {
        stripe.requireEnabled();
        Item item = items.findById(itemId).orElseThrow(() -> new IllegalArgumentException("商品が見つかりません。"));
        if (item.getSeller().getId().equals(buyer.getId())) throw new IllegalStateException("自分の商品は購入できません。");
        String account = item.getSeller().getStripeAccountId();
        if (account == null || !stripe.ready(stripe.retrieveAccount(account))) throw new IllegalStateException("出品者のStripe連携が完了していません。");
        return transactions.reserve(itemId, buyer, account);
    }

    // 予約をコミットした後、安定した冪等キーでCheckoutを作成する。
    private Session checkoutFor(AppOrder order) throws StripeException {
        if (order.getCheckoutSessionId() != null) return stripe.retrieveCheckout(order.getCheckoutSessionId());
        if (order.getCreatedAt().isBefore(LocalDateTime.now(ZoneOffset.UTC).minusHours(23))) {
            // Stripe冪等キーの保持期間を超えて新しいセッションを作らない。手動照合対象。
            throw new IllegalStateException("決済要求の照合が必要です。講師に相談してください。");
        }
        return stripe.createCheckout(order);
    }

    public String checkoutUrl(Long id, User buyer) throws StripeException {
        AppOrder order = getBuyerOrder(id, buyer);
        if (!PENDING.equals(order.getStatus())) return null;
        Session session = checkoutFor(order);
        AppOrder reconciled = reconcile(session);
        if (PENDING.equals(reconciled.getStatus()) && "open".equals(session.getStatus())) return session.getUrl();
        return null;
    }

    public void sync(Long id, User buyer) throws StripeException {
        AppOrder order = getBuyerOrder(id, buyer);
        if (order.getCheckoutSessionId() != null) reconcile(stripe.retrieveCheckout(order.getCheckoutSessionId()));
    }

    public void cancel(Long id, User buyer) throws StripeException {
        AppOrder order = getBuyerOrder(id, buyer);
        if (!PENDING.equals(order.getStatus())) throw new IllegalStateException("決済待ちの注文だけキャンセル可能です。");
        // ID未保存でも冪等作成で既存セッションを取得し、Stripe側の失効を確認してから在庫を戻す。
        Session session = checkoutFor(order);
        StripeService.verifySession(order, session);
        if ("open".equals(session.getStatus())) session = stripe.expireCheckout(session);
        reconcile(session);
    }

    public AppOrder reconcile(Session session) throws StripeException {
        String key = session.getMetadata() == null ? null : session.getMetadata().get("order_key");
        if (key == null) throw new IllegalStateException("注文キーがありません。");
        AppOrder order = orders.findByCheckoutKey(key).orElseThrow(() -> new IllegalStateException("対応する注文がありません。"));
        StripeService.verifySession(order, session);
        return transactions.reconcile(order.getId(), session, stripe.retrievePaidIntent(session));
    }

    public void processWebhook(String sessionId) throws StripeException {
        reconcile(stripe.retrieveCheckout(sessionId));
    }

    public List<AppOrder> getAllOrders() { return orders.findAll(); }
    public List<AppOrder> getOrdersByBuyer(User buyer) { return orders.findByBuyerOrderByIdDesc(buyer); }
    public List<AppOrder> getOrdersBySeller(User seller) { return orders.findByItem_SellerAndStatusInOrderByIdDesc(seller, List.of(PAID, SHIPPED, RECEIVED)); }
    public Optional<AppOrder> getOrderById(Long id) { return orders.findById(id); }
    public void markOrderAsShipped(Long id, User seller) { transactions.ship(id, seller); }
    public void markOrderAsReceived(Long id, User buyer) { transactions.receive(id, buyer); }

    // 日次集計は日本時間をUTCに変換してDBで集計する。
    private LocalDateTime utcStart(LocalDate day) {
        return day.atStartOfDay(ZoneId.of("Asia/Tokyo")).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
    public BigDecimal getTotalSales(LocalDate start, LocalDate end) {
        return orders.sumPaid(utcStart(start), utcStart(end.plusDays(1)));
    }
    public Map<String, Long> getOrderCountByStatus(LocalDate start, LocalDate end) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Object[] row : orders.countStatuses(utcStart(start), utcStart(end.plusDays(1)))) {
            result.put((String) row[0], (Long) row[1]);
        }
        return result;
    }
}
