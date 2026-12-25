package com.example.fleamarketsystem.service;

import com.example.fleamarketsystem.entity.*;
import com.example.fleamarketsystem.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class ChatService {
    private final ChatRepository chats;
    private final ItemRepository items;
    private final NotificationService notifications;
    public ChatService(ChatRepository chats, ItemRepository items, NotificationService notifications) {
        this.chats = chats; this.items = items; this.notifications = notifications;
    }
    public List<Chat> getChatMessagesByItem(Long itemId) {
        Item item = items.findById(itemId).orElseThrow();
        return chats.findByItemOrderByCreatedAtAsc(item);
    }
    // 商品ページの公開Q&A。取引当事者間の非公開チャットではない。
    @Transactional
    public Chat sendMessage(Long itemId, User sender, String message) {
        Item item = items.findById(itemId).orElseThrow(() -> new IllegalArgumentException("商品がありません。"));
        if (!"出品中".equals(item.getStatus())) throw new IllegalStateException("出品中のみ質問できます。");
        if (message == null || message.isBlank() || message.length() > 1000) throw new IllegalArgumentException("質問は1〜1000文字です。");
        Chat chat = new Chat();
        chat.setItem(item); chat.setSender(sender); chat.setMessage(message.strip());
        Chat saved = chats.save(chat);
        if (!item.getSeller().getId().equals(sender.getId())) {
            notifications.notifyUser(item.getSeller(), "商品への新しい質問があります。商品番号: " + itemId);
        } else {
            // 既存の質問者へ回答通知。受信者ごとに1件。
            chats.findByItemOrderByCreatedAtAsc(item).stream().map(Chat::getSender)
                    .filter(u -> !u.getId().equals(sender.getId()))
                    .collect(java.util.stream.Collectors.toMap(User::getId, u -> u, (a,b) -> a))
                    .values().forEach(u -> notifications.notifyUser(u, "出品者が回答しました。商品番号: " + itemId));
        }
        return saved;
    }
}
