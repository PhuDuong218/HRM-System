package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service thống kê tình hình chuyên cần trong ngày (đi làm, vắng, nghỉ phép, thiếu dữ liệu chấm công) cho trang Tổng quan.
 * Annotation {@code @Service} đăng ký bean nghiệp vụ dùng cho dashboard quản trị của ADMIN và HR.
 */
@Service
public class OverviewAttendanceService {
    /** Record trả về số lượng nhân viên theo từng trạng thái chuyên cần trong ngày {@code workDate}. */
    public record Status(LocalDate workDate, long present, long absent, long leave, long missing) {}

    private final JdbcTemplate db;
    private final OvertimePermissionService identities;
    private final AttendancePermissionService permissions;
    private final Clock clock;

    /**
     * Chức năng: Khởi tạo OverviewAttendanceService với JdbcTemplate, kiểm tra danh tính/quyền chấm công và đồng hồ nghiệp vụ.
     * Đầu vào / Annotation: {@code @Qualifier("hrmBusinessClock")} chọn bean đồng hồ nghiệp vụ chuẩn của HRM.
     * Xử lý & Kết quả: Gán các dependency vào trường final của service.
     */
    public OverviewAttendanceService(JdbcTemplate db, OvertimePermissionService identities,
            AttendancePermissionService permissions, @Qualifier("hrmBusinessClock") Clock clock) {
        this.db = db;
        this.identities = identities;
        this.permissions = permissions;
        this.clock = clock;
    }

    /**
     * Chức năng: Lấy thống kê trạng thái chuyên cần cho ngày hiện tại theo đồng hồ nghiệp vụ.
     * Đầu vào: {@code principal} tài khoản đang đăng nhập.
     * Xử lý & Kết quả: Gọi lại {@code get(principal, null)} và trả về {@code Status}.
     */
    public Status get(AuthenticatedAccount principal) {
        return get(principal, null);
    }

    /**
     * Chức năng: Thống kê số nhân viên đi làm, vắng, nghỉ phép và thiếu chấm công trong một ngày cụ thể.
     * Đầu vào: {@code principal} tài khoản ADMIN hoặc HR, {@code date} ngày cần xem (mặc định hôm nay nếu null).
     * Xử lý & Kết quả: Kiểm tra quyền quản lý chấm công và phạm vi phòng ban HR, chạy CTE SQL phân loại từng nhân viên đang làm việc và trả về {@code Status}.
     */
    public Status get(AuthenticatedAccount principal, LocalDate date) {
        var actor = identities.active(principal);
        boolean admin = "ADMIN".equals(actor.roleCode());
        // Chỉ cho phép ADMIN và HR có quyền quản lý chấm công truy cập số liệu tổng quan
        if (!admin && !"HR".equals(actor.roleCode())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        permissions.requirePermission(actor.accountId(), AttendancePermissionService.MANAGE);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate day = date == null ? now.toLocalDate() : date;
        // Không cho phép truy vấn thống kê cho ngày ở tương lai
        if (day.isAfter(now.toLocalDate())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        // Phân loại trạng thái duy nhất cho mỗi nhân viên theo thứ tự ưu tiên: nghỉ phép -> thiếu công -> đi làm -> vắng
        return db.queryForObject("""
            WITH daily_status AS (
              SELECT CASE
                WHEN EXISTS (
                  SELECT 1 FROM dbo.employee_requests r
                  JOIN dbo.leave_request_details l ON l.request_id=r.request_id
                  WHERE r.employee_id=e.employee_id AND r.request_type='NGHI_PHEP' AND r.status='DA_DUYET'
                    AND l.leave_start<DATEADD(day,1,CAST(? AS datetime2)) AND l.leave_end>CAST(? AS datetime2)
                    AND NOT EXISTS (SELECT 1 FROM dbo.employee_request_withdrawals w WHERE w.request_id=r.request_id)
                ) THEN 'LEAVE'
                WHEN EXISTS (
                  SELECT 1 FROM dbo.work_schedules s
                  LEFT JOIN dbo.attendance_records a ON a.schedule_id=s.schedule_id AND a.invalidated_at IS NULL
                  WHERE s.employee_id=e.employee_id AND s.work_date=? AND s.cancelled_at IS NULL
                    AND (a.attendance_result IS NULL OR a.attendance_result<>'VANG')
                    AND ((a.actual_start IS NULL AND s.planned_end<?)
                      OR (a.actual_start IS NOT NULL AND a.actual_end IS NULL AND DATEADD(hour,2,s.planned_end)<?))
                ) THEN 'MISSING'
                WHEN EXISTS (
                  SELECT 1 FROM dbo.attendance_records a JOIN dbo.work_schedules s ON s.schedule_id=a.schedule_id
                  WHERE s.employee_id=e.employee_id AND s.work_date=? AND s.cancelled_at IS NULL
                    AND a.invalidated_at IS NULL AND a.attendance_result='DI_LAM' AND a.actual_start IS NOT NULL
                ) THEN 'PRESENT'
                WHEN EXISTS (
                  SELECT 1 FROM dbo.attendance_records a JOIN dbo.work_schedules s ON s.schedule_id=a.schedule_id
                  WHERE s.employee_id=e.employee_id AND s.work_date=? AND s.cancelled_at IS NULL
                    AND a.invalidated_at IS NULL AND a.attendance_result='VANG' AND a.verification_status='DA_XAC_NHAN'
                ) THEN 'ABSENT'
              END status
              FROM dbo.employees e
              WHERE e.employment_status='DANG_LAM'
                AND (?=1 OR (e.employee_id<>? AND EXISTS (
                  SELECT 1 FROM dbo.employee_assignments ea
                  JOIN dbo.hr_department_scopes hs ON hs.department_id=ea.department_id
                  WHERE ea.employee_id=e.employee_id AND ea.effective_from<=?
                    AND (ea.effective_to IS NULL OR ea.effective_to>?)
                    AND hs.hr_account_id=? AND hs.revoked_at IS NULL
                    AND hs.effective_from<=SYSUTCDATETIME()
                    AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())
                )))
            )
            SELECT COUNT_BIG(CASE WHEN status='PRESENT' THEN 1 END),
                   COUNT_BIG(CASE WHEN status='ABSENT' THEN 1 END),
                   COUNT_BIG(CASE WHEN status='LEAVE' THEN 1 END),
                   COUNT_BIG(CASE WHEN status='MISSING' THEN 1 END)
            FROM daily_status
            """, (rs, row) -> new Status(day, rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)),
            day, day, day, now, now, day, day, admin ? 1 : 0, principal.employeeId(), day, day, actor.accountId());
    }
}
