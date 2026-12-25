package com.example.fleamarketsystem.config;

import com.example.fleamarketsystem.entity.*;
import com.example.fleamarketsystem.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.math.BigDecimal;

@Configuration
@Profile("demo")
public class DemoDataInitializer {
    @Bean
    ApplicationRunner seedDemo(UserRepository users, ItemRepository items, CategoryRepository categories,
                               PasswordEncoder encoder, @Value("${app.demo.password}") String password) {
        return args -> {
            if (password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("DEMO_PASSWORDを12文字以上・72バイト以内で指定してください。");
            }
            boolean newSeller = users.findByEmailIgnoreCase("seller@example.test").isEmpty();
            User seller = createUser(users, encoder, "出品者A", "seller@example.test", "USER", password);
            createUser(users, encoder, "購入者B", "buyer@example.test", "USER", password);
            createUser(users, encoder, "運営者C", "admin@example.test", "ADMIN", password);
            if (newSeller) {
                Item item = new Item();
                item.setSeller(seller);
                item.setName("Javaプログラミング入門");
                item.setDescription("学習用サンプル商品");
                item.setPrice(new BigDecimal("1500"));
                item.setCategory(categories.findByName("本").orElseThrow());
                items.save(item);
            }
        };
    }
    private User createUser(UserRepository users, PasswordEncoder encoder, String name, String email, String role, String password) {
        return users.findByEmailIgnoreCase(email).orElseGet(() -> {
            User user = new User();
            user.setName(name); user.setEmail(email); user.setRole(role);
            user.setPassword(encoder.encode(password));
            return users.save(user);
        });
    }
}
