package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AttendanceAnomalyQueryService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Controller REST truy vấn các bất thường chấm công của nhân viên (đi muộn, về sớm, thiếu dữ liệu chấm công).
 * Đường dẫn API gốc: {@code /api/attendance/anomalies}. {@code @RestController} trả về JSON, {@code @RequestMapping} đặt URL gốc,
 * và {@code @ConditionalOnProperty} chỉ bật endpoint này khi cấu hình {@code hrm.attendance.anomaly-api-enabled=true}.
 */
/** No anonymous or broad all-employee endpoint. Feature disabled by default. */
@RestController
@RequestMapping("/api/attendance/anomalies")
@ConditionalOnProperty(name = "hrm.attendance.anomaly-api-enabled", havingValue = "true")
public class AttendanceAnomalyController {
    private final AttendanceAnomalyQueryService query;

    /**
     * Khởi tạo controller với {@code AttendanceAnomalyQueryService} để truy vấn danh sách bất thường chấm công.
     */
    public AttendanceAnomalyController(AttendanceAnomalyQueryService query) {
        this.query = query;
    }

    /**
     * Chức năng: {@code GET /api/attendance/anomalies} — Tra cứu danh sách bất thường chấm công của một nhân viên trong khoảng thời gian.
     * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor} lấy tài khoản đang đăng nhập; {@code @RequestParam} nhận {@code employeeId}, ngày bắt đầu {@code from}, ngày kết thúc {@code to} và giới hạn số bản ghi {@code limit} (mặc định 50).
     * Xử lý & Kết quả: Kiểm tra tài khoản hợp lệ rồi gọi {@code query.findForEmployee(...)} trả về {@code List<AnomalyView>}.
     */
    @GetMapping
    public List<AttendanceAnomalyQueryService.AnomalyView> list(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam long employeeId,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(defaultValue = "50") int limit) {
        // Chặn truy cập ẩn danh hoặc tài khoản không hợp lệ trước khi truy vấn dữ liệu chấm công
        if (actor == null || actor.accountId() == null || actor.accountId() <= 0)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        return query.findForEmployee(actor.accountId(), employeeId, from, to, limit);
    }
}
