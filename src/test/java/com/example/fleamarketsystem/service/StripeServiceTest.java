package com.example.fleamarketsystem.service;
import com.example.fleamarketsystem.entity.AppOrder;
import com.stripe.model.PaymentIntent;
import com.stripe.model.checkout.Session;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StripeServiceTest {
    @Test void jpyIsNotMultipliedBy100() {
        assertEquals(1500, StripeService.amountJpy(new BigDecimal("1500")));
        assertEquals(150, StripeService.feeJpy(new BigDecimal("1500")));
        assertEquals(15, StripeService.feeJpy(new BigDecimal("159")));
        assertThrows(ArithmeticException.class, () -> StripeService.amountJpy(new BigDecimal("100.5")));
        assertThrows(IllegalArgumentException.class, () -> StripeService.amountJpy(new BigDecimal("99")));
    }
    @Test void liveKeysRejectedAndEmptyKeysDisablePayment() {
        assertFalse(new StripeService("", "", "http://localhost:8080").enabled());
        assertThrows(IllegalArgumentException.class, () -> new StripeService("sk_live_invalid", "", "http://localhost:8080"));
    }
    static AppOrder order() {
        AppOrder o = new AppOrder();
        o.setPrice(new BigDecimal("1500")); o.setCheckoutKey("test-key");
        o.setCheckoutSessionId("cs_test_order"); o.setDestinationAccountId("acct_seller"); o.setApplicationFee(150);
        return o;
    }
    static Session session() {
        Session s = mock(Session.class);
        when(s.getId()).thenReturn("cs_test_order");
        when(s.getLivemode()).thenReturn(false); when(s.getMode()).thenReturn("payment");
        when(s.getCurrency()).thenReturn("jpy"); when(s.getAmountTotal()).thenReturn(1500L);
        when(s.getMetadata()).thenReturn(Map.of("integration", StripeService.INTEGRATION, "order_key", "test-key"));
        when(s.getClientReferenceId()).thenReturn("test-key");
        when(s.getPaymentIntent()).thenReturn("pi_test_order");
        return s;
    }
    static PaymentIntent intent() {
        PaymentIntent pi = mock(PaymentIntent.class);
        PaymentIntent.TransferData transfer = mock(PaymentIntent.TransferData.class);
        when(pi.getId()).thenReturn("pi_test_order");
        when(pi.getLivemode()).thenReturn(false); when(pi.getStatus()).thenReturn("succeeded");
        when(pi.getCurrency()).thenReturn("jpy"); when(pi.getAmountReceived()).thenReturn(1500L);
        when(pi.getApplicationFeeAmount()).thenReturn(150L);
        when(pi.getMetadata()).thenReturn(Map.of("order_key","test-key"));
        when(pi.getTransferData()).thenReturn(transfer);
        when(transfer.getDestination()).thenReturn("acct_seller");
        return pi;
    }
    @Test void validatesPriceAndCurrency() {
        Session s = session();
        assertDoesNotThrow(() -> StripeService.verifySession(order(), s));
        when(s.getAmountTotal()).thenReturn(150000L);
        assertThrows(IllegalStateException.class, () -> StripeService.verifySession(order(), s));
        when(s.getAmountTotal()).thenReturn(1500L); when(s.getCurrency()).thenReturn("usd");
        assertThrows(IllegalStateException.class, () -> StripeService.verifySession(order(), s));
    }
    @Test void rejectsDifferentOrderOrLiveMode() {
        Session s = session();
        when(s.getId()).thenReturn("cs_test_other");
        assertThrows(IllegalStateException.class, () -> StripeService.verifySession(order(), s));
        when(s.getId()).thenReturn("cs_test_order"); when(s.getLivemode()).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> StripeService.verifySession(order(), s));
    }
    @Test void validatesTransferDestinationAndFee() {
        Session s = session(); PaymentIntent pi = intent();
        assertDoesNotThrow(() -> StripeService.verifyPaidIntent(order(), s, pi));
        when(pi.getTransferData().getDestination()).thenReturn("acct_other");
        assertThrows(IllegalStateException.class, () -> StripeService.verifyPaidIntent(order(), s, pi));
    }
}
