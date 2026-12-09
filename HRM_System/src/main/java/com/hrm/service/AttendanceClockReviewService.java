package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/**
 * Service (@Service) xử lý nghiệp vụ đối soát (review) giờ check-in hoặc
 * check-out cho bản ghi chấm công.
 * Đảm bảo khóa bi quan (UPDLOCK, HOLDLOCK), kiểm tra optimistic lock qua
 * row_version, ghi nhật ký kiểm toán và phát thông báo.
 */
@Service
public class AttendanceClockReviewService {
    // Bean thông báo tùy chọn (required=false) dùng để phát sự kiện sau khi đối
    // soát thành công.
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AttendanceNotifications notifications;
    private final JdbcTemplate db;
    private final AttendancePortalService portal;

    /**
     * Chức năng: Hàm khởi tạo tiêm JdbcTemplate thao tác DB và
     * AttendancePortalService để kiểm tra quyền cũng như tải chi tiết công.
     */
    public AttendanceClockReviewService(JdbcTemplate db, AttendancePortalService portal) {
        this.db = db;
        this.portal = portal;
    }

    /**
     * Chức năng: Thực hiện đối soát giờ vào (checkIn=true) hoặc giờ ra
     * (checkIn=false) cho bản ghi chấm công kèm lý do.
     * Đầu vào / Annotation: @Transactional("scheduleTransactionManager") bảo đảm
     * toàn vẹn giao dịch; nhận actor, attendanceId, cờ checkIn, expectedVersion
     * (Base64 row_version) và reason.
     * Xử lý & Kết quả: Khóa dòng nhân viên và chấm công, kiểm tra quyền/trạng thái
     * qua portal.detail, cập nhật theo row_version, ghi audit_logs, gửi thông báo
     * và trả về chi tiết công mới nhất.
     */
    @Transactional("scheduleTransactionManager")
    public Object review(AuthenticatedAccount actor, long attendanceId, boolean checkIn, String expectedVersion,
            String reason) {
        // Bắt buộc có lý do đối soát hợp lệ (không rỗng và tối đa 1000 ký tự).
        if (reason == null || reason.isBlank() || reason.length() > 1000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nhập lý do đối soát, tối đa 1000 ký tự.");
        long employee = db.queryForObject(
                "SELECT employee_id FROM dbo.attendance_records WHERE attendance_id=? AND invalidated_at IS NULL",
                Long.class, attendanceId);
        // Khóa bi quan dòng nhân viên và dòng chấm công để tuần tự hóa các thao tác
        // sửa/đối soát đồng thời.
        db.queryForObject("SELECT employee_id FROM dbo.employees WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=?",
                Long.class, employee);
        long schedule = db.queryForObject(
                "SELECT schedule_id FROM dbo.attendance_records WITH(UPDLOCK,HOLDLOCK) WHERE attendance_id=? AND invalidated_at IS NULL",
                Long.class, attendanceId);
        var row = portal.detail(actor, false, schedule).row();
        // Kiểm tra quyền đối soát, đã có dữ liệu giờ chấm công, chưa đối soát trước đó
        // và kỳ công chưa bị khóa.
        if (!(checkIn ? row.canReviewCheckIn() : row.canReviewCheckOut()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không có quyền, giờ chưa được ghi nhận, đã đối soát hoặc kỳ đã khóa.");
        // Kiểm tra phiên bản dữ liệu (optimistic locking) khớp với bản ghi người dùng
        // đang xem.
        if (expectedVersion == null || !expectedVersion.equals(row.version()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Công đã thay đổi; tải lại trước khi đối soát.");
        String prefix = checkIn ? "check_in" : "check_out", actual = checkIn ? "actual_start" : "actual_end";
        String before = snapshot(attendanceId);
        // SQL Server sessions may have NOCOUNT enabled; JDBC update counts then do not
        // identify matched records. OUTPUT INTO works with triggers and preserves
        // version checks.
        Integer count = db.queryForObject("DECLARE @changed TABLE(id bigint); UPDATE dbo.attendance_records SET "
                + prefix + "_reviewed_by=?," + prefix + "_reviewed_at=SYSUTCDATETIME()," + prefix + "_reviewed_value="
                + actual
                + " OUTPUT INSERTED.attendance_id INTO @changed WHERE attendance_id=? AND row_version=? AND invalidated_at IS NULL; SELECT COUNT(*) FROM @changed",
                Integer.class, actor.accountId(), attendanceId, Base64.getDecoder().decode(expectedVersion));
        // Nếu không cập nhật đúng 1 dòng nghĩa là row_version đã thay đổi đồng thời.
        if (count == null || count != 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Công đã thay đổi đồng thời.");
        // Lưu nhật ký kiểm toán trước/sau khi đối soát vào bảng audit_logs.
        db.update(
                "INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,before_data_json,after_data_json) VALUES(?,?,'attendance_records',?,?,?,?)",
                actor.accountId(), checkIn ? "ATTENDANCE_REVIEW_CHECK_IN" : "ATTENDANCE_REVIEW_CHECK_OUT",
                Long.toString(attendanceId), reason.trim(), before, snapshot(attendanceId));
        if (notifications != null)
            notifications.publishRecord(attendanceId,
                    checkIn ? "ATTENDANCE_REVIEW_CHECK_IN" : "ATTENDANCE_REVIEW_CHECK_OUT", actor.accountId());
        return portal.detail(actor, false, schedule);
    }

    /**
     * Chức năng: Chụp ảnh dữ liệu hiện tại của một bản ghi attendance_records dưới
     * dạng chuỗi JSON để lưu lịch sử audit_logs.
     * Đầu vào: id (mã attendance_id).
     * Xử lý & Kết quả: Truy vấn SQL Server FOR JSON PATH và trả về chuỗi JSON đại
     * diện bản ghi.
     */
    private String snapshot(long id) {
        return db.queryForObject(
                "SELECT (SELECT * FROM dbo.attendance_records WHERE attendance_id=? FOR JSON PATH,WITHOUT_ARRAY_WRAPPER)",
                String.class, id);
    }
}
