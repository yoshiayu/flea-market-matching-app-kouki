package com.example.fleamarketsystem.controller;

import com.example.fleamarketsystem.entity.User;
import com.example.fleamarketsystem.service.*;
import com.stripe.exception.StripeException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/my-page/connect")
@PreAuthorize("hasRole('USER')")
public class ConnectController {
    private final UserService users;
    private final ConnectService connect;
    private final StripeService stripe;
    public ConnectController(UserService users, ConnectService connect, StripeService stripe) {
        this.users = users; this.connect = connect; this.stripe = stripe;
    }
    private User current(Authentication auth) { return users.getUserByEmail(auth.getName()).orElseThrow(); }

    @GetMapping
    public String status(Authentication auth, Model model) {
        User user = current(auth);
        model.addAttribute("stripeEnabled", stripe.enabled());
        model.addAttribute("connected", user.getStripeAccountId() != null);
        try {
            model.addAttribute("ready", connect.ready(user));
        } catch (StripeException e) {
            model.addAttribute("ready", false);
            model.addAttribute("errorMessage", "Stripeの状態を取得できません。接続設定を確認してください。");
        }
        return "connect_status";
    }

    @PostMapping("/start")
    public String start(Authentication auth, RedirectAttributes flash) {
        try {
            return "redirect:" + connect.start(current(auth));
        } catch (StripeException | IllegalStateException e) {
            flash.addFlashAttribute("errorMessage", "連携を開始できません。Stripeのテスト設定・Connect状態を確認してください。");
            return "redirect:/my-page/connect";
        }
    }
}
