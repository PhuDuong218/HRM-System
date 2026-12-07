package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimePermissionService.VerifiedActor;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * OT request decisions share employee_requests and two schema additions.
 * Requires migration 01 and the existing scheduleTransactionManager.
 * All mutating operations lock the OT row, serialized on the employee row.
 */
/**
 * Service điều phối các quy trình phát sinh của đơn tăng ca (OT) thông qua bảng dùng chung employee_requests.
 * Hỗ trợ hai luồng chính: xin hủy đơn OT đã duyệt (HUY_OT) và xin công nhận giờ OT vượt khung đã duyệt (OT_VUOT).
 * @Service đánh dấu bean tầng nghiệp vụ; mọi thao tác ghi đều khóa dòng OT và nhân viên để tránh xung đột đồng thời.
 */
@Service
public class OvertimeRequestWorkflowService {
    /** Khung giờ OT vượt mức do nhân viên đề xuất (ngày làm việc, thời điểm bắt đầu và kết thúc). */
    public record Window(LocalDate workDate, LocalDateTime start, LocalDateTime end) {
    }

    /** Khung giờ OT vượt mức được quản lý phê duyệt cho từng khoảng thời gian (intervalId). */
    public record DecisionWindow(long intervalId, LocalDateTime approvedStart, LocalDateTime approvedEnd) {
    }

    /** Bản ghi nội bộ đại diện cho dữ liệu đơn OT gốc trong bảng dbo.overtime_requests. */
    private record Ot(long id, long employee, LocalDateTime start, LocalDateTime end,
            LocalDateTime actualStart, LocalDateTime actualEnd, String status, Long confirmedBy) {
    }

    /** Bản ghi nội bộ đại diện cho yêu cầu quy trình trong bảng dbo.employee_requests gắn với đơn OT. */
    private record Request(long id, long otId, long employee, String type, String status) {
    }

    private final JdbcTemplate db;
    private final OvertimePermissionService perms;

    /**
     * Khởi tạo service với JdbcTemplate thao tác SQL trực tiếp và OvertimePermissionService kiểm tra phân quyền.
     */
    public OvertimeRequestWorkflowService(JdbcTemplate db, OvertimePermissionService perms) {
        this.db = db;
        this.perms = perms;
    }

    /**
     * Chức năng: Kiểm tra điều kiện nghiệp vụ; ném lỗi 409 CONFLICT nếu không thỏa mãn.
     * Đầu vào: Biểu thức logic ok và thông báo lỗi why.
     * Xử lý & Kết quả: Ném ResponseStatusException(HttpStatus.CONFLICT) khi ok = false.
     */
    private static void check(boolean ok, String why) {
        if (!ok)
            throw new ResponseStatusException(HttpStatus.CONFLICT, why);
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của lý do gửi yêu cầu hoặc từ chối.
     * Đầu vào: Chuỗi reason từ người dùng.
     * Xử lý & Kết quả: Ném lỗi 400 BAD_REQUEST nếu lý do rỗng hoặc vượt quá 1000 ký tự.
     */
    private static void validReason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 1000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reason is required (max 1000)");
    }

    /**
     * Chức năng: Tải thông tin đơn OT gốc theo overtimeId.
     * Đầu vào: Mã đơn OT (id).
     * Xử lý & Kết quả: Truy vấn dbo.overtime_requests bằng JdbcTemplate; ném 404 nếu không tồn tại, trả về record Ot.
     */
    private Ot ot(long id) {
        var found = db.query(
                "SELECT overtime_id,employee_id,requested_start,requested_end,actual_start,actual_end,status,confirmed_by FROM dbo.overtime_requests WHERE overtime_id=?",
                (r, i) -> new Ot(r.getLong(1), r.getLong(2), r.getObject(3, LocalDateTime.class),
                        r.getObject(4, LocalDateTime.class),
                        r.getObject(5, LocalDateTime.class), r.getObject(6, LocalDateTime.class), r.getString(7),
                        r.getObject(8, Long.class)),
                id);
        if (found.size() != 1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "OT not found");
        return found.get(0);
    }

    /**
     * Chức năng: Khóa bi quan (UPDLOCK, HOLDLOCK) lên dòng nhân viên và dòng OT trước khi cập nhật dữ liệu.
     * Đầu vào: Mã đơn OT (id).
     * Xử lý & Kết quả: Tuần tự hóa thao tác theo nhân viên rồi khóa bản ghi OT và đọc lại dữ liệu mới nhất.
     */
    private Ot lockOt(long id) {
        Ot old = ot(id);
        db.queryForObject("SELECT employee_id FROM dbo.employees WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=?",
                Long.class, old.employee());
        db.queryForObject("SELECT overtime_id FROM dbo.overtime_requests WITH(UPDLOCK,HOLDLOCK) WHERE overtime_id=?",
                Long.class, id);
        return ot(id);
    }

    /**
     * Chức năng: Khóa bi quan yêu cầu quy trình (employee_requests) cùng đơn OT cha tương ứng.
     * Đầu vào: Mã yêu cầu quy trình (requestId).
     * Xử lý & Kết quả: Tìm overtime_id liên kết, khóa OT cha, khóa employee_requests và đối chiếu chủ sở hữu, trả về Request.
     */
    private Request lockRequest(long requestId) {
        var refs = db.query("SELECT d.overtime_id FROM dbo.overtime_request_details d WHERE d.request_id=?",
                (r, i) -> r.getLong(1), requestId);
        if (refs.size() != 1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "OT workflow request not found");
        Ot parent = lockOt(refs.get(0));
        var rs = db.query(
                "SELECT r.request_id,r.employee_id,r.request_type,r.status FROM dbo.employee_requests r WITH(UPDLOCK,HOLDLOCK) WHERE r.request_id=?",
                (r, i) -> new Request(r.getLong(1), parent.id(), r.getLong(2), r.getString(3), r.getString(4)),
                requestId);
        // Đảm bảo yêu cầu thuộc đúng nhân viên của đơn OT cha để tránh sai lệch dữ liệu
        check(rs.size() == 1 && rs.get(0).employee() == parent.employee(), "Request mismatch");
        return rs.get(0);
    }

    /**
     * Chức năng: Đảm bảo đơn OT chưa có yêu cầu cùng loại đang ở trạng thái chờ duyệt (CHO_DUYET).
     * Đầu vào: overtimeId và loại yêu cầu type (HUY_OT hoặc OT_VUOT).
     * Xử lý & Kết quả: Đếm số yêu cầu đang CHO_DUYET; ném lỗi 409 nếu đã tồn tại.
     */
    private void noPending(long overtimeId, String type) {
        Long n = db.queryForObject(
                "SELECT COUNT_BIG(*) FROM dbo.overtime_request_details d JOIN dbo.employee_requests r WITH(UPDLOCK,HOLDLOCK) ON r.request_id=d.request_id WHERE d.overtime_id=? AND r.request_type=? AND r.status='CHO_DUYET'",
                Long.class, overtimeId, type);
        check(n != null && n == 0, "A pending request of this type already exists");
    }

    /**
     * Chức năng: Kiểm tra khoảng thời gian OT có nằm trong kỳ công/bảng lương đã khóa hoặc công bố hay không.
     * Đầu vào: Thời điểm bắt đầu (start) và kết thúc (end).
     * Xử lý & Kết quả: Truy vấn dbo.payroll_batches kết hợp payroll_periods; ném 409 nếu kỳ lương đã khóa/công bố.
     */
    private void notLocked(LocalDateTime start, LocalDateTime end) {
        Long count = db.queryForObject(
                "SELECT COUNT_BIG(*) FROM dbo.payroll_batches b WITH(UPDLOCK,HOLDLOCK) JOIN dbo.payroll_periods p ON p.period_id=b.period_id WHERE (b.locked_at IS NOT NULL OR b.published_at IS NOT NULL) AND p.period_start<? AND p.period_end>=?",
                Long.class, end.toLocalDate().plusDays(1), start.toLocalDate());
        check(count != null && count == 0, "Payroll period locked or published");
    }

    /**
     * Chức năng: Chụp ảnh dữ liệu JSON hiện tại của yêu cầu trong employee_requests phục vụ ghi log kiểm toán.
     * Đầu vào: Mã yêu cầu (requestId).
     * Xử lý & Kết quả: Trả về chuỗi JSON của bản ghi trước/sau khi thay đổi.
     */
    private String auditBefore(long requestId) {
        return db.queryForObject(
                "SELECT (SELECT * FROM dbo.employee_requests WHERE request_id=? FOR JSON PATH,WITHOUT_ARRAY_WRAPPER)",
                String.class, requestId);
    }

    /**
     * Chức năng: Ghi nhật ký thay đổi (audit log) cho thao tác trên quy trình yêu cầu OT.
     * Đầu vào: ID tài khoản thao tác (actor), requestId, mã hành động (action), lý do và dữ liệu JSON trước đó (before).
     * Xử lý & Kết quả: Lấy trạng thái JSON sau cập nhật và chèn bản ghi vào dbo.audit_logs.
     */
    private void audit(long actor, long requestId, String action, String reason, String before) {
        String after = auditBefore(requestId);
        db.update(
                "INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,before_data_json,after_data_json) VALUES(?,?,'employee_requests',?,?,?,?)",
                actor, action, Long.toString(requestId), reason, before, after);
    }

    /**
     * Chức năng: Tạo mới một bản ghi yêu cầu quy trình OT trong employee_requests và bảng liên kết overtime_request_details.
     * Đầu vào: Thông tin người tạo đã xác thực (actor), đơn OT cha (o), loại yêu cầu (type) và lý do (reason).
     * Xử lý & Kết quả: Kiểm tra không trùng đơn chờ duyệt, sinh mã OTR-..., lưu DB, ghi audit và trả về request_id vừa tạo.
     */
    private long newRequest(VerifiedActor actor, Ot o, String type, String reason) {
        noPending(o.id(), type);
        String code = "OTR-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Long id = db.queryForObject(
                "SET NOCOUNT ON; DECLARE @ids TABLE(id bigint); INSERT dbo.employee_requests(employee_id,request_code,request_type,reason,created_by) OUTPUT INSERTED.request_id INTO @ids VALUES(?,?,?,?,?); SELECT id FROM @ids;",
                Long.class,
                o.employee(), code, type, reason.trim(), actor.accountId());
        db.update("INSERT dbo.overtime_request_details(request_id,overtime_id,created_by) VALUES(?,?,?)", id, o.id(),
                actor.accountId());
        audit(actor.accountId(), id, "OT_" + type + "_SUBMIT", reason, null);
        return id;
    }

    /**
     * Chức năng: Nhân viên gửi yêu cầu hủy đơn OT đã được duyệt (quy trình 2 bước: gửi yêu cầu -> quản lý duyệt hủy).
     * Đầu vào: Tài khoản đăng nhập (principal), overtimeId và lý do xin hủy; @Transactional đảm bảo toàn vẹn giao dịch trên scheduleTransactionManager.
     * Xử lý & Kết quả: Khóa OT, kiểm tra quyền chính chủ, đảm bảo đơn ở trạng thái DA_DUYET, chưa tới giờ làm và chưa ghi nhận giờ thực tế; tạo yêu cầu HUY_OT và trả về requestId.
     */
    @Transactional("scheduleTransactionManager")
    public long requestCancellation(AuthenticatedAccount principal, long overtimeId, String reason) {
        validReason(reason);
        Ot o = lockOt(overtimeId);
        // Xác thực người gửi phải là nhân viên sở hữu đơn OT
        VerifiedActor actor = perms.requireOwner(principal, o.employee());
        // Chỉ đơn đã duyệt, chưa bắt đầu và chưa có dữ liệu chấm công thực tế mới được xin hủy qua quy trình
        check("DA_DUYET".equals(o.status()), "Only approved OT uses two-step cancellation");
        check(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).isBefore(o.start()), "OT already started");
        check(o.actualStart() == null && o.actualEnd() == null && o.confirmedBy() == null, "OT has actual work");
        return newRequest(actor, o, "HUY_OT", reason);
    }

    /**
     * Chức năng: Nhân viên gửi yêu cầu công nhận các khoảng giờ làm thêm vượt khung đã được duyệt ban đầu (OT_VUOT).
     * Đầu vào: Tài khoản đăng nhập (principal), overtimeId, lý do và danh sách khung giờ vượt (windows); @Transactional quản lý giao dịch DB.
     * Xử lý & Kết quả: Kiểm tra quyền chính chủ, xác nhận đã có giờ thực tế chưa chốt, validate từng khung giờ không trùng nghỉ giải lao/không đè khung đã duyệt, lưu vào overtime_overflow_intervals và trả về requestId.
     */
    @Transactional("scheduleTransactionManager")
    public long requestOverflow(AuthenticatedAccount principal, long overtimeId, String reason, List<Window> windows) {
        validReason(reason);
        Ot o = lockOt(overtimeId);
        VerifiedActor actor = perms.requireOwner(principal, o.employee());
        // Yêu cầu OT đã duyệt, đã ghi nhận giờ thực tế và chưa được HR chốt xác nhận
        check("DA_DUYET".equals(o.status()) && o.confirmedBy() == null && o.actualStart() != null
                && o.actualEnd() != null, "Actual OT must be recorded and unconfirmed");
        // Kiểm tra nếu đang mở chu kỳ hiệu chỉnh giờ thực tế thì phải hoàn tất trước khi xin OT vượt
        var correction=db.query("SELECT TOP(1) action FROM dbo.audit_logs WHERE target_table='overtime_requests' AND target_record_key=? AND action IN ('OT_REOPEN_CONFIRMATION','OT_ACTUAL','OT_ACTUAL_AMEND','OT_CONFIRM') ORDER BY occurred_at DESC,audit_id DESC",(rs,n)->rs.getString(1),Long.toString(overtimeId));
        check(correction.isEmpty()||!"OT_REOPEN_CONFIRMATION".equals(correction.get(0)),"Complete the opened actual OT amendment before requesting overflow");
        check(windows != null && !windows.isEmpty(), "Overflow windows required");
        // Validate BEFORE sorting: Comparator.comparing(Window::start) otherwise
        // throws NullPointerException for a null entry or null start time.
        for (Window window : windows) {
            if (window == null || window.workDate() == null || window.start() == null
                    || window.end() == null || !window.start().isBefore(window.end())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid overflow window");
            }
        }
        var sorted = new ArrayList<>(windows);
        sorted.sort(Comparator.comparing(Window::start));
        LocalDateTime previousEnd = null;
        for (Window w : sorted) {
            // Đảm bảo từng khung giờ vượt nằm gọn trong ngày làm việc, thuộc khoảng thực tế, nằm ngoài khung đã duyệt, không chồng chéo và không cắt giờ nghỉ
            check(w != null && w.workDate() != null && w.start() != null && w.end() != null
                    && w.start().isBefore(w.end()), "Invalid window");
            check(w.workDate().equals(w.start().toLocalDate())
                    && !w.end().isAfter(w.workDate().plusDays(1).atStartOfDay()), "Window crosses day");
            check(!w.start().isBefore(o.actualStart()) && !w.end().isAfter(o.actualEnd()), "Window outside actual OT");
            check(w.end().isBefore(o.start()) || w.start().isAfter(o.end()) || w.end().equals(o.start())
                    || w.start().equals(o.end()), "Window must be wholly outside originally approved interval");
            check(previousEnd == null || !w.start().isBefore(previousEnd), "Overlapping requested windows");
            Long breaks = db.queryForObject(
                    "SELECT COUNT_BIG(*) FROM dbo.overtime_breaks WHERE overtime_id=? AND is_active=1 AND break_start<? AND break_end>?",
                    Long.class, o.id(), w.end(), w.start());
            check(breaks != null && breaks == 0, "Overflow intersects OT break");
            previousEnd = w.end();
        }
        notLocked(o.actualStart(), o.actualEnd());
        long id = newRequest(actor, o, "OT_VUOT", reason);
        for (Window w : sorted)
            db.update(
                    "INSERT dbo.overtime_overflow_intervals(request_id,work_date,requested_start,requested_end,created_by) VALUES(?,?,?,?,?)",
                    id, w.workDate(), w.start(), w.end(), actor.accountId());
        return id;
    }

    /**
     * Read one OT workflow's intervals; caller must own the request or have
     * approval scope.
     */
    /**
     * Chức năng: Xem danh sách các khung giờ vượt đã đề xuất/đã duyệt của một yêu cầu quy trình OT.
     * Đầu vào: Tài khoản đăng nhập (principal) và requestId; @Transactional(readOnly = true) tối ưu truy vấn chỉ đọc.
     * Xử lý & Kết quả: Kiểm tra quyền chính chủ hoặc quyền xem/duyệt của quản lý/HR, truy vấn bảng overtime_overflow_intervals và trả về danh sách.
     */
    @Transactional(value = "scheduleTransactionManager", readOnly = true)
    public List<Map<String, Object>> intervals(AuthenticatedAccount principal, long requestId) {
        var found = db.query(
                "SELECT d.overtime_id,r.employee_id,r.request_type FROM dbo.overtime_request_details d JOIN dbo.employee_requests r ON r.request_id=d.request_id WHERE d.request_id=?",
                (rs, i) -> new Object[] { rs.getLong(1), rs.getLong(2), rs.getString(3) }, requestId);
        if (found.size() != 1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow request not found");
        long otId = (Long) found.get(0)[0], employee = (Long) found.get(0)[1];
        Ot o = ot(otId);
        check(o.employee() == employee, "Workflow request owner mismatch");
        // Phân nhánh kiểm tra quyền: nếu không phải chính nhân viên đó thì phải có quyền xem/phạm vi quản lý theo ngày OT
        var actor = perms.active(principal);
        if (actor.employeeId() == null || actor.employeeId() != employee)
            perms.requireView(principal, employee, o.start().toLocalDate());
        else
            perms.requireOwner(principal, employee);
        return db.queryForList(
                "SELECT interval_id,work_date,requested_start,requested_end,approved_start,approved_end FROM dbo.overtime_overflow_intervals WHERE request_id=? ORDER BY work_date,requested_start,interval_id",
                requestId);
    }

    /**
     * Chức năng: Phê duyệt hoặc từ chối yêu cầu quy trình OT (HUY_OT hoặc OT_VUOT).
     * Đầu vào: Tài khoản quản lý (principal), requestId, cờ duyệt (approve), lý do từ chối và danh sách khung giờ chấp thuận (accepted); @Transactional quản lý giao dịch.
     * Xử lý & Kết quả: Khóa yêu cầu, kiểm tra quyền duyệt và kỳ lương chưa khóa; nếu duyệt HUY_OT thì cập nhật đơn OT sang DA_HUY trước; nếu duyệt OT_VUOT thì cập nhật các khoảng được duyệt; cuối cùng cập nhật employee_requests và ghi audit.
     */
    @Transactional("scheduleTransactionManager")
    public void decide(AuthenticatedAccount principal, long requestId, boolean approve, String rejectReason,
            List<DecisionWindow> accepted) {
        Request r = lockRequest(requestId);
        Ot o = ot(r.otId());
        // Chỉ người có thẩm quyền duyệt đối với nhân viên và ngày OT mới được xử lý
        VerifiedActor actor = perms.requireApprove(principal, o.employee(), o.start().toLocalDate());
        check("CHO_DUYET".equals(r.status()), "Request was already processed");
        check("DA_DUYET".equals(o.status()) && o.confirmedBy() == null, "OT no longer eligible");
        if (!approve)
            validReason(rejectReason);
        notLocked(o.actualStart() == null ? o.start() : o.actualStart(),
                o.actualEnd() == null ? o.end() : o.actualEnd());
        // Trường hợp duyệt hủy OT: chỉ cho phép khi chưa tới giờ OT và chưa phát sinh giờ thực tế
        if (approve && "HUY_OT".equals(r.type())) {
            check(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).isBefore(o.start()), "OT already started");
            check(o.actualStart() == null && o.actualEnd() == null, "OT already has recorded work");
        }
        // Trường hợp duyệt OT vượt: kiểm tra từng khoảng chấp thuận nằm trong đề xuất, không chồng lấn, không dính giờ nghỉ hoặc đơn vượt đã duyệt trước đó
        if (approve && "OT_VUOT".equals(r.type())) {
            check(o.actualStart() != null && o.actualEnd() != null, "Missing actual OT");
            check(accepted != null && !accepted.isEmpty(), "Accepted intervals required");
            Set<Long> used = new HashSet<>();
            var acceptedSorted = new ArrayList<>(accepted);
            check(acceptedSorted.stream().noneMatch(Objects::isNull), "Decision window missing");
            acceptedSorted.sort(Comparator.comparing(DecisionWindow::approvedStart,
                    Comparator.nullsFirst(Comparator.naturalOrder())));
            LocalDateTime previousApprovedEnd = null;
            for (DecisionWindow d : acceptedSorted) {
                check(d.approvedStart() != null && d.approvedEnd() != null, "Decision window requires both endpoints");
                check(previousApprovedEnd == null || !d.approvedStart().isBefore(previousApprovedEnd),
                        "Approved intervals overlap");
                previousApprovedEnd = d.approvedEnd();
                check(d != null && used.add(d.intervalId()) && d.approvedStart() != null && d.approvedEnd() != null
                        && d.approvedStart().isBefore(d.approvedEnd()), "Invalid decision interval");
                var row = db.query(
                        "SELECT requested_start,requested_end FROM dbo.overtime_overflow_intervals WHERE request_id=? AND interval_id=?",
                        (rs, i) -> new LocalDateTime[] { rs.getObject(1, LocalDateTime.class),
                                rs.getObject(2, LocalDateTime.class) },
                        requestId, d.intervalId());
                check(row.size() == 1 && !d.approvedStart().isBefore(row.get(0)[0])
                        && !d.approvedEnd().isAfter(row.get(0)[1]), "Approved range outside request");
                Long breaks = db.queryForObject(
                        "SELECT COUNT_BIG(*) FROM dbo.overtime_breaks WHERE overtime_id=? AND is_active=1 AND break_start<? AND break_end>?",
                        Long.class, o.id(), d.approvedEnd(), d.approvedStart());
                check(breaks != null && breaks == 0, "Approved range contains break");
                Long duplicates = db.queryForObject(
                        "SELECT COUNT_BIG(*) FROM dbo.overtime_overflow_intervals i JOIN dbo.overtime_request_details detail ON detail.request_id=i.request_id JOIN dbo.employee_requests er ON er.request_id=i.request_id WHERE detail.overtime_id=? AND er.status='DA_DUYET' AND er.request_type='OT_VUOT' AND i.approved_start<? AND i.approved_end>?",
                        Long.class, o.id(), d.approvedEnd(), d.approvedStart());
                check(duplicates != null && duplicates == 0,
                        "Previously approved overflow intersects proposed interval");
                db.update(
                        "UPDATE dbo.overtime_overflow_intervals SET approved_start=?,approved_end=? WHERE interval_id=? AND request_id=?",
                        d.approvedStart(), d.approvedEnd(), d.intervalId(), requestId);
            }
            // As a defense-in-depth rule, do not let a new decision overwrite a previously
            // approved interval.
        }
        // Capture request state before modification. The existing SQL trigger on
        // employee_requests requires the parent OT to be DA_HUY by the time the
        // HUY_OT request is approved. Update the parent FIRST, in this transaction.
        String before = auditBefore(requestId);
        if (approve && "HUY_OT".equals(r.type())) {
            int changed = db.update(
                    "UPDATE dbo.overtime_requests SET status='DA_HUY' WHERE overtime_id=? AND status='DA_DUYET' AND actual_start IS NULL AND actual_end IS NULL AND confirmed_by IS NULL AND confirmed_at IS NULL",
                    o.id());
            check(changed == 1, "Cancellation concurrent conflict");
        }
        int updated = db.update(
                "UPDATE dbo.employee_requests SET status=?,processed_by=?,processed_at=SYSUTCDATETIME(),rejection_reason=? WHERE request_id=? AND status='CHO_DUYET'",
                approve ? "DA_DUYET" : "TU_CHOI", actor.accountId(), approve ? null : rejectReason.trim(), requestId);
        check(updated == 1, "Request was concurrently processed");
        audit(actor.accountId(), requestId, approve ? "OT_REQUEST_APPROVE" : "OT_REQUEST_REJECT",
                approve ? "Approved" : rejectReason, before);
    }
}
