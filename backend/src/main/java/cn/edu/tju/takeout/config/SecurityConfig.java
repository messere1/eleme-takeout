package cn.edu.tju.takeout.config;

import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.auth.JwtAuthenticationFilter;
import cn.edu.tju.takeout.auth.SecurityErrorWriter;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtService jwtService(@Value("${takeout.jwt-secret:replace-this-development-secret-before-production}") String secret) {
        return new JwtService(secret, Duration.ofHours(2));
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http, JwtAuthenticationFilter jwtFilter, ObjectMapper objectMapper)
            throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) ->
                                SecurityErrorWriter.write(
                                        response, objectMapper, 401,
                                        "AUTH_REQUIRED", "请先登录"))
                        .accessDeniedHandler((request, response, exception) ->
                                SecurityErrorWriter.write(
                                        response, objectMapper, 403,
                                        "FORBIDDEN", "无权访问该资源")))
                .authorizeHttpRequests(auth -> auth
                        // 错误页放行：否则后端内部错误/404 会经 /error 被拦成 401“请先登录”
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/login", "/api/v1/users", "/api/v1/merchants", "/api/v1/riders")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/shops/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/business-categories", "/uploads/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/recommendations/**").permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/categories/*/products",
                                "/api/v1/products/*"
                        ).permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/rider/**").hasRole("RIDER")
                        .requestMatchers("/api/v1/cart/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/v1/users/me").hasRole("CUSTOMER")
                        .requestMatchers("/api/v1/refunds").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/orders").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/orders/*")
                        .hasAnyRole("CUSTOMER", "MERCHANT", "RIDER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/orders")
                        .hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/orders/*/pay", "/api/v1/orders/*/refunds")
                        .hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/orders/*/cancel",
                                "/api/v1/orders/*/confirm")
                        .hasRole("CUSTOMER")
                        .requestMatchers("/api/v1/merchants/me")
                        .hasRole("MERCHANT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/merchant/orders")
                        .hasRole("MERCHANT")
                        .requestMatchers(HttpMethod.POST, "/api/v1/orders/*/accept")
                        .hasRole("MERCHANT")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/shops/**")
                        .hasRole("MERCHANT")
                        .requestMatchers(HttpMethod.POST, "/api/v1/shops/*/categories",
                                "/api/v1/shops/*/products")
                        .hasRole("MERCHANT")
                        .requestMatchers("/api/v1/categories/**", "/api/v1/products/**")
                        .hasRole("MERCHANT")
                        .requestMatchers("/api/v1/merchant/**")
                        .hasRole("MERCHANT")
                        .requestMatchers("/api/v1/images/**").hasAnyRole("CUSTOMER", "MERCHANT", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v2/shops/*/reviews").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v2/map/shops", "/api/v2/map/shops/*").permitAll()
                        .requestMatchers("/api/v2/map/merchant/**").hasRole("MERCHANT")
                        .requestMatchers("/api/v2/map/users/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/v2/map/rider/**").hasRole("RIDER")
                        .requestMatchers("/api/v2/map/orders/**").hasAnyRole("CUSTOMER", "MERCHANT", "RIDER", "ADMIN")
                        .requestMatchers("/api/v2/orders/*/review").hasRole("CUSTOMER")
                        .requestMatchers("/api/v2/points/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/v2/admin/point-rules/**").hasRole("ADMIN")
                        .requestMatchers("/api/v2/wallets/**").hasAnyRole("CUSTOMER","MERCHANT")
                        .requestMatchers("/api/v2/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v2/merchant/**").hasRole("MERCHANT")
                        // 配送地图：顾客、本店商家、所属骑手与管理员可读，归属校验在服务层完成
                        .requestMatchers(HttpMethod.GET, "/api/v2/orders/*/map")
                        .hasAnyRole("CUSTOMER", "MERCHANT", "RIDER", "ADMIN")
                        .requestMatchers("/api/v2/orders/**","/api/v2/refunds").hasRole("CUSTOMER")
                        .requestMatchers("/api/v2/refunds/*").hasAnyRole("CUSTOMER","MERCHANT","ADMIN")
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
