package com.hrm.service;

import com.hrm.enums.*;
import com.hrm.exception.BusinessException;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;

/** Shared rules for writes, approvals and payroll source validation. */
/**
 * Lớp tiện ích (utility class) tập trung các quy tắc kiểm tra tính hợp lệ cho quyết định khen thưởng, kỷ luật và bồi thường.
 * Đảm bảo sự nhất quán giữa loại quyết định (DecisionType), hình thức kỷ luật và mức độ ảnh hưởng đến bảng lương trước khi lưu hoặc duyệt.
 */
public final class DecisionRules {
    /** Ngăn khởi tạo thể hiện (instance) vì lớp chỉ chứa phương thức tĩnh dùng chung. */
    private DecisionRules() {}
    /**
     * Chức năng: Kiểm tra ràng buộc nghiệp vụ giữa loại quyết định, ảnh hưởng lương và thông tin kỷ luật đi kèm.
     * Đầu vào: type (loại quyết định), effect (tác động lương), form (hình thức kỷ luật), violationDate (ngày vi phạm), delayMonths (số tháng kéo dài nâng lương).
     * Xử lý & Kết quả: Ném BusinessException (400 Bad Request) qua hàm fail() nếu vi phạm quy tắc nghiệp vụ; hợp lệ thì kết thúc bình thường.
     */
    public static void validate(DecisionType type, DecisionPayrollEffect effect,
            DisciplineForm form, LocalDate violationDate, Integer delayMonths) {
        // Bắt buộc phải có loại quyết định và hình thức ảnh hưởng lương
        if (type == null || effect == null) fail("Thiếu loại quyết định hoặc ảnh hưởng lương");
        // Nhánh 1: Quyết định kỷ luật không trừ/cộng lương trực tiếp (NONE) và bắt buộc đủ thông tin vi phạm
        if (type == DecisionType.KY_LUAT) {
            if (effect != DecisionPayrollEffect.NONE) fail("Kỷ luật chỉ được payrollEffect=NONE");
            if (form == null || violationDate == null) fail("Kỷ luật bắt buộc hình thức và ngày vi phạm");
            // Chỉ hình thức kéo dài nâng lương mới được phép và bắt buộc nhập số tháng (1-6 tháng)
            if (form == DisciplineForm.KEO_DAI_NANG_LUONG) {
                if (delayMonths == null || delayMonths < 1 || delayMonths > 6) fail("Kéo dài nâng lương phải từ 1 đến 6 tháng");
            } else if (delayMonths != null) fail("Chỉ kéo dài nâng lương được nhập số tháng");
        } else {
            // Nhánh 2: Khen thưởng/Bồi thường không được nhập thông tin kỷ luật; Bồi thường bắt buộc trừ lương (DEDUCT)
            if (form != null || violationDate != null || delayMonths != null) fail("Chỉ quyết định kỷ luật được nhập thông tin kỷ luật");
            if (type == DecisionType.KHEN_THUONG && effect != DecisionPayrollEffect.NONE && effect != DecisionPayrollEffect.ADD) fail("Khen thưởng chỉ được NONE hoặc ADD");
            if (type == DecisionType.BOI_THUONG && effect != DecisionPayrollEffect.DEDUCT) fail("Bồi thường bắt buộc DEDUCT");
        }
    }
    /**
     * Chức năng: Tạo và ném ngoại lệ nghiệp vụ với mã lỗi HTTP 400 Bad Request.
     * Đầu vào: message (thông báo lỗi hiển thị cho người dùng).
     * Xử lý & Kết quả: Ném BusinessException để ngắt luồng xử lý khi dữ liệu quyết định không hợp lệ.
     */
    private static void fail(String message) { throw new BusinessException(HttpStatus.BAD_REQUEST, message); }
}
