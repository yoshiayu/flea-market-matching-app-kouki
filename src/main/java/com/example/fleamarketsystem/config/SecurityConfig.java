package com.example.fleamarketsystem.config;

import com.example.fleamarketsystem.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, UserRepository users) throws Exception {
        var webhook = new AntPathRequestMatcher("/orders/stripe-webhook", "POST");
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/register", "/css/**", "/images/**", "/error", "/actuator/health").permitAll()
                .requestMatchers(webhook).permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/my-page/**", "/orders/**", "/reviews/**", "/chat/**", "/reports/**").hasRole("USER")
                .anyRequest().authenticated())
            .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/dashboard", true).permitAll())
            .logout(logout -> logout.logoutUrl("/logout").logoutSuccessUrl("/login?logout"))
            // CSRF除外はStripe署名を検証するPOSTエンドポイントだけ。
            .csrf(csrf -> csrf.ignoringRequestMatchers(webhook))
            .addFilterBefore(new OncePerRequestFilter() {
                @Override
                protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                        throws ServletException, IOException {
                    var auth = SecurityContextHolder.getContext().getAuthentication();
                    if (auth != null && auth.getPrincipal() instanceof UserDetails details) {
                        var user = users.findByEmailIgnoreCase(details.getUsername());
                        if (user.isEmpty() || user.get().isBanned() || !user.get().isEnabled()) {
                            SecurityContextHolder.clearContext();
                            if (request.getSession(false) != null) request.getSession(false).invalidate();
                            response.sendRedirect(request.getContextPath() + "/login?disabled");
                            return;
                        }
                    }
                    chain.doFilter(request, response);
                }
            }, AuthorizationFilter.class);
        return http.build();
    }
}
