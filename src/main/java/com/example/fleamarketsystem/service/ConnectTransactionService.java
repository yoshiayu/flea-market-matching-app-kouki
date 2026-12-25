package com.example.fleamarketsystem.service;

import com.example.fleamarketsystem.entity.User;
import com.example.fleamarketsystem.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class ConnectTransactionService {
    private final UserRepository users;
    public ConnectTransactionService(UserRepository users) { this.users = users; }

    @Transactional
    public User prepare(Long userId) {
        User user = users.findByIdForUpdate(userId).orElseThrow();
        if (!"USER".equals(user.getRole()) || user.isBanned() || !user.isEnabled()) throw new IllegalStateException("連携できません。");
        if (user.getStripeConnectKey() == null) {
            user.setStripeConnectKey(UUID.randomUUID().toString());
            user.setStripeConnectStartedAt(LocalDateTime.now(ZoneOffset.UTC));
        }
        return user;
    }

    @Transactional
    public User bind(Long userId, String key, String accountId) {
        User user = users.findByIdForUpdate(userId).orElseThrow();
        if (!key.equals(user.getStripeConnectKey()) || (user.getStripeAccountId() != null
                && !user.getStripeAccountId().equals(accountId))) throw new IllegalStateException("連携IDが一致しません。");
        user.setStripeAccountId(accountId);
        return user;
    }
}
