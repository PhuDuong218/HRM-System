package com.hrm.controller;

import java.util.List;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.jdbc.core.JdbcTemplate;
import com.hrm.service.DetailedWorkTimeService;
import com.hrm.dto.DetailedWorkTimeDTOs.OffsetBreak;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hrm.dto.WorkTimeDTOs.ShiftView;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.WorkShiftPermissionService;
import com.hrm.service.WorkShiftService;

/**
 * Read-only management endpoints while the task write/API controller is
 * disabled.
 * When hrm.task.api-enabled=true, WorkShiftController owns these URLs instead.
 */
/**
 * Controller chỉ đọc (read-only) phục vụ tra cứu danh sách ca làm việc, chi tiết giờ nghỉ và kiểm tra quyền quản lý ca.
 * Đường dẫn API gốc: {@code /api/management/shifts} ({@code @RestController}, {@code @RequestMapping}).
 * Annotation {@code @ConditionalOnProperty} kích hoạt controller này khi API task cũ đang tắt
 * ({@code hrm.task.api-enabled=false} hoặc chưa cấu hình) để tránh trùng URL với {@code WorkShiftController}.
 */
@RestController
@RequestMapping("/api/management/shifts")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "false", matchIfMissing = true)
public class WorkShiftReadOnlyController {

    private final WorkShiftService shifts;
    private final JdbcTemplate db;
    private final DetailedWorkTimeService detailed;
    private final WorkShiftPermissionService permissions;

    /**
     * Hàm khởi tạo controller với các service đọc ca làm việc, kiểm tra quyền, chi tiết giờ nghỉ và {@code JdbcTemplate}.
     *
     * @param shifts Service truy vấn danh sách và thông tin cơ bản ca làm việc.
     * @param permissions Service kiểm tra quyền xem và quản lý ca làm việc.
     * @param db JdbcTemplate dùng để truy vấn SQL lọc ca làm việc theo khoảng ngày được phân lịch.
     * @param detailed Service lấy danh sách các khoảng nghỉ giải lao chi tiết của ca làm việc.
     */
    public WorkShiftReadOnlyController(WorkShiftService shifts, WorkShiftPermissionService permissions, JdbcTemplate db,
            DetailedWorkTimeService detailed) {
        this.db = db;
        this.detailed = detailed;
        this.shifts = shifts;
        this.permissions = permissions;
    }

    /**
     * Chức năng: {@code GET /api/management/shifts} — Lấy danh sách ca làm việc, có thể lọc theo khoảng ngày từng được phân lịch.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản hiện tại ({@code actor});
     * {@code @RequestParam(required = false)} nhận hai mốc ngày lọc tùy chọn {@code usedFrom} và {@code usedTo}.
     * Xử lý & Kết quả: Kiểm tra quyền xem qua {@code permissions.requireView(actor)}; nếu không lọc ngày thì gọi
     * {@code shifts.list()}, ngược lại truy vấn SQL qua {@code JdbcTemplate} và trả về danh sách {@link ShiftView}.
     */
    @GetMapping
    public List<ShiftView> list(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam(required = false) LocalDate usedFrom,
            @RequestParam(required = false) LocalDate usedTo) {
        // Kiểm tra quyền xem danh sách ca làm việc của người dùng hiện tại
        permissions.requireView(actor);
        // Nếu không truyền khoảng ngày lọc thì trả về toàn bộ danh sách ca từ service
        if (usedFrom == null && usedTo == null)
            return shifts.list();
        // Kiểm tra tính hợp lệ của khoảng ngày: ngày bắt đầu không được lớn hơn ngày kết thúc
        if (usedFrom != null && usedTo != null && usedFrom.isAfter(usedTo))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng ngày không hợp lệ");
        // Only filter templates referenced by schedules in the requested date window.
        // The shift template's status does not affect historical references.
        // Truy vấn các ca mẫu có phát sinh lịch làm việc (work_schedules) nằm trong khoảng ngày lọc
        return db.query("""
                SELECT ws.shift_id, ws.shift_code, ws.shift_name, ws.start_time, ws.end_time,
                       ws.end_day_offset, ws.break_minutes, ws.is_active
                FROM dbo.work_shifts ws
                WHERE EXISTS (SELECT 1 FROM dbo.work_schedules s
                              WHERE s.shift_id=ws.shift_id
                                AND (? IS NULL OR s.work_date>=?)
                                AND (? IS NULL OR s.work_date<=?))
                ORDER BY ws.shift_id
                """, (r, i) -> new ShiftView(r.getLong(1), r.getString(2), r.getString(3),
                r.getTime(4).toLocalTime(), r.getTime(5).toLocalTime(),
                r.getInt(6), r.getInt(7), r.getBoolean(8)),
                usedFrom, usedFrom, usedTo, usedTo);
    }

    /**
     * DTO dạng record gộp thông tin cơ bản của ca làm việc ({@code shift}) và danh sách khoảng nghỉ giải lao ({@code breaks}).
     */
    public record ShiftDetail(ShiftView shift, List<OffsetBreak> breaks) {
    }

    /**
     * Chức năng: {@code GET /api/management/shifts/{id}/details} — Lấy chi tiết ca làm việc kèm danh sách giờ nghỉ giải lao.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản hiện tại; {@code @PathVariable} lấy {@code id} ca làm việc.
     * Xử lý & Kết quả: Kiểm tra quyền xem qua {@code permissions.requireView(actor)}, gọi {@code shifts.get(id)}
     * và {@code detailed.shiftBreaks(id)} để trả về {@link ShiftDetail}.
     */
    @GetMapping("/{id}/details")
    public ShiftDetail details(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id) {
        // Xác thực người dùng có quyền xem thông tin ca làm việc
        permissions.requireView(actor);
        return new ShiftDetail(shifts.get(id), detailed.shiftBreaks(id));
    }

    /**
     * Chức năng: {@code GET /api/management/shifts/{id}} — Lấy thông tin cơ bản của một ca làm việc theo {@code id}.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản hiện tại; {@code @PathVariable} lấy {@code id} ca làm việc.
     * Xử lý & Kết quả: Kiểm tra quyền xem qua {@code permissions.requireView(actor)}, sau đó gọi {@code shifts.get(id)} và trả về {@link ShiftView}.
     */
    @GetMapping("/{id}")
    public ShiftView get(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id) {
        // Xác thực người dùng có quyền xem thông tin ca làm việc
        permissions.requireView(actor);
        return shifts.get(id);
    }

    /**
     * Chức năng: {@code GET /api/management/shifts/capabilities} — Kiểm tra quyền thao tác quản lý ca của tài khoản hiện tại.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản đang đăng nhập ({@code actor}).
     * Xử lý & Kết quả: Kiểm tra quyền xem qua {@code requireView}, sau đó thử kiểm tra {@code permissions.requireManage(actor)}
     * để trả về {@code Map} chứa khóa {@code "canManage"} ({@code true} hoặc {@code false}).
     */
    @GetMapping("/capabilities")
    public java.util.Map<String, Boolean> capabilities(
            @AuthenticationPrincipal AuthenticatedAccount actor) {

        // Đảm bảo người dùng tối thiểu phải có quyền xem ca làm việc
        permissions.requireView(actor);

        // Thử kiểm tra quyền quản lý; nếu bị từ chối với mã 403 thì trả về canManage = false
        try {
            permissions.requireManage(actor);
            return java.util.Map.of("canManage", true);
        } catch (ResponseStatusException denied) {
            // Chỉ chuyển thành false khi lỗi là 403 Forbidden; các lỗi khác ném lại nguyên trạng
            if (denied.getStatusCode().value() != 403) {
                throw denied;
            }
            return java.util.Map.of("canManage", false);
        }
    }
}
