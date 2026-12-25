package com.example.fleamarketsystem.service;
import com.example.fleamarketsystem.dto.RegistrationForm;
import com.example.fleamarketsystem.entity.User;
import com.example.fleamarketsystem.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;
import java.nio.charset.StandardCharsets;

@Service
public class RegistrationService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    public RegistrationService(UserRepository users, PasswordEncoder encoder) { this.users = users; this.encoder = encoder; }

    @Transactional
    public void register(RegistrationForm form) {
        String email = form.getEmail().strip().toLowerCase(Locale.ROOT);
        if (form.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) throw new IllegalArgumentException("パスワードは72バイト以内です。");
        if (users.findByEmailIgnoreCase(email).isPresent()) throw new IllegalArgumentException("このメールアドレスでは登録できません。");
        User user = new User();
        user.setName(form.getName().strip()); user.setEmail(email); user.setRole("USER");
        user.setPassword(encoder.encode(form.getPassword()));
        users.saveAndFlush(user);
    }
}
