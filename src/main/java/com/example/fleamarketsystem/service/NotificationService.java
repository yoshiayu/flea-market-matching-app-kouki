package com.example.fleamarketsystem.service;

import com.example.fleamarketsystem.entity.Notification;
import com.example.fleamarketsystem.entity.User;
import com.example.fleamarketsystem.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class NotificationService {
    private final NotificationRepository repository;
    public NotificationService(NotificationRepository repository) { this.repository = repository; }

    @Transactional
    public void notifyUser(User user, String message) {
        Notification notification = new Notification();
        notification.setRecipient(user);
        notification.setMessage(message);
        repository.save(notification);
    }

    public List<Notification> list(User user) {
        return repository.findTop100ByRecipientIdOrderByCreatedAtDescIdDesc(user.getId());
    }

    @Transactional
    public void markRead(User user, Long id) {
        Notification n = repository.findByIdAndRecipientId(id, user.getId())
                .orElseThrow(() -> new IllegalArgumentException("通知が見つかりません。"));
        n.setRead(true);
    }
}
