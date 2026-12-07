package com.hrm.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Entity ánh xạ bảng {@code password_recovery}, lưu thông tin mã OTP/xác thực khôi phục mật khẩu cho từng tài khoản.
 * {@code @Entity} và {@code @Table} gắn trực tiếp với bảng lưu trạng thái mã OTP, thời hạn và số lần nhập sai.
 */
@Entity
@Table(name = "password_recovery")
public class PasswordRecovery {
    /** Khóa chính trùng với ID tài khoản ({@code account_id}), mỗi tài khoản chỉ giữ 1 phiên khôi phục tại một thời điểm. */
    @Id @Column(name = "account_id") public Long accountId;
    /** Chuỗi băm của mã xác thực OTP (độ dài cố định tối đa 64 ký tự) để đối chiếu an toàn thay vì lưu mã thô. */
    @Column(name = "code_hash", nullable = false, length = 64) public String codeHash;
    /** Thời điểm hết hạn của mã khôi phục mật khẩu (bắt buộc). */
    @Column(name = "expires_at", nullable = false) public Instant expiresAt;
    /** Thời điểm gửi mã khôi phục gần nhất, dùng để kiểm soát tần suất gửi lại mã. */
    @Column(name = "sent_at", nullable = false) public Instant sentAt;
    /** Số lần người dùng đã nhập sai mã xác thực để chống dò mã (brute-force). */
    @Column(nullable = false) public int attempts;
    /** Phiên bản token hiện tại, tăng lên khi đổi mật khẩu thành công để vô hiệu hóa các token cũ. */
    @Column(name = "token_version", nullable = false) public int tokenVersion;
    /** Constructor mặc định phạm vi {@code protected} phục vụ JPA khởi tạo entity. */
    protected PasswordRecovery() {}
    /**
     * Khởi tạo bản ghi khôi phục mật khẩu gắn với một tài khoản cụ thể.
     *
     * @param accountId ID tài khoản yêu cầu khôi phục mật khẩu
     */
    public PasswordRecovery(Long accountId) { this.accountId = accountId; }
}
