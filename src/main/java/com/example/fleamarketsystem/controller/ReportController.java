package com.example.fleamarketsystem.controller;

import com.example.fleamarketsystem.entity.UserComplaint;
import com.example.fleamarketsystem.repository.UserComplaintRepository;
import com.example.fleamarketsystem.service.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/reports")
public class ReportController {
    private final UserService users;
    private final ItemService items;
    private final UserComplaintRepository complaints;
    public ReportController(UserService users, ItemService items, UserComplaintRepository complaints) {
        this.users = users; this.items = items; this.complaints = complaints;
    }
    @PostMapping
    public String report(@RequestParam Long itemId, @RequestParam String reason, Authentication auth, RedirectAttributes flash) {
        var user = users.getUserByEmail(auth.getName()).orElseThrow();
        var seller = items.getItemById(itemId).orElseThrow().getSeller();
        if (user.getId().equals(seller.getId()) || reason.isBlank() || reason.length() > 1000) {
            flash.addFlashAttribute("errorMessage", "通報理由は1〜1000文字で、他の出品者を対象にしてください。");
        } else {
            UserComplaint complaint = new UserComplaint();
            complaint.setReporterUserId(user.getId()); complaint.setReportedUserId(seller.getId()); complaint.setReason(reason.strip());
            complaints.save(complaint);
            flash.addFlashAttribute("successMessage", "通報を受け付けました。");
        }
        return "redirect:/items/" + itemId;
    }
}
