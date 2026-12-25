package com.example.fleamarketsystem.controller;

import com.example.fleamarketsystem.entity.*;
import com.example.fleamarketsystem.service.*;
import com.stripe.exception.StripeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/orders")
@PreAuthorize("hasRole('USER')")
public class AppOrderController {
    private static final Logger log = LoggerFactory.getLogger(AppOrderController.class);
    private final AppOrderService orders;
    private final UserService users;

    public AppOrderController(AppOrderService orders, UserService users) { this.orders = orders; this.users = users; }
    private User current(Authentication auth) { return users.getUserByEmail(auth.getName()).orElseThrow(); }

    @PostMapping("/initiate-purchase")
    public String initiate(@RequestParam("itemId") Long itemId, Authentication auth, RedirectAttributes flash) {
        AppOrder order;
        try {
            order = orders.initiatePurchase(itemId, current(auth));
        } catch (StripeException e) {
            log.warn("Stripe initialization failed: {}", e.getClass().getSimpleName());
            flash.addFlashAttribute("errorMessage", "決済設定を確認してください。");
            return "redirect:/items/" + itemId;
        } catch (IllegalStateException | IllegalArgumentException e) {
            flash.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/items/" + itemId;
        }
        return resume(order.getId(), auth, flash);
    }

    @PostMapping("/{id}/resume")
    public String resume(@PathVariable Long id, Authentication auth, RedirectAttributes flash) {
        try {
            String url = orders.checkoutUrl(id, current(auth));
            if (url != null) return "redirect:" + url;
        } catch (StripeException e) {
            log.warn("Checkout failed for order {}: {}", id, e.getClass().getSimpleName());
            flash.addFlashAttribute("errorMessage", "決済画面に接続できません。再試行してください。");
        } catch (IllegalStateException | IllegalArgumentException e) {
            flash.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/orders/" + id + "/result";
    }

    // GETは注文の状態を表示するだけ。ブラウザの戻りを決済完了の根拠にしない。
    @GetMapping("/{id}/result")
    public String result(@PathVariable Long id, Authentication auth, Model model) {
        model.addAttribute("order", orders.getBuyerOrder(id, current(auth)));
        return "payment_confirmation";
    }

    @PostMapping("/{id}/sync")
    public String sync(@PathVariable Long id, Authentication auth, RedirectAttributes flash) {
        try {
            orders.sync(id, current(auth));
        } catch (StripeException | IllegalStateException | IllegalArgumentException e) {
            flash.addFlashAttribute("errorMessage", "状態を更新できません。時間を置いて再試行してください。");
        }
        return "redirect:/orders/" + id + "/result";
    }
    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id, Authentication auth, RedirectAttributes flash) {
        try {
            orders.cancel(id, current(auth));
        } catch (StripeException | IllegalStateException | IllegalArgumentException e) {
            flash.addFlashAttribute("errorMessage", "キャンセルを確認できません。決済状態を確認してください。");
        }
        return "redirect:/orders/" + id + "/result";
    }
    @PostMapping("/{id}/ship")
    public String ship(@PathVariable Long id, Authentication auth, RedirectAttributes flash) {
        try {
            orders.markOrderAsShipped(id, current(auth));
        } catch (IllegalArgumentException | IllegalStateException e) {
            flash.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/my-page/sales";
    }
    @PostMapping("/{id}/receive")
    public String receive(@PathVariable Long id, Authentication auth, RedirectAttributes flash) {
        try {
            orders.markOrderAsReceived(id, current(auth));
        } catch (IllegalArgumentException | IllegalStateException e) {
            flash.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/my-page/orders";
    }
}
