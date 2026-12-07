package com.hrm.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import com.hrm.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Thành phần quản lý chính sách cộng/trừ lương từ quyết định nhân sự và danh mục hạng mức khen thưởng cấu hình sẵn.
 * {@code @Component} đăng ký bean cấu hình chính sách dùng chung cho luồng quyết định và tính lương.
 */
@Component
public class DecisionPayrollPolicy {
    private final String version;
    private List<RewardLevel> rewards = List.of();
    /**
     * Khởi tạo chính sách lương cho quyết định nhân sự.
     * Đầu vào / Annotation: {@code @Value} đọc mã phiên bản chính sách từ cấu hình {@code hrm.decisions.payroll-policy-version} (mặc định {@code UNCONFIRMED}).
     *
     * @param version phiên bản chính sách đã xác nhận với bộ phận tính lương
     */
    public DecisionPayrollPolicy(@Value("${hrm.decisions.payroll-policy-version:UNCONFIRMED}") String version) {
        this.version=version==null?"UNCONFIRMED":version.trim();
    }
    /**
     * Chức năng: Lấy chuỗi phiên bản chính sách lương hiện tại.
     *
     * @return phiên bản chính sách
     */
    public String version(){return version;}
    /**
     * Bản ghi biểu diễn một hạng mức khen thưởng theo quy chế công ty.
     * {@code code}: mã hạng thưởng; {@code label}: tên hiển thị tiếng Việt; {@code amount}: mức tiền thưởng (VND).
     */
    public record RewardLevel(String code, String label, BigDecimal amount) {}

    /**
     * Chức năng: Phân tích và nạp danh sách hạng mức khen thưởng từ cấu hình ứng dụng.
     * Đầu vào / Annotation: {@code @Value} lấy chuỗi từ khóa {@code hrm.decisions.reward-levels} dạng {@code CODE=AMOUNT,...}.
     * Xử lý & Kết quả: Kiểm tra định dạng số tiền nguyên dương, ánh xạ tên hiển thị, chống trùng mã và lưu danh sách bất biến.
     *
     * @param configured chuỗi cấu hình các hạng thưởng
     */
    @Value("${hrm.decisions.reward-levels:}")
    void configureRewards(String configured) {
        var levels = new ArrayList<RewardLevel>();
        if (!configured.isBlank()) {
            for (String entry : configured.split(",", -1)) {
                var parts = entry.trim().split("=", -1);
                // Ràng buộc mỗi mục phải có đúng dạng CODE=SỐ_TIỀN nguyên dương (1 đến 12 chữ số)
                if (parts.length != 2 || !parts[1].matches("[1-9][0-9]{0,11}")) {
                    throw new IllegalArgumentException("hrm.decisions.reward-levels requires CODE=whole positive VND");
                }
                String label = switch (parts[0]) {
                    case "CONTRIBUTION" -> "Đóng góp nổi bật";
                    case "EXCELLENCE" -> "Thành tích xuất sắc";
                    case "INITIATIVE" -> "Sáng kiến được công nhận";
                    default -> throw new IllegalArgumentException("Unknown reward level " + parts[0]);
                };
                // Không cho phép khai báo trùng lặp mã hạng thưởng trong cấu hình
                if (levels.stream().anyMatch(level -> level.code().equals(parts[0]))) {
                    throw new IllegalArgumentException("Duplicate reward level " + parts[0]);
                }
                levels.add(new RewardLevel(parts[0], label, new BigDecimal(parts[1])));
            }
        }
        rewards = List.copyOf(levels);
    }

    /**
     * Chức năng: Trả về danh sách các hạng mức khen thưởng đã được cấu hình.
     *
     * @return danh sách {@code RewardLevel} bất biến
     */
    public List<RewardLevel> rewards() { return rewards; }

    /**
     * Chức năng: Tra cứu số tiền thưởng quy định theo mã hạng thưởng.
     * Đầu vào: {@code code} mã hạng thưởng.
     * Xử lý & Kết quả: Tìm trong danh sách {@code rewards}; nếu không khớp thì ném lỗi {@code 400 Bad Request}.
     *
     * @param code mã hạng thưởng cần tra cứu
     * @return số tiền thưởng tương ứng (VND)
     */
    public BigDecimal rewardAmount(String code) {
        return rewards.stream().filter(level -> level.code().equals(code)).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST,
                        "Hãy chọn hạng thưởng đã được cấu hình trong quy chế.")).amount();
    }
    /**
     * Chức năng: Bắt buộc chính sách cộng/trừ lương từ quyết định phải ở trạng thái đã xác nhận trước khi tính vào bảng lương.
     * Xử lý & Kết quả: Nếu phiên bản rỗng hoặc là {@code UNCONFIRMED} thì ném lỗi {@code 409 Conflict}.
     */
    public void requireConfirmed() {
        // Ngăn tính tiền quyết định vào lương khi chưa chốt quy chế với bộ phận tiền lương
        if(version.isBlank() || "UNCONFIRMED".equalsIgnoreCase(version))
            throw new BusinessException(HttpStatus.CONFLICT,
                "Chưa xác nhận chính sách cộng trừ quyết định với nhóm lương");
    }
}
