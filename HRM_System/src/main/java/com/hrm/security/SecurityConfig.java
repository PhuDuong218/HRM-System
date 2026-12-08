
package com.hrm.security;

import jakarta.servlet.http.HttpServletResponse;

import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

/**
 * Lớp cấu hình bảo mật trung tâm cho toàn bộ hệ thống HRM sử dụng Spring Security + JWT (Stateless).
 * - @Configuration & @EnableWebSecurity: kích hoạt và tùy biến chuỗi lọc bảo mật HTTP.
 * - @EnableMethodSecurity: cho phép phân quyền chi tiết ở tầng Controller/Service bằng @PreAuthorize.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Chức năng: Xây dựng SecurityFilterChain quy định chính sách bảo mật, xử lý lỗi 401/403 và phân quyền URL.
     * Đầu vào / Annotation: @Bean; HttpSecurity để cấu hình HTTP và JwtAuthenticationFilter để xác thực JWT.
     * Xử lý & Kết quả: Tắt CSRF, thêm HTTP security headers, đặt session STATELESS, tùy chỉnh JSON trả về khi lỗi 401/403, mở công khai các API auth/health và gắn JwtAuthenticationFilter; trả về SecurityFilterChain.
     */
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter) throws Exception {

        http
                // Tắt CSRF vì hệ thống dùng REST API phi trạng thái (Stateless) với JWT Bearer token
                .csrf(csrf -> csrf.disable())

                // Thiết lập các HTTP Security Headers chống clickjacking, MIME sniffing và rò rỉ quyền thiết bị
                .headers(headers -> headers
                        .contentTypeOptions(org.springframework.security.config.Customizer.withDefaults())
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .addHeaderWriter(new StaticHeadersWriter(
                                "Permissions-Policy", "camera=(), microphone=(), geolocation=()")))

                // Không tạo hoặc lưu HttpSession trên server (mỗi request tự mang JWT)
                .sessionManagement(session -> session.sessionCreationPolicy(
                        SessionCreationPolicy.STATELESS))

                // Tùy biến phản hồi JSON tiếng Việt chuẩn UTF-8 khi chưa xác thực (401) hoặc không đủ quyền (403)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(
                                (request, response, exception) -> {

                                    response.setStatus(
                                            HttpServletResponse.SC_UNAUTHORIZED);

                                    response.setContentType(
                                            MediaType.APPLICATION_JSON_VALUE);

                                    response.setCharacterEncoding(
                                            StandardCharsets.UTF_8.name());

                                    response.getWriter().write(
                                            """
                                                    {"trang_thai":401,"loi_chi_tiet":"Phiên đăng nhập không hợp lệ hoặc tài khoản không còn được phép truy cập."}
                                                    """);
                                })
                        .accessDeniedHandler(
                                (request, response, exception) -> {

                                    response.setStatus(
                                            HttpServletResponse.SC_FORBIDDEN);

                                    response.setContentType(
                                            MediaType.APPLICATION_JSON_VALUE);

                                    response.setCharacterEncoding(
                                            StandardCharsets.UTF_8.name());

                                    response.getWriter().write(
                                            """
                                                    {"trang_thai":403,"loi_chi_tiet":"Bạn không có quyền thực hiện thao tác này."}
                                                    """);
                                }))

                // Cho phép truy cập tự do các endpoint đăng nhập, khôi phục mật khẩu và kiểm tra trạng thái hệ thống; các API còn lại đều phải xác thực
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                "/api/auth/login",
                                "/api/auth/web/login",
                                "/api/auth/forgot-password",
                                "/api/auth/verify-recovery-code",
                                "/api/auth/reset-forgotten-password",
                                "/api/health",
                                "/hello")
                        .permitAll()
                        .anyRequest().authenticated())

                // Chèn bộ lọc JWT chạy trước UsernamePasswordAuthenticationFilter mặc định của Spring Security
                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Chức năng: Cung cấp bean mã hóa mật khẩu theo thuật toán BCrypt cho chức năng đăng nhập và đổi/tạo mật khẩu.
     * Đầu vào / Annotation: @Bean.
     * Xử lý & Kết quả: Trả về thể hiện BCryptPasswordEncoder.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
