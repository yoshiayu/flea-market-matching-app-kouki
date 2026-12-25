package com.example.fleamarketsystem.service;

import com.example.fleamarketsystem.entity.*;
import com.example.fleamarketsystem.repository.*;
import com.stripe.model.PaymentIntent;
import com.stripe.model.checkout.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class OrderTransactionService {
    public static final String PENDING = "決済待ち";
    public static final String PAID = "購入済";
    public static final String SHIPPED = "発送済";
    public static final String RECEIVED = "受取済";
    public static final String CANCELLED = "キャンセル済";
    private final AppOrderRepository orders;
    private final ItemRepository items;
    private final NotificationService notifications;

    public OrderTransactionService(AppOrderRepository orders, ItemRepository items, NotificationService notifications) {
        this.orders = orders; this.items = items; this.notifications = notifications;
    }

    // トランザクションを短く保つ。Stripe APIの呼び出しはこのクラスの外。
    @Transactional
    public AppOrder reserve(Long itemId, User buyer, String verifiedAccount) {
        Item item = items.findByIdForUpdate(itemId).orElseThrow(() -> new IllegalArgumentException("商品が見つかりません。"));
        if (item.getSeller().getId().equals(buyer.getId())) throw new IllegalStateException("自分の商品は購入できません。");
        if ("決済待ち".equals(item.getStatus())) {
            AppOrder pending = orders.findByItemIdAndStatus(itemId, PENDING).orElseThrow();
            if (pending.getBuyer().getId().equals(buyer.getId())) return pending;
            throw new IllegalStateException("他の購入者が決済手続き中です。");
        }
        if (!"出品中".equals(item.getStatus())) throw new IllegalStateException("この商品は購入できません。");
        if (!verifiedAccount.equals(item.getSeller().getStripeAccountId()) || item.getSeller().isBanned() || !item.getSeller().isEnabled())
            throw new IllegalStateException("出品者の決済連携が完了していません。");

        AppOrder order = new AppOrder();
        order.setItem(item); order.setBuyer(buyer); order.setPrice(item.getPrice());
        order.setStatus(PENDING); order.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        order.setCheckoutKey(UUID.randomUUID().toString());
        order.setDestinationAccountId(verifiedAccount);
        order.setApplicationFee(StripeService.feeJpy(order.getPrice()));
        item.setStatus("決済待ち");
        return orders.saveAndFlush(order);
    }

    @Transactional
    public AppOrder reconcile(Long orderId, Session session, PaymentIntent intent) {
        AppOrder order = orders.findByIdForUpdate(orderId).orElseThrow(() -> new IllegalArgumentException("注文が見つかりません。"));
        StripeService.verifySession(order, session);
        // Session IDが未保存のままWebhookが先着しても、UUIDと金額を照合して結び付ける。
        order.setCheckoutSessionId(session.getId());
        if ("paid".equals(session.getPaymentStatus())) {
            StripeService.verifyPaidIntent(order, session, intent);
            if (CANCELLED.equals(order.getStatus())) throw new IllegalStateException("キャンセル済み注文の決済を要確認。");
            if (PENDING.equals(order.getStatus())) {
                Item item = items.findByIdForUpdate(order.getItem().getId()).orElseThrow();
                if (!"決済待ち".equals(item.getStatus())) throw new IllegalStateException("商品状態の不整合。");
                order.setPaymentIntentId(intent.getId());
                order.setStatus(PAID);
                order.setPaidAt(LocalDateTime.now(ZoneOffset.UTC));
                item.setStatus("売却済");
                notifications.notifyUser(item.getSeller(), "商品が購入されました。注文番号: " + order.getId());
                notifications.notifyUser(order.getBuyer(), "決済が完了しました。注文番号: " + order.getId());
            }
        } else if ("expired".equals(session.getStatus()) && PENDING.equals(order.getStatus())) {
            Item item = items.findByIdForUpdate(order.getItem().getId()).orElseThrow();
            if (!"決済待ち".equals(item.getStatus())) throw new IllegalStateException("商品状態の不整合。");
            order.setStatus(CANCELLED);
            item.setStatus("出品中");
        }
        // 重複Webhook/同期処理は状態を巻き戻さず、通知や発送を重複させない。
        return order;
    }

    @Transactional
    public void ship(Long id, User seller) {
        AppOrder order = orders.findByIdForUpdate(id).orElseThrow(() -> new IllegalArgumentException("注文が見つかりません。"));
        if (!order.getItem().getSeller().getId().equals(seller.getId()) || !PAID.equals(order.getStatus()))
            throw new IllegalStateException("発送可能な自分の販売注文ではありません。");
        order.setStatus(SHIPPED);
        notifications.notifyUser(order.getBuyer(), "商品が発送されました。注文番号: " + order.getId());
    }

    @Transactional
    public void receive(Long id, User buyer) {
        AppOrder order = orders.findByIdForUpdate(id).orElseThrow(() -> new IllegalArgumentException("注文が見つかりません。"));
        if (!order.getBuyer().getId().equals(buyer.getId()) || !SHIPPED.equals(order.getStatus()))
            throw new IllegalStateException("受取可能な自分の注文ではありません。");
        order.setStatus(RECEIVED);
        notifications.notifyUser(order.getItem().getSeller(), "受取確認が完了しました。注文番号: " + order.getId());
    }
}
