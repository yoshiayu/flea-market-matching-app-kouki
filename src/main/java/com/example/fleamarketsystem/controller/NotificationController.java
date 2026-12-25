package com.example.fleamarketsystem.controller;
import com.example.fleamarketsystem.service.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/my-page/notifications")
public class NotificationController {
    private final NotificationService notifications;
    private final UserService users;
    public NotificationController(NotificationService notifications, UserService users) {
        this.notifications = notifications; this.users = users;
    }
    @GetMapping
    public String list(Authentication auth, Model model) {
        model.addAttribute("notifications", notifications.list(users.getUserByEmail(auth.getName()).orElseThrow()));
        return "notifications";
    }
    @PostMapping("/{id}/read")
    public String read(@PathVariable Long id, Authentication auth) {
        notifications.markRead(users.getUserByEmail(auth.getName()).orElseThrow(), id);
        return "redirect:/my-page/notifications";
    }
}
