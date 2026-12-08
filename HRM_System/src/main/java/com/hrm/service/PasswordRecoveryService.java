package com.hrm.service;

import com.hrm.enums.EmploymentStatus;
import com.hrm.model.Account;
import com.hrm.model.AuditLog;
import com.hrm.model.PasswordRecovery;
import com.hrm.repository.AccountRepository;
import com.hrm.repository.AuditLogRepository;
import com.hrm.repository.EmployeeRepository;
import com.hrm.repository.PasswordRecoveryRepository;
import jakarta.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service xử lý quy trình quên/khôi phục mật khẩu qua mã OTP 8 chữ số gửi về email nhân viên.
 * Annotation {@code @Service} đăng ký bean nghiệp vụ bảo mật gồm gửi mã, xác minh OTP, đặt lại mật khẩu và ghi audit log.
 */
@Service
public class PasswordRecoveryService {
    private static final Logger log = LoggerFactory.getLogger(PasswordRecoveryService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AccountRepository accounts;
    private final EmployeeRepository employees;
    private final PasswordRecoveryRepository recoveries;
    private final AuditLogRepository audit;
    private final PasswordEncoder encoder;
    private final ObjectProvider<JavaMailSender> mail;
    private final String secret;
    private final String from;

    /**
     * Chức năng: Khởi tạo PasswordRecoveryService với các repository tài khoản, nhân viên, khôi phục mật khẩu, audit log, bộ mã hóa mật khẩu và gửi email.
     * Đầu vào / Annotation: {@code ObjectProvider<JavaMailSender>} nạp tùy chọn khi có cấu hình mail; {@code @Value} đọc khóa bí mật JWT và địa chỉ email người gửi.
     * Xử lý & Kết quả: Lưu các dependency và tham số cấu hình vào trường final.
     */
    public PasswordRecoveryService(AccountRepository accounts, EmployeeRepository employees,
            PasswordRecoveryRepository recoveries, AuditLogRepository audit, PasswordEncoder encoder,
            ObjectProvider<JavaMailSender> mail, @Value("${app.security.jwt-secret}") String secret,
            @Value("${app.recovery.mail-from:}") String from) {
        this.accounts = accounts; this.employees = employees; this.recoveries = recoveries;
        this.audit = audit; this.encoder = encoder; this.mail = mail; this.secret = secret; this.from = from;
    }

    /**
     * Chức năng: Gửi email chứa mã OTP khôi phục mật khẩu 8 chữ số cho tài khoản đủ điều kiện.
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo lưu bản ghi {@code PasswordRecovery} đồng bộ; {@code username} tên đăng nhập cần khôi phục.
     * Xử lý & Kết quả: Kiểm tra cấu hình mail, tài khoản đang hoạt động và nhân viên đang làm việc, giới hạn gửi lại sau 60 giây, gửi OTP qua {@code JavaMailSender} và lưu hash HMAC-SHA256 kèm hạn 10 phút.
     */
    @Transactional
    public void request(String username) {
        JavaMailSender sender = mail.getIfAvailable();
        // Báo lỗi 503 nếu hệ thống chưa cấu hình dịch vụ gửi email
        if (sender == null || from.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Dịch vụ email chưa được cấu hình");
        }
        Account account = accounts.findByUsernameForRecovery(username).orElse(null);
        // Thoát âm thầm khi tài khoản không tồn tại hoặc không đủ điều kiện để tránh lộ thông tin tài khoản
        if (!eligible(account)) return;
        String email = employees.findById(account.getEmployeeId()).map(e -> e.getEmail()).orElse(null);
        if (email == null || email.isBlank()) return;
        Instant now = Instant.now();
        PasswordRecovery recovery = recoveries.findById(account.getAccountId()).orElse(null);
        // Giới hạn tần suất gửi lại mã tối thiểu 60 giây một lần
        if (recovery != null && recovery.sentAt.plusSeconds(60).isAfter(now)) return;
        String code = String.format(java.util.Locale.ROOT, "%08d", RANDOM.nextInt(100_000_000));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from); message.setTo(email);
        message.setSubject("Mã khôi phục mật khẩu HRM Center");
        message.setText("Mã khôi phục mật khẩu của bạn là: " + code + "\nMã có hiệu lực trong 10 phút. Nếu bạn không yêu cầu, hãy bỏ qua email này.");
        try { sender.send(message); }
        catch (org.springframework.mail.MailException ex) {
            log.warn("Không thể gửi email khôi phục mật khẩu: {}", ex.getClass().getSimpleName());
            return;
        }
        if (recovery == null) recovery = new PasswordRecovery(account.getAccountId());
        recovery.codeHash = hash(account.getAccountId(), code);
        recovery.expiresAt = now.plusSeconds(600); recovery.sentAt = now;
        recovery.attempts = 0; recovery.tokenVersion = account.getTokenVersion();
        recoveries.save(recovery);
    }

    /**
     * Chức năng: Kiểm tra mã OTP khôi phục mật khẩu người dùng nhập có hợp lệ hay không.
     * Đầu vào / Annotation: {@code @Transactional} (vì {@code check} có thể tăng bộ đếm {@code attempts} khi nhập sai).
     * Xử lý & Kết quả: Tìm tài khoản theo {@code username}, gọi {@code check(account, code)} và trả về {@code true} nếu khớp.
     */
    @Transactional
    public boolean verify(String username, String code) {
        Account account = accounts.findByUsernameForRecovery(username).orElse(null);
        return check(account, code) != null;
    }

    /**
     * Chức năng: Đặt lại mật khẩu mới sau khi xác thực mã OTP hợp lệ và thu hồi toàn bộ phiên đăng nhập cũ.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm xóa bản ghi OTP, cập nhật mật khẩu/tokenVersion và ghi audit log trong cùng giao dịch.
     * Xử lý & Kết quả: Kiểm tra độ dài mật khẩu (8-72 ký tự/byte UTF-8 cho BCrypt), xác minh OTP qua {@code check}, mã hóa mật khẩu, tăng {@code tokenVersion} qua {@code accounts} và lưu {@code AuditLog}.
     */
    @Transactional
    public boolean reset(String username, String code, String password, String confirmation) {
        // Kiểm tra ràng buộc độ dài mật khẩu và giới hạn 72 byte UTF-8 của thuật toán BCrypt
        if (password.length() < 8 || password.length() > 72 || password.getBytes(StandardCharsets.UTF_8).length > 72 || !password.equals(confirmation)) {
            throw new IllegalArgumentException("Mật khẩu phải có từ 8 đến 72 ký tự, không quá 72 byte UTF-8 và khớp với xác nhận");
        }
        Account account = accounts.findByUsernameForRecovery(username).orElse(null);
        PasswordRecovery recovery = check(account, code);
        if (recovery == null) return false;
        Long accountId = account.getAccountId();
        recoveries.delete(recovery);
        recoveries.flush();
        // Cập nhật mật khẩu mới đồng thời tăng token_version để vô hiệu hóa các JWT cũ
        if (accounts.updatePasswordAndIncrementTokenVersion(accountId, encoder.encode(password)) != 1)
            throw new IllegalStateException("Không thể cập nhật mật khẩu");
        audit.save(new AuditLog(accountId, "PASSWORD_RECOVERED", "accounts", accountId, "Password recovery"));
        return true;
    }

    /**
     * Chức năng: Xác thực mã OTP khôi phục mật khẩu với cơ chế chống thử sai và chống tấn công timing attack.
     * Đầu vào: {@code account} tài khoản mục tiêu, {@code code} mã OTP người dùng cung cấp.
     * Xử lý & Kết quả: Kiểm tra số lần thử (< 5), hạn sử dụng, {@code tokenVersion} và so sánh hằng thời gian bằng {@code MessageDigest.isEqual}; tăng {@code attempts} nếu sai.
     */
    private PasswordRecovery check(Account account, String code) {
        if (!eligible(account)) return null;
        PasswordRecovery recovery = recoveries.findById(account.getAccountId()).orElse(null);
        // Từ chối nếu chưa có yêu cầu, đã thử sai quá 5 lần, hết hạn hoặc tokenVersion đã thay đổi
        if (recovery == null || recovery.attempts >= 5 || !recovery.expiresAt.isAfter(Instant.now())
                || recovery.tokenVersion != account.getTokenVersion()) return null;
        // So sánh hash theo hằng thời gian (constant-time) để chống timing attack
        if (!MessageDigest.isEqual(recovery.codeHash.getBytes(StandardCharsets.US_ASCII), hash(account.getAccountId(), code).getBytes(StandardCharsets.US_ASCII))) {
            recovery.attempts++;
            recoveries.save(recovery);
            return null;
        }
        return recovery;
    }

    /**
     * Chức năng: Kiểm tra tài khoản có đủ điều kiện thực hiện khôi phục mật khẩu hay không.
     * Đầu vào: {@code account} thực thể tài khoản (có thể null).
     * Xử lý & Kết quả: Yêu cầu tài khoản đang hoạt động ({@code isActive}) và nhân viên liên kết đang ở trạng thái {@code DANG_LAM}.
     */
    private boolean eligible(Account account) {
        return account != null && account.isActive() && employees.existsByEmployeeIdAndEmploymentStatus(account.getEmployeeId(), EmploymentStatus.DANG_LAM);
    }

    /**
     * Chức năng: Băm mã OTP theo cặp {@code accountId:code} bằng thuật toán HMAC-SHA256 trước khi lưu DB.
     * Đầu vào: {@code accountId} ID tài khoản, {@code code} mã OTP dạng plain text.
     * Xử lý & Kết quả: Dùng {@code secret} tạo khóa HMAC-SHA256 và trả về chuỗi hex.
     */
    private String hash(Long accountId, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((accountId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException ex) { throw new IllegalStateException(ex); }
    }
}
