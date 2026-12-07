package com.hrm.service;

import com.hrm.dto.DetailedWorkTimeDTOs.ShiftWithBreaks;
import com.hrm.dto.WorkTimeDTOs.ShiftInput;
import com.hrm.dto.WorkTimeDTOs.ShiftView;
import com.hrm.security.AuthenticatedAccount;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Detailed shift CRUD without enabling unrelated hrm.task APIs.
 * Service xử lý thao tác ghi (tạo, sửa, khóa/mở khóa) đối với danh mục mẫu ca làm việc và khoảng nghỉ chi tiết.
 * Tích hợp kiểm tra quyền, khóa dòng dữ liệu và ghi nhật ký kiểm toán (audit log) cho mọi thay đổi.
 * Annotation @Service đánh dấu bean tầng nghiệp vụ trong Spring.
 */
@Service
public class WorkShiftManagementWriteService {
    private final JdbcTemplate db;
    private final WorkShiftPermissionService permissions;
    private final WorkShiftService shifts;
    private final DetailedWorkTimeService detailed;
    private final JsonMapper json;

    /**
     * Khởi tạo service với JdbcTemplate, kiểm tra quyền ca, service đọc ca, xử lý thời gian chi tiết và JsonMapper để ghi log.
     */
    public WorkShiftManagementWriteService(JdbcTemplate db, WorkShiftPermissionService permissions,
            WorkShiftService shifts, DetailedWorkTimeService detailed, JsonMapper json) {
        this.db = db;
        this.permissions = permissions;
        this.shifts = shifts;
        this.detailed = detailed;
        this.json = json;
    }

    /**
     * Chức năng: Tạo nhanh ngoại lệ HTTP 409 CONFLICT kèm thông báo lý do nghiệp vụ.
     * Đầu vào: reason (thông điệp lỗi xung đột).
     * Xử lý & Kết quả: Trả về ResponseStatusException mã 409.
     */
    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    /**
     * Chức năng: Đọc và khóa độc quyền bản ghi ca làm việc hiện tại trong suốt transaction.
     * Đầu vào: id (mã ca làm việc).
     * Xử lý & Kết quả: Truy vấn dbo.work_shifts với WITH (UPDLOCK,HOLDLOCK); trả về ShiftView hoặc ném 404 NOT_FOUND nếu không tồn tại.
     */
    private ShiftView locked(long id) {
        return db.query("""
                SELECT shift_id,shift_code,shift_name,start_time,end_time,end_day_offset,break_minutes,is_active
                FROM dbo.work_shifts WITH (UPDLOCK,HOLDLOCK) WHERE shift_id=?
                """, (r, n) -> new ShiftView(r.getLong(1), r.getString(2), r.getString(3),
                r.getTime(4).toLocalTime(), r.getTime(5).toLocalTime(), r.getInt(6), r.getInt(7), r.getBoolean(8)), id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca"));
    }

    /**
     * Chức năng: Ghi nhận lịch sử thay đổi (audit log) của mẫu ca làm việc vào bảng dbo.audit_logs.
     * Đầu vào: actor (tài khoản thao tác), id (mã ca), action (mã hành động), reason (lý do), before/after (dữ liệu trước và sau khi sửa).
     * Xử lý & Kết quả: Tuần tự hóa before/after sang JSON qua JsonMapper và INSERT vào dbo.audit_logs.
     */
    private void audit(AuthenticatedAccount actor, long id, String action, String reason, Object before, Object after) {
        db.update("""
                INSERT INTO dbo.audit_logs(actor_account_id,occurred_at,action,target_table,
                    target_record_key,reason,before_data_json,after_data_json)
                VALUES (?,SYSUTCDATETIME(),?,'work_shifts',?,?,?,?)
                """, actor.accountId(), action, String.valueOf(id), reason,
                before == null ? null : json.writeValueAsString(before),
                after == null ? null : json.writeValueAsString(after));
    }

    /**
     * Chức năng: Tạo mới mẫu ca làm việc kèm danh sách khoảng nghỉ chi tiết.
     * Đầu vào: @Transactional("scheduleTransactionManager") bảo toàn dữ liệu và log; actor (người tạo), input (ShiftWithBreaks).
     * Xử lý & Kết quả: Kiểm tra quyền qua WorkShiftPermissionService, validate mã/tên/trạng thái ca, gọi DetailedWorkTimeService.createShift(), ghi audit log và trả về ShiftView.
     */
    @Transactional("scheduleTransactionManager")
    public ShiftView create(AuthenticatedAccount actor, ShiftWithBreaks input) {
        permissions.requireManage(actor);
        // Đảm bảo dữ liệu mẫu ca và danh sách khoảng nghỉ không bị thiếu
        if (input == null || input.shift() == null || input.breaks() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu thông tin mẫu ca");
        ShiftInput shift = input.shift();
        // Ca mới khởi tạo bắt buộc phải đang ở trạng thái kích hoạt (active)
        if (!shift.active())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ca mới phải ở trạng thái hoạt động");
        // Kiểm tra mã ca: không rỗng, tối đa 50 ký tự và chỉ chứa chữ, số, gạch dưới hoặc gạch ngang
        if (shift.shiftCode() == null || shift.shiftCode().isBlank()
                || shift.shiftCode().trim().length() > 50
                || !shift.shiftCode().trim().matches("[A-Za-z0-9_-]+"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã ca không hợp lệ");
        // Kiểm tra tên ca không được trống và không vượt quá 200 ký tự
        if (shift.shiftName() == null || shift.shiftName().isBlank()
                || shift.shiftName().trim().length() > 200)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên ca không hợp lệ");
        ShiftView result = detailed.createShift(actor, input);
        audit(actor, result.shiftId(), "WORK_SHIFT_CREATE", "Tạo mẫu ca và khoảng nghỉ chi tiết", null, result);
        return result;
    }

    /**
     * Only the name can change while detailed break storage is unavailable.
     * Chức năng: Cập nhật thông tin cơ bản (chỉ đổi tên ca) khi ca đang hoạt động.
     * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), id (mã ca), shiftName (tên mới).
     * Xử lý & Kết quả: Kiểm tra quyền và tên hợp lệ, khóa dòng ca, kiểm tra ca đang mở khóa, UPDATE tên ca vào dbo.work_shifts, ghi audit log và trả về ShiftView sau cập nhật.
     */
    @Transactional("scheduleTransactionManager")
    public ShiftView updateBasicInfo(AuthenticatedAccount actor, long id, String shiftName) {
        permissions.requireManage(actor);
        if (shiftName == null || shiftName.isBlank() || shiftName.trim().length() > 200)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên ca không hợp lệ");
        ShiftView before = locked(id);
        // Không cho phép đổi tên nếu ca đang bị khóa
        if (!before.active())
            throw conflict("Phải mở khóa ca trước khi sửa");
        String name = shiftName.trim();
        // Trả về luôn nếu tên mới giống hệt tên hiện tại để tránh ghi DB và audit thừa
        if (before.shiftName().equals(name))
            return before;
        int changed = db.update("UPDATE dbo.work_shifts SET shift_name=? WHERE shift_id=? AND is_active=1", name, id);
        if (changed != 1)
            throw conflict("Trạng thái ca đã thay đổi");
        ShiftView after = locked(id);
        audit(actor, id, "WORK_SHIFT_BASIC_INFO_UPDATE", "Đổi tên mẫu ca", before, after);
        return after;
    }

    /**
     * Preserve existing schedules; update only the template and its break history.
     * Chức năng: Cập nhật toàn bộ thông tin mẫu ca và các khoảng nghỉ chi tiết (giữ nguyên các lịch đã xếp trước đó).
     * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), id (mã ca), input (ShiftWithBreaks mới).
     * Xử lý & Kết quả: Kiểm tra quyền, khóa bản ghi cũ, chặn đổi mã ca (shiftCode), gọi DetailedWorkTimeService.updateShift(), ghi audit log và trả về ShiftView mới.
     */
    @Transactional("scheduleTransactionManager")
    public ShiftView update(AuthenticatedAccount actor, long id, ShiftWithBreaks input) {
        permissions.requireManage(actor);
        if (input == null || input.shift() == null || input.breaks() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu thông tin mẫu ca");
        ShiftView before = locked(id);
        // Mã ca (shiftCode) là định danh nghiệp vụ cố định, không cho phép thay đổi khi cập nhật
        if (!before.shiftCode().equals(input.shift().shiftCode()))
            throw conflict("Không được thay đổi mã ca");
        ShiftView after = detailed.updateShift(actor, id, input);
        audit(actor, id, "WORK_SHIFT_UPDATE", "Cập nhật mẫu ca và khoảng nghỉ chi tiết", before, after);
        return after;
    }

    /**
     * Chức năng: Kích hoạt (mở khóa) hoặc vô hiệu hóa (khóa) một mẫu ca làm việc.
     * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), id (mã ca), active (trạng thái đích), reason (lý do bắt buộc).
     * Xử lý & Kết quả: Kiểm tra quyền và lý do, khóa bản ghi, kiểm tra ràng buộc thời lượng nếu mở khóa, UPDATE cột is_active, ghi audit log và trả về ShiftView mới.
     */
    @Transactional("scheduleTransactionManager")
    public ShiftView setActive(AuthenticatedAccount actor, long id, boolean active, String reason) {
        permissions.requireManage(actor);
        // Bắt buộc người thao tác nhập lý do để lưu vết kiểm toán khi khóa/mở khóa ca
        if (reason == null || reason.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bắt buộc nhập lý do khóa/mở khóa");
        ShiftView before = locked(id);
        // Chặn thao tác thừa nếu ca đã ở đúng trạng thái yêu cầu
        if (before.active() == active)
            throw conflict("Ca đã ở trạng thái yêu cầu");
        if (active) {
            // Avoid activating a template with invalid duration or unverifiable break
            // details.
            // Tính tổng thời lượng ca (có cộng thêm 1440 phút nếu ca kết thúc sang ngày hôm sau)
            long duration = java.time.Duration.between(before.startTime(), before.endTime()).toMinutes()
                    + 1440L * before.endDayOffset();
            // Kiểm tra tổng thời lượng (trong khoảng 1..1440 phút) và tổng phút nghỉ hợp lệ trước khi kích hoạt lại
            if (duration <= 0 || duration > 1440 || before.breakMinutes() < 0 || before.breakMinutes() > duration)
                throw conflict("Thông tin ca không hợp lệ để mở khóa");
            // Re-activation restores the existing template only. No detailed-break
            // verification is possible in hrm_db (no work_shift_breaks table).
            // This check validates aggregate minutes, NOT break interval timing.
            // Do not mutate break_minutes, times, code, or schedules here.
        }
        // Cập nhật có điều kiện is_active=!active để chống xung đột cập nhật đồng thời
        int changed = db.update("UPDATE dbo.work_shifts SET is_active=? WHERE shift_id=? AND is_active=?",
                active, id, !active);
        if (changed != 1)
            throw conflict("Trạng thái ca đã thay đổi");
        ShiftView after = locked(id);
        audit(actor, id, active ? "WORK_SHIFT_ACTIVATE" : "WORK_SHIFT_DEACTIVATE", reason.trim(), before, after);
        return after;
    }
}
