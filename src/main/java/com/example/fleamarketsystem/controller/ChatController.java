package com.example.fleamarketsystem.controller;

import com.example.fleamarketsystem.service.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/chat")
public class ChatController {
    private final ChatService chats;
    private final UserService users;
    public ChatController(ChatService chats, UserService users) { this.chats = chats; this.users = users; }

    @GetMapping("/{itemId}")
    public String show(@PathVariable Long itemId) { return "redirect:/items/" + itemId; }

    @PostMapping("/{itemId}")
    public String send(@PathVariable Long itemId, @RequestParam String message,
                       Authentication auth, RedirectAttributes flash) {
        try { chats.sendMessage(itemId, users.getUserByEmail(auth.getName()).orElseThrow(), message); }
        catch (IllegalArgumentException | IllegalStateException e) { flash.addFlashAttribute("errorMessage", e.getMessage()); }
        return "redirect:/items/" + itemId;
    }
}
