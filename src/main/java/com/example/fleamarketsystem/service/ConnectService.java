package com.example.fleamarketsystem.service;

import com.example.fleamarketsystem.entity.User;
import com.stripe.exception.StripeException;
import com.stripe.model.Account;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Service
public class ConnectService {
    private final StripeService stripe;
    private final ConnectTransactionService transactions;
    public ConnectService(StripeService stripe, ConnectTransactionService transactions) {
        this.stripe = stripe; this.transactions = transactions;
    }

    public String start(User current) throws StripeException {
        stripe.requireEnabled();
        User user = transactions.prepare(current.getId());
        if (user.getStripeAccountId() == null) {
            if (user.getStripeConnectStartedAt().isBefore(LocalDateTime.now(ZoneOffset.UTC).minusHours(23))) {
                throw new IllegalStateException("過去の連携要求を確認する必要があります。講師へ相談してください。");
            }
            Account account = stripe.createConnectedAccount(user.getStripeConnectKey());
            user = transactions.bind(user.getId(), user.getStripeConnectKey(), account.getId());
        }
        return stripe.onboardingUrl(user.getStripeAccountId());
    }

    public boolean ready(User user) throws StripeException {
        return stripe.enabled() && user.getStripeAccountId() != null && stripe.ready(stripe.retrieveAccount(user.getStripeAccountId()));
    }
}
