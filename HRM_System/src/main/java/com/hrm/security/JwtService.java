package com.hrm.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * Dịch vụ tạo (ký) và giải mã (xác thực chữ ký) JWT dùng thuật toán HMAC-SHA cho hệ thống HRM.
 * - @Service: đánh dấu bean nghiệp vụ bảo mật, hỗ trợ phát hành token cho API thông thường và phiên Web có thời gian chờ (idle timeout).
 */
@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationSeconds;
    private final long webIdleSeconds;

    /**
     * Chức năng: Khởi tạo JwtService với khóa bí mật và thời hạn token từ cấu hình ứng dụng.
     * Đầu vào / Annotation: @Autowired; @Value đọc jwt-secret, jwt-expiration-seconds (mặc định 3600s), web-idle-seconds (mặc định 600s).
     * Xử lý & Kết quả: Kiểm tra độ dài khóa bí mật (>= 32 ký tự) và webIdleSeconds (> 0), sau đó tạo SecretKey HMAC-SHA.
     */
    @Autowired
    public JwtService(
            @Value("${app.security.jwt-secret}") String secret,
            @Value("${app.security.jwt-expiration-seconds:3600}") long expirationSeconds,
            @Value("${app.security.web-idle-seconds:600}") long webIdleSeconds) {
        // Đảm bảo độ dài khóa bí mật đạt chuẩn an toàn tối thiểu 256-bit (32 ký tự) cho HMAC-SHA
        if (secret.length() < 32) {
            throw new IllegalArgumentException("app.security.jwt-secret phải có ít nhất 32 ký tự");
        }
        // Ngăn cấu hình thời gian timeout phiên web không hợp lệ
        if (webIdleSeconds <= 0) {
            throw new IllegalArgumentException("app.security.web-idle-seconds phải lớn hơn 0");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationSeconds = expirationSeconds;
        this.webIdleSeconds = webIdleSeconds;
    }

    /**
     * Chức năng: Constructor rút gọn dùng giá trị webIdleSeconds mặc định 600 giây (tiện cho unit test).
     * Đầu vào: secret (chuỗi khóa bí mật), expirationSeconds (thời hạn token tính bằng giây).
     * Xử lý & Kết quả: Gọi constructor chính với webIdleSeconds = 600.
     */
    public JwtService(String secret, long expirationSeconds) {
        this(secret, expirationSeconds, 600);
    }

    /**
     * Chức năng: Phát hành JWT cho phiên đăng nhập API tiêu chuẩn.
     * Đầu vào: accountId, employeeId, username, roleCode, tokenVersion.
     * Xử lý & Kết quả: Gọi hàm issue nội bộ với thời hạn expirationSeconds và cờ webSession = false; trả về chuỗi JWT.
     */
    public String issue(Long accountId, Long employeeId, String username, String roleCode, int tokenVersion) {
        return issue(accountId, employeeId, username, roleCode, tokenVersion, expirationSeconds, false);
    }

    /**
     * Chức năng: Phát hành JWT dành riêng cho giao diện Web với thời hạn ngắn theo idle timeout.
     * Đầu vào: accountId, employeeId, username, roleCode, tokenVersion.
     * Xử lý & Kết quả: Gọi hàm issue nội bộ với thời hạn webIdleSeconds và cờ webSession = true; trả về chuỗi JWT.
     */
    public String issueWeb(Long accountId, Long employeeId, String username, String roleCode, int tokenVersion) {
        return issue(accountId, employeeId, username, roleCode, tokenVersion, webIdleSeconds, true);
    }

    /**
     * Chức năng: Tạo và ký chuỗi JWT hoàn chỉnh chứa các thông tin định danh tài khoản.
     * Đầu vào: Thông tin tài khoản (accountId, employeeId, username, roleCode, tokenVersion), lifetimeSeconds và cờ webSession.
     * Xử lý & Kết quả: Đóng gói claims, thời điểm phát hành/hết hạn, ký bằng signingKey và trả về chuỗi compact JWT.
     */
    private String issue(Long accountId, Long employeeId, String username, String roleCode, int tokenVersion,
                         long lifetimeSeconds, boolean webSession) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(username)
                .claim("account_id", accountId)
                .claim("employee_id", employeeId)
                .claim("role", roleCode)
                .claim("token_version", tokenVersion)
                .claim("web_session", webSession)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(lifetimeSeconds)))
                .signWith(signingKey)
                .compact();
    }

    /**
     * Chức năng: Xác thực chữ ký, kiểm tra hạn sử dụng và trích xuất toàn bộ Claims từ chuỗi JWT.
     * Đầu vào: token (chuỗi JWT nhận từ client).
     * Xử lý & Kết quả: Verify bằng signingKey; trả về Claims nếu hợp lệ hoặc ném JwtException nếu token sai/hết hạn.
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }

    public long getWebIdleSeconds() {
        return webIdleSeconds;
    }
}
