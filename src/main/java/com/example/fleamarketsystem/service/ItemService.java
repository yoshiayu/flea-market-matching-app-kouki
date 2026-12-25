package com.example.fleamarketsystem.service;

import com.example.fleamarketsystem.entity.Item;
import com.example.fleamarketsystem.entity.User;
import com.example.fleamarketsystem.repository.ItemRepository;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Service
public class ItemService {
    private final ItemRepository items;
    private final CloudinaryService cloudinary;
    public ItemService(ItemRepository items, CloudinaryService cloudinary) {
        this.items = items; this.cloudinary = cloudinary;
    }

    public Page<Item> searchItems(String keyword, Long categoryId, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)), Sort.by("id").descending());
        if (keyword != null && !keyword.isBlank() && categoryId != null)
            return items.findByNameContainingIgnoreCaseAndCategoryIdAndStatus(keyword, categoryId, "出品中", pageable);
        if (keyword != null && !keyword.isBlank())
            return items.findByNameContainingIgnoreCaseAndStatus(keyword, "出品中", pageable);
        if (categoryId != null) return items.findByCategoryIdAndStatus(categoryId, "出品中", pageable);
        return items.findByStatus("出品中", pageable);
    }

    public List<Item> getAllItems() { return items.findAll(); }
    public Optional<Item> getItemById(Long id) { return items.findById(id); }
    public List<Item> getItemsBySeller(User seller) { return items.findBySeller(seller); }

    private void validate(Item item) {
        if (item.getName() == null || item.getName().isBlank() || item.getName().length() > 100 ||
                item.getDescription() == null || item.getDescription().length() > 2000 || item.getCategory() == null) {
            throw new IllegalArgumentException("商品名1〜100文字、説明2000文字以内、カテゴリ必須です。");
        }
        if (item.getPrice() == null) throw new IllegalArgumentException("価格を入力してください。");
        try { StripeService.amountJpy(item.getPrice()); } catch (ArithmeticException e) {
            throw new IllegalArgumentException("価格は整数円で指定してください。");
        }
    }
    @Transactional(rollbackFor = IOException.class)
    public Item saveItem(Item input, MultipartFile file) throws IOException {
        validate(input);
        Item item = input;
        if (input.getId() != null) {
            item = items.findByIdForUpdate(input.getId()).orElseThrow();
            if (!"出品中".equals(item.getStatus()) || !item.getSeller().getId().equals(input.getSeller().getId())) {
                throw new IllegalStateException("決済中・売却済・取り下げの商品は編集できません。");
            }
            item.setName(input.getName()); item.setDescription(input.getDescription());
            item.setPrice(input.getPrice()); item.setCategory(input.getCategory());
        }
        String url = cloudinary.uploadFile(file);
        if (url != null) item.setImageUrl(url);
        return items.save(item);
    }
    // soft-delete: 注文・レビュー・チャットの参照履歴を保持する。
    @Transactional
    public void deleteItem(Long id) {
        Item item = items.findByIdForUpdate(id).orElseThrow(() -> new IllegalArgumentException("商品が見つかりません。"));
        if (!"出品中".equals(item.getStatus())) throw new IllegalStateException("出品中の商品だけ取り下げ可能です。");
        item.setStatus("取り下げ");
    }
}
