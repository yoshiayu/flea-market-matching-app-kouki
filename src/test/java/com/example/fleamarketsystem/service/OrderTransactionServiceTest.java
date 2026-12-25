package com.example.fleamarketsystem.service;
import com.example.fleamarketsystem.entity.*;
import com.example.fleamarketsystem.repository.*;
import com.stripe.model.checkout.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderTransactionServiceTest {
    private AppOrderRepository orders; private ItemRepository items; private NotificationService notifications;
    private OrderTransactionService service; private User buyer, seller, other; private Item item; private AppOrder order;
    private User user(long id) { User u = new User(); u.setId(id); u.setRole("USER"); return u; }
    @BeforeEach void prepare() {
        orders=mock(AppOrderRepository.class); items=mock(ItemRepository.class); notifications=mock(NotificationService.class);
        service=new OrderTransactionService(orders,items,notifications);
        buyer=user(1); seller=user(2); other=user(3); seller.setStripeAccountId("acct_seller");
        order=StripeServiceTest.order(); order.setId(20L); order.setBuyer(buyer);
        item=new Item(); item.setId(10L); item.setSeller(seller); item.setPrice(order.getPrice()); order.setItem(item);
        when(items.findByIdForUpdate(10L)).thenReturn(Optional.of(item));
        when(orders.findByIdForUpdate(20L)).thenReturn(Optional.of(order));
    }
    @Test void rejectsOwnPurchaseAndOtherPendingBuyer() {
        assertThrows(IllegalStateException.class, () -> service.reserve(10L,seller,"acct_seller"));
        item.setStatus("決済待ち");
        when(orders.findByItemIdAndStatus(10L,"決済待ち")).thenReturn(Optional.of(order));
        assertThrows(IllegalStateException.class, () -> service.reserve(10L,other,"acct_seller"));
        assertSame(order,service.reserve(10L,buyer,"acct_seller"));
    }
    @Test void rejectsUnauthorizedShippingAndReceiving() {
        order.setStatus("購入済");
        assertThrows(IllegalStateException.class, () -> service.ship(20L,other));
        service.ship(20L,seller); assertEquals("発送済",order.getStatus());
        assertThrows(IllegalStateException.class, () -> service.receive(20L,other));
        service.receive(20L,buyer); assertEquals("受取済",order.getStatus());
    }
    @Test void repeatedPaidWebhookOnlyNotifiesOnce() {
        item.setStatus("決済待ち");
        Session s=StripeServiceTest.session(); when(s.getPaymentStatus()).thenReturn("paid");
        service.reconcile(20L,s,StripeServiceTest.intent()); service.reconcile(20L,s,StripeServiceTest.intent());
        assertEquals("購入済",order.getStatus()); assertEquals("売却済",item.getStatus());
        verify(notifications,times(2)).notifyUser(any(),anyString());
    }
    @Test void expirationReleasesItem() {
        item.setStatus("決済待ち");
        Session s=StripeServiceTest.session(); when(s.getPaymentStatus()).thenReturn("unpaid"); when(s.getStatus()).thenReturn("expired");
        service.reconcile(20L,s,null);
        assertEquals("キャンセル済",order.getStatus()); assertEquals("出品中",item.getStatus());
    }
}
