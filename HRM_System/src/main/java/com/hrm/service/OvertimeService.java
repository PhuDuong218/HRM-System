package com.hrm.service;

import static com.hrm.dto.OvertimeDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimePermissionService.VerifiedActor;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Uses the approved hrm_test migration (DA_HUY and overtime_breaks).
 * All write operations require transaction and audit.
 */
/**
 * Service nghiệp vụ trung tâm quản lý toàn bộ vòng đời đơn tăng ca (OT):
 * đăng ký, chỉnh sửa, duyệt/từ chối, ghi nhận và hiệu chỉnh giờ thực tế, chốt xác nhận tính công/lương, mở lại xác nhận và hủy đơn.
 * @Service đánh dấu bean xử lý nghiệp vụ; mọi thao tác ghi đều chạy trong transaction và ghi đầy đủ audit log.
 */
@Service
public class OvertimeService {
    private final JdbcTemplate db;
    private final OvertimePermissionService perms;
    private final OvertimeDailyLedger ledger;
    private final OvertimeRecognizedMinutes recognition;
    private static final String FIELDS = "o.overtime_id,o.employee_id,o.request_code,o.requested_start,o.requested_end,o.reason,o.status,o.processed_by,o.rejection_reason,o.actual_start,o.actual_end,o.actual_break_minutes,o.confirmed_by";
    private static final RowMapper<OvertimeView> MAPPER = (rs, i) -> new OvertimeView(rs.getLong(1), rs.getLong(2),
            rs.getString(3), rs.getObject(4, LocalDateTime.class), rs.getObject(5, LocalDateTime.class),
            rs.getString(6), rs.getString(7), rs.getObject(8, Long.class), rs.getString(9),
            rs.getObject(10, LocalDateTime.class), rs.getObject(11, LocalDateTime.class), rs.getInt(12),
            rs.getObject(13, Long.class), null, null, null);

    /**
     * Khởi tạo OvertimeService với JdbcTemplate và các service kiểm tra quyền, tính sổ giờ OT theo ngày và tính phút OT được công nhận.
     */
    public OvertimeService(JdbcTemplate db, OvertimePermissionService perms, OvertimeDailyLedger ledger,
            OvertimeRecognizedMinutes recognition) {
        this.recognition = recognition;
        this.db = db;
        this.perms = perms;
        this.ledger = ledger;
    }

    /**
     * Chức năng: Tạo nhanh ngoại lệ 400 BAD_REQUEST khi dữ liệu đầu vào không hợp lệ.
     * Đầu vào: Thông báo lỗi x.
     * Xử lý & Kết quả: Trả về đối tượng ResponseStatusException với mã BAD_REQUEST.
     */
    private static ResponseStatusException bad(String x) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, x);
    }

    /**
     * Chức năng: Tạo nhanh ngoại lệ 409 CONFLICT khi vi phạm trạng thái hoặc ràng buộc nghiệp vụ.
     * Đầu vào: Thông báo lỗi x.
     * Xử lý & Kết quả: Trả về đối tượng ResponseStatusException với mã CONFLICT.
     */
    private static ResponseStatusException conflict(String x) {
        return new ResponseStatusException(HttpStatus.CONFLICT, x);
    }

    /**
     * Chức năng: Kiểm tra điều kiện nghiệp vụ; ném lỗi 409 CONFLICT nếu không đạt.
     * Đầu vào: Biểu thức logic ok và thông báo lỗi err.
     * Xử lý & Kết quả: Gọi conflict(err) và ném ngoại lệ khi ok = false.
     */
    private static void need(boolean ok, String err) {
        if (!ok)
            throw conflict(err);
    }

    /**
     * Chức năng: Tải thông tin tổng quan của một đơn OT theo ID.
     * Đầu vào: Mã đơn OT (id).
     * Xử lý & Kết quả: Truy vấn dbo.overtime_requests bằng MAPPER; ném 404 nếu không tìm thấy, trả về OvertimeView.
     */
    private OvertimeView load(long id) {
        var rows = db.query("SELECT " + FIELDS + " FROM dbo.overtime_requests o WHERE o.overtime_id=?", MAPPER, id);
        if (rows.isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "OT not found");
        return rows.get(0);
    }

    /**
     * Chức năng: Tải đơn OT kèm khóa bi quan trên bản ghi nhân viên sở hữu đơn đó.
     * Đầu vào: Mã đơn OT (id).
     * Xử lý & Kết quả: Khóa dòng nhân viên để tuần tự hóa giao dịch rồi đọc lại dữ liệu OvertimeView mới nhất.
     */
    private OvertimeView locked(long id) {
        OvertimeView v = load(id);
        lockEmployee(v.employeeId());
        return load(id);
    }

    /**
     * Chức năng: Khóa bi quan (UPDLOCK, HOLDLOCK) dòng nhân viên trong dbo.employees để tránh race condition.
     * Đầu vào: Mã nhân viên (employee).
     * Xử lý & Kết quả: Truy vấn khóa dòng; ném lỗi 400 nếu nhân viên không tồn tại.
     */
    private void lockEmployee(long employee) {
        var rows = db.query("SELECT employee_id FROM dbo.employees WITH (UPDLOCK,HOLDLOCK) WHERE employee_id=?",
                (r, i) -> r.getLong(1), employee);
        if (rows.size() != 1)
            throw bad("Unknown employee");
    }


    /**
     * Chức năng: Kiểm tra khoảng thời gian OT có nằm ngoài các kỳ công/lương đã khóa, công bố hoặc chốt hay không.
     * Đầu vào: Thời điểm bắt đầu (start) và kết thúc (end).
     * Xử lý & Kết quả: Kiểm tra tính hợp lệ khoảng giờ và truy vấn payroll_periods/payroll_batches; ném 409 nếu kỳ lương đã khóa.
     */
    private void writable(LocalDateTime start,LocalDateTime end) {
        if(start==null||end==null||!end.isAfter(start)) throw bad("Invalid OT interval");
        Long count=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.payroll_periods p WITH(HOLDLOCK) JOIN dbo.payroll_batches b WITH(HOLDLOCK) ON b.period_id=p.period_id WHERE p.period_start<=? AND p.period_end>=? AND (b.locked_at IS NOT NULL OR b.published_at IS NOT NULL OR b.status='DA_CHOT')",Long.class,end.minusNanos(1).toLocalDate(),start.toLocalDate());
        need(count!=null&&count==0,"Kỳ công/lương đã khóa hoặc công bố; không thể thay đổi OT.");
    }
    /**
     * Chức năng: Kiểm tra cả khung giờ đăng ký lẫn khung giờ thực tế (nếu có) của đơn OT đều thuộc kỳ lương còn mở.
     * Đầu vào: Đối tượng OvertimeView (value).
     * Xử lý & Kết quả: Gọi writable(start, end) cho khung đăng ký và khung thực tế.
     */
    private void writable(OvertimeView value) {
        writable(value.requestedStart(),value.requestedEnd());
        if(value.actualStart()!=null) writable(value.actualStart(),value.actualEnd()==null?value.requestedEnd():value.actualEnd());
    }

    /**
     * Chức năng: Xuất dữ liệu hiện tại của bản ghi OT dưới dạng chuỗi JSON để lưu dấu vết kiểm toán.
     * Đầu vào: Mã đơn OT (id).
     * Xử lý & Kết quả: Truy vấn FOR JSON PATH từ dbo.overtime_requests và trả về chuỗi JSON.
     */
    private String snapshot(long id) {
        return db.queryForObject(
                "SELECT (SELECT * FROM dbo.overtime_requests WHERE overtime_id=? FOR JSON PATH, WITHOUT_ARRAY_WRAPPER)",
                String.class, id);
    }

    /**
     * Chức năng: Ghi nhật ký thay đổi (audit log) cho mọi thao tác cập nhật trên đơn OT.
     * Đầu vào: ID tài khoản thực hiện (actor), mã đơn (id), mã hành động (action), lý do và JSON trước khi sửa (before).
     * Xử lý & Kết quả: Lấy JSON sau khi sửa qua snapshot(id) và chèn bản ghi vào dbo.audit_logs.
     */
    private void audit(long actor, long id, String action, String reason, String before) {
        db.update(
                "INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,before_data_json,after_data_json) VALUES(?,?,'overtime_requests',?,?,?,?)",
                actor, action, Long.toString(id), reason, before, snapshot(id));
    }

    /**
     * Chức năng: Kiểm tra khung giờ OT đăng ký không trùng lịch làm việc, nghỉ phép hoặc đơn OT khác của nhân viên.
     * Đầu vào: Mã nhân viên, thời gian bắt đầu/kết thúc, ID đơn cần bỏ qua (skip) và danh sách giờ nghỉ dự kiến.
     * Xử lý & Kết quả: Ủy quyền cho OvertimePlanningService kiểm tra xung đột lịch.
     */
    private void checkRange(long employee, LocalDateTime start, LocalDateTime end, long skip, List<BreakInput> breaks) {
        new OvertimePlanningService(db).check(employee,start,end,skip,breaks);
    }
    /**
     * Chức năng: Lưu nội dung công việc dự kiến và danh sách khung giờ nghỉ giải lao dự kiến cho đơn OT.
     * Đầu vào: Mã đơn OT (id), dữ liệu đăng ký (body) và mã tài khoản thao tác (actor).
     * Xử lý & Kết quả: Cập nhật work_content, đánh dấu vô hiệu giờ nghỉ cũ và chèn các khoảng nghỉ hợp lệ mới vào overtime_requested_breaks.
     */
    private void savePlanned(long id,Register body,long actor){
        db.update("UPDATE dbo.overtime_requests SET work_content=?,requested_break_status='VERIFIED' WHERE overtime_id=?",body.workContent(),id);
        db.update("UPDATE dbo.overtime_requested_breaks SET is_active=0 WHERE overtime_id=? AND is_active=1",id);
        for(var rest:OvertimePlanningService.validate(body.requestedStart(),body.requestedEnd(),body.breaks()))
            db.update("INSERT dbo.overtime_requested_breaks(overtime_id,break_start,break_end,created_by) VALUES(?,?,?,?)",id,rest.breakStart(),rest.breakEnd(),actor);
    }

    /**
     * Chức năng: Trả về mốc thời gian nhỏ hơn (sớm hơn) giữa hai LocalDateTime.
     */
    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }

    /**
     * Chức năng: Trả về mốc thời gian lớn hơn (muộn hơn) giữa hai LocalDateTime.
     */
    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    /**
     * Chức năng: Kiểm tra thời gian đăng ký OT có nằm trong cửa sổ thời gian nộp đơn và đăng ký trước theo quy định công ty.
     * Đầu vào: Thời điểm bắt đầu (start) và kết thúc (end) theo múi giờ Việt Nam.
     * Xử lý & Kết quả: Đối chiếu qua OvertimePolicy; ném 409 nếu ngoài khung thời gian cho phép.
     */
    private static void registrationWindow(LocalDateTime start,LocalDateTime end) {
        LocalDate now = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        need(OvertimePolicy.withinSubmissionWindow(end.toLocalDate(), now)
                && OvertimePolicy.withinAdvanceWindow(start.toLocalDate(), now), "OT is outside submission window");
    }

    /**
     * Chức năng: Nhân viên tự đăng ký đơn tăng ca mới.
     * Đầu vào: Tài khoản đang đăng nhập (principal) và dữ liệu đăng ký (body); @Transactional đảm bảo toàn vẹn giao dịch trên scheduleTransactionManager.
     * Xử lý & Kết quả: Kiểm tra quyền tự đăng ký, validate chính sách OT, kỳ lương mở, xung đột lịch; chèn đơn vào overtime_requests, lưu giờ nghỉ dự kiến, ghi audit và trả về OvertimeView.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView register(AuthenticatedAccount principal, Register body) {
        VerifiedActor a = perms.requireSelfRegistration(principal);
        OvertimePolicy.validateRequest(body.requestedStart(), body.requestedEnd(), body.reason());
        registrationWindow(body.requestedStart(),body.requestedEnd());
        writable(body.requestedStart(),body.requestedEnd());
        // Khóa nhân viên trước khi kiểm tra trùng lịch để tránh đăng ký hai đơn chồng chéo cùng lúc
        lockEmployee(a.employeeId());
        checkRange(a.employeeId(), body.requestedStart(), body.requestedEnd(), -1,body.breaks());
        String code = "OT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Long id = db.queryForObject(
                "SET NOCOUNT ON; DECLARE @ids TABLE(id bigint); INSERT INTO dbo.overtime_requests(employee_id,request_code,requested_start,requested_end,reason,created_by) OUTPUT INSERTED.overtime_id INTO @ids VALUES(?,?,?,?,?,?); SELECT id FROM @ids;",
                Long.class, a.employeeId(), code, body.requestedStart(), body.requestedEnd(), body.reason().trim(),a.accountId());
        savePlanned(id,body,a.accountId());
        audit(a.accountId(), id, "OT_REGISTER", body.reason(), null);
        return load(id);
    }

    /**
     * Chức năng: Nhân viên chỉnh sửa đơn tăng ca khi đơn vẫn đang chờ duyệt (CHO_DUYET).
     * Đầu vào: Tài khoản đăng nhập (principal), mã đơn (id) và nội dung cập nhật (body); @Transactional quản lý giao dịch DB.
     * Xử lý & Kết quả: Khóa đơn, xác thực quyền chính chủ, kiểm tra kỳ lương và trạng thái CHO_DUYET, kiểm tra trùng lịch mới, cập nhật DB, ghi audit và trả về OvertimeView.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView update(AuthenticatedAccount principal, long id, Register body) {
        OvertimeView v = locked(id);
        VerifiedActor a = perms.requireOwner(principal, v.employeeId());
        writable(v);
        need("CHO_DUYET".equals(v.status()), "Only pending requests are editable");
        OvertimePolicy.validateRequest(body.requestedStart(), body.requestedEnd(), body.reason());
        registrationWindow(body.requestedStart(),body.requestedEnd());
        writable(body.requestedStart(),body.requestedEnd());
        checkRange(v.employeeId(), body.requestedStart(), body.requestedEnd(), id,body.breaks());
        String before = snapshot(id);
        db.update("UPDATE dbo.overtime_requests SET requested_start=?,requested_end=?,reason=? WHERE overtime_id=?",
                body.requestedStart(), body.requestedEnd(), body.reason().trim(), id);
        savePlanned(id,body,a.accountId());
        audit(a.accountId(), id, "OT_EDIT", body.reason(), before);
        return load(id);
    }

    /**
     * Chức năng: Quản lý/HR phê duyệt (DA_DUYET) hoặc từ chối (TU_CHOI) đơn tăng ca đang chờ duyệt.
     * Đầu vào: Tài khoản người duyệt (principal), mã đơn (id), cờ duyệt (approve) và lý do từ chối (reason); @Transactional quản lý giao dịch.
     * Xử lý & Kết quả: Khóa đơn, kiểm tra quyền duyệt và kỳ lương; chặn tự duyệt đơn của chính mình; nếu duyệt thì kiểm tra lại xung đột lịch; cập nhật trạng thái, ghi audit và trả về OvertimeView.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView decide(AuthenticatedAccount principal, long id, boolean approve, String reason) {
        OvertimeView v = locked(id);
        VerifiedActor a = perms.requireApprove(principal, v.employeeId(), v.requestedStart().toLocalDate());
        writable(v);
        need("CHO_DUYET".equals(v.status()), "Only pending requests can be decided");
        if (!approve && (reason == null || reason.isBlank()))
            throw bad("Rejection reason required");
        if (approve)
            checkRange(v.employeeId(), v.requestedStart(), v.requestedEnd(), id,new OvertimePlanningService(db).rests(id));
        // Quy tắc kiểm soát nội bộ: người nộp đơn không được tự phê duyệt đơn OT của chính mình
        if (approve && a.employeeId() != null && a.employeeId() == v.employeeId())
            throw conflict("An OT applicant cannot self-approve");
        String before = snapshot(id);
        db.update(
                "UPDATE dbo.overtime_requests SET status=?,processed_by=?,processed_at=SYSUTCDATETIME(),rejection_reason=? WHERE overtime_id=?",
                approve ? "DA_DUYET" : "TU_CHOI", a.accountId(), approve ? null : reason.trim(), id);
        audit(a.accountId(), id, approve ? "OT_APPROVE" : "OT_REJECT", reason, before);
        return load(id);
    }

    /**
     * Chức năng: Ghi nhận giờ làm tăng ca thực tế lần đầu cho đơn OT đã duyệt.
     * Đầu vào: Tài khoản vận hành/HR (principal), mã đơn (id) và dữ liệu giờ thực tế (body); @Transactional quản lý giao dịch.
     * Xử lý & Kết quả: Gọi recordActualInternal với cờ amendment = false và trả về OvertimeView sau cập nhật.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView recordActual(AuthenticatedAccount principal, long id, Actual body) {
        return recordActualInternal(principal,id,body,false,null);
    }
    /**
     * Chức năng: Hiệu chỉnh lại giờ làm tăng ca thực tế sau khi đã mở lại chu kỳ xác nhận (reopen).
     * Đầu vào: Tài khoản vận hành/HR (principal), mã đơn (id), dữ liệu mới (body) và chuỗi phiên bản lạc quan (expectedVersion); @Transactional quản lý giao dịch.
     * Xử lý & Kết quả: Gọi recordActualInternal với cờ amendment = true và kiểm tra row_version để chống ghi đè đồng thời.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView amendActual(AuthenticatedAccount principal,long id,Actual body,String expectedVersion) {
        return recordActualInternal(principal,id,body,true,expectedVersion);
    }
    /**
     * Chức năng: Xử lý dùng chung cho cả ghi nhận giờ thực tế lần đầu và hiệu chỉnh giờ thực tế.
     * Đầu vào: Tài khoản (principal), mã đơn (id), dữ liệu giờ thực tế (body), cờ hiệu chỉnh (amendment) và row_version kỳ vọng (expectedVersion).
     * Xử lý & Kết quả: Kiểm tra quyền vận hành, khóa lạc quan theo row_version nếu hiệu chỉnh, kiểm tra không ghi giờ tương lai, validate khoảng nghỉ chi tiết, cập nhật overtime_requests và overtime_breaks, ghi audit và trả về OvertimeView.
     */
    private OvertimeView recordActualInternal(AuthenticatedAccount principal,long id,Actual body,boolean amendment,String expectedVersion) {
        OvertimeView v = locked(id);
        VerifiedActor a = perms.requireOperate(principal, v.employeeId(), v.requestedStart().toLocalDate());
        writable(v);
        // Khi hiệu chỉnh giờ thực tế: kiểm tra optimistic lock (row_version) và bắt buộc phải đang có phiên mở lại từ reopenConfirmation
        if(amendment){
            byte[] expected;
            try{expected=Base64.getDecoder().decode(expectedVersion);}catch(Exception ex){throw bad("A valid OT version is required");}
            byte[] current=db.queryForObject("SELECT row_version FROM dbo.overtime_requests WITH(UPDLOCK,HOLDLOCK) WHERE overtime_id=?",byte[].class,id);
            need(Arrays.equals(expected,current),"OT changed; reload before amending");
            need(amendmentOpen(id),"Open a documented correction cycle before amending actual OT");
        }
        need("DA_DUYET".equals(v.status()) && v.confirmedBy() == null, "Only unconfirmed approved OT can be recorded");
        if (body == null || body.actualStart() == null || body.actualEnd() == null || !body.actualEnd().isAfter(body.actualStart()))
            throw bad("Invalid actual interval");
        writable(body.actualStart(),body.actualEnd());
        // Chặn ghi nhận giờ thực tế trong tương lai và chặn ghi nhận đè lần đầu nếu đã có dữ liệu
        need(!body.actualEnd().isAfter(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))),"Không ghi nhận giờ OT thực tế trong tương lai.");
        need(amendment || (!actualRecorded(id)&&!amendmentOpen(id)), "Giờ OT thực tế đã được ghi nhận; không được ghi nhận lại.");
        if(amendment && (body.reason()==null||body.reason().isBlank()||body.reason().length()>1000))throw bad("Amendment reason is required, maximum 1000 characters");
        int breaks = body.actualBreakMinutes() == null ? 0 : body.actualBreakMinutes();
        // Nếu có khai báo từng khoảng nghỉ chi tiết thì sắp xếp, kiểm tra không chồng chéo và tính tổng số phút nghỉ chính xác
        if (body.breaks() != null && !body.breaks().isEmpty()) {
            var intervals = new ArrayList<>(body.breaks());
            intervals.sort(Comparator.comparing(BreakInput::breakStart));
            Duration exactBreaks = Duration.ZERO;
            LocalDateTime lastEnd = null;
            for (BreakInput b : intervals) {
                if (b.breakStart() == null || b.breakEnd() == null || !b.breakEnd().isAfter(b.breakStart())
                        || b.breakStart().isBefore(body.actualStart()) || b.breakEnd().isAfter(body.actualEnd())
                        || (lastEnd != null && b.breakStart().isBefore(lastEnd)))
                    throw bad("Invalid or overlapping detailed OT breaks");
                exactBreaks = exactBreaks.plus(Duration.between(b.breakStart(), b.breakEnd()));
                lastEnd = b.breakEnd();
            }
            long total = exactBreaks.toMinutes();
            if (total > Integer.MAX_VALUE)
                throw bad("Excessive break duration");
            if (body.actualBreakMinutes() != null && body.actualBreakMinutes() != total)
                throw bad("Break minutes mismatch");
            breaks = (int) total;
        }
        long gross = Duration.between(body.actualStart(), body.actualEnd()).toMinutes();
        if (breaks < 0 || breaks > gross)
            throw bad("Invalid break minutes");
        if (v.actualStart() != null && (body.reason() == null || body.reason().isBlank()))
            throw bad("Correction reason required");
        // Không cho sửa giờ thực tế trực tiếp nếu đơn đã phát sinh yêu cầu OT vượt (OT_VUOT)
        Long priorOverflow = db.queryForObject(
                "SELECT COUNT_BIG(*) FROM dbo.overtime_request_details d JOIN dbo.employee_requests r ON r.request_id=d.request_id WHERE d.overtime_id=? AND r.request_type='OT_VUOT'",
                Long.class, id);
        need(priorOverflow != null && priorOverflow == 0,
                "Actual OT with overflow decisions is immutable; administrative correction workflow required");
        String before = snapshot(id);
        db.update(
                "UPDATE dbo.overtime_requests SET actual_start=?,actual_end=?,actual_break_minutes=? WHERE overtime_id=?",
                body.actualStart(), body.actualEnd(), breaks, id);
        // Retire previous detailed intervals without hard-delete, then store a new
        // version.
        db.update("UPDATE dbo.overtime_breaks SET is_active=0 WHERE overtime_id=? AND is_active=1", id);
        if (body.breaks() != null) {
            for (BreakInput b : body.breaks()) {
                db.update("INSERT dbo.overtime_breaks(overtime_id,break_start,break_end,created_by) VALUES(?,?,?,?)",
                        id, b.breakStart(), b.breakEnd(), a.accountId());
            }
        }
        audit(a.accountId(), id, amendment?"OT_ACTUAL_AMEND":"OT_ACTUAL", body.reason(), before);
        return load(id);
    }

    /**
     * Chức năng: Chốt xác nhận đơn OT để đưa vào dữ liệu tính công/lương chính thức.
     * Đầu vào: Tài khoản xác nhận (principal) và mã đơn OT (id); @Transactional quản lý giao dịch.
     * Xử lý & Kết quả: Kiểm tra quyền xác nhận (tách bạch với người duyệt nếu yêu cầu), đảm bảo đã có giờ thực tế và không còn phiên hiệu chỉnh dở, gọi checkedMinutes kiểm tra toàn bộ quy tắc hợp lệ (OT vượt, trùng ca chính, trần 12h/ngày), cập nhật confirmed_by/confirmed_at và ghi audit.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView confirm(AuthenticatedAccount principal, long id) {
        OvertimeView v = locked(id);
        VerifiedActor a = perms.requireConfirm(principal, v.employeeId(), v.requestedStart().toLocalDate(),
                v.processedBy() == null ? 0 : v.processedBy());
        writable(v);
        need("DA_DUYET".equals(v.status()) && v.confirmedBy() == null && v.actualStart() != null
                && v.actualEnd() != null, "OT is not ready for confirmation");
        need(!amendmentOpen(id),"Save the opened OT amendment before confirming");
        checkedMinutes(v);
        String before = snapshot(id);
        db.update("UPDATE dbo.overtime_requests SET confirmed_by=?,confirmed_at=SYSUTCDATETIME() WHERE overtime_id=?",
                a.accountId(), id);
        audit(a.accountId(), id, "OT_CONFIRM", null, before);
        return load(id);
    }

    /**
     * Chức năng: Xem trước số phút OT hợp lệ theo từng ngày trước khi thực hiện chốt xác nhận.
     * Đầu vào: Tài khoản xem (principal) và mã đơn OT (id).
     * Xử lý & Kết quả: Kiểm tra quyền xem và trạng thái đơn đã duyệt có giờ thực tế, gọi checkedMinutes(v) trả về Map ngày -> số phút OT được công nhận.
     */
    public Map<LocalDate,Long> previewConfirmation(AuthenticatedAccount principal,long id){
        var v=load(id);perms.requireView(principal,v.employeeId(),v.requestedStart().toLocalDate());
        need("DA_DUYET".equals(v.status())&&v.actualStart()!=null&&v.actualEnd()!=null,"Cần đơn đã duyệt có giờ thực tế.");
        return checkedMinutes(v);
    }
    /**
     * Chức năng: Kiểm tra toàn diện tính hợp lệ của số phút OT thực tế trước khi chốt xác nhận.
     * Đầu vào: Dữ liệu đơn OT (v).
     * Xử lý & Kết quả: Xác minh các yêu cầu OT vượt (nếu giờ thực tế vượt khung duyệt) đã được xử lý xong; tính phút công nhận qua OvertimeRecognizedMinutes và OvertimeDailyLedger; kiểm tra không trùng chấm công ca thường, không trùng đơn OT đã chốt khác, chấm công ca thường trong ngày đã xác nhận đủ và tổng giờ làm ròng (ca thường + OT) không vượt quá 720 phút (12 giờ)/ngày.
     */
    private Map<LocalDate,Long> checkedMinutes(OvertimeView v){
        long id=v.overtimeId();
        boolean overflow = v.actualStart().isBefore(v.requestedStart()) || v.actualEnd().isAfter(v.requestedEnd());
        // Nếu giờ thực tế vượt khung đăng ký được duyệt thì bắt buộc đơn xin OT_VUOT phải được duyệt/từ chối xong
        if (overflow) {
            Long pending = db.queryForObject(
                    "SELECT COUNT_BIG(*) FROM dbo.overtime_request_details d JOIN dbo.employee_requests r ON r.request_id=d.request_id WHERE d.overtime_id=? AND r.request_type='OT_VUOT' AND r.status='CHO_DUYET'",
                    Long.class, id);
            need(pending != null && pending == 0, "Pending overflow decision before OT confirmation");
            Long resolved = db.queryForObject(
                    "SELECT COUNT_BIG(*) FROM dbo.overtime_request_details d JOIN dbo.employee_requests r ON r.request_id=d.request_id WHERE d.overtime_id=? AND r.request_type='OT_VUOT' AND r.status IN ('DA_DUYET','TU_CHOI')",
                    Long.class, id);
            need(resolved != null && resolved > 0, "Overflow must be reviewed before confirmation");
        }
        var recognized = recognition.recognize(id, v.actualStart(), v.actualEnd(), v.requestedStart(), v.requestedEnd(),
                v.actualBreakMinutes());
        need(recognized.values().stream().mapToLong(Long::longValue).sum() > 0, "No recognized OT minutes");
        // Daily net is calculated from persisted break intervals; no estimation across
        // midnight.
        var byDay = ledger.netMinutes(id, v.actualStart(), v.actualEnd(), v.actualBreakMinutes());
        need(byDay.values().stream().mapToLong(Long::longValue).sum() > 0, "OT net time must be positive");
        // Chặn OT trùng khung giờ với bản ghi chấm công làm việc thông thường đã xác nhận
        Long regularOverlap = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.attendance_records a
                WHERE a.employee_id=? AND a.invalidated_at IS NULL AND a.verification_status='DA_XAC_NHAN'
                  AND a.attendance_result='DI_LAM' AND a.actual_end IS NOT NULL
                  AND a.actual_start<? AND a.actual_end>?
                """, Long.class, v.employeeId(), v.actualEnd(), v.actualStart());
        need(regularOverlap != null && regularOverlap == 0, "OT overlaps confirmed regular attendance");
        // Chặn OT trùng khung giờ với một đơn OT khác đã được chốt của cùng nhân viên
        Long otherOverlap = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.overtime_requests o
                WHERE o.employee_id=? AND o.overtime_id<>? AND o.status='DA_DUYET'
                  AND o.confirmed_by IS NOT NULL AND o.actual_start<? AND o.actual_end>?
                """, Long.class, v.employeeId(), id, v.actualEnd(), v.actualStart());
        need(otherOverlap != null && otherOverlap == 0, "OT overlaps confirmed OT");
        for (var entry : byDay.entrySet()) {
            LocalDate day = entry.getKey();
            LocalDateTime lo = day.atStartOfDay(), hi = day.plusDays(1).atStartOfDay();
            // Đảm bảo mọi ca làm việc theo lịch trong ngày đã được xác nhận chấm công trước khi chốt OT
            Long missing = db.queryForObject(
                    """
                            SELECT COUNT_BIG(*) FROM dbo.work_schedules s
                            WHERE s.cancelled_at IS NULL AND s.employee_id=? AND s.planned_start<? AND s.planned_end>?
                            AND NOT EXISTS(SELECT 1 FROM dbo.attendance_records a
                              WHERE a.schedule_id=s.schedule_id AND a.invalidated_at IS NULL AND a.verification_status='DA_XAC_NHAN')
                            """,
                    Long.class, v.employeeId(), hi, lo);
            need(missing != null && missing == 0, "Regular attendance not fully confirmed: " + day);
            // Only completely same-day attendance is safe to attribute using aggregate
            // breaks.
            Long ambiguousRegular = db.queryForObject("""
                    SELECT COUNT_BIG(*) FROM dbo.attendance_records a
                    WHERE a.employee_id=? AND a.invalidated_at IS NULL AND a.verification_status='DA_XAC_NHAN'
                    AND a.attendance_result='DI_LAM' AND a.actual_end IS NOT NULL
                    AND a.actual_start<? AND a.actual_end>?
                    AND (a.actual_start<? OR a.actual_end>?)
                    """, Long.class, v.employeeId(), hi, lo, lo, hi);
            need(ambiguousRegular != null && ambiguousRegular == 0,
                    "Cross-day regular attendance needs separately verified day allocation");
            Long regular = db.queryForObject("""
                    SELECT COALESCE(SUM(DATEDIFF_BIG(MINUTE,a.actual_start,a.actual_end)-a.actual_break_minutes),0)
                    FROM dbo.attendance_records a
                    WHERE a.employee_id=? AND a.invalidated_at IS NULL AND a.verification_status='DA_XAC_NHAN'
                    AND a.attendance_result='DI_LAM' AND a.actual_end IS NOT NULL
                    AND a.actual_start>=? AND a.actual_end<=?
                    """, Long.class, v.employeeId(), lo, hi);
            var others = db.query("""
                    SELECT o.overtime_id,o.actual_start,o.actual_end,o.actual_break_minutes
                    FROM dbo.overtime_requests o
                    WHERE o.employee_id=? AND o.overtime_id<>? AND o.status='DA_DUYET'
                    AND o.confirmed_by IS NOT NULL AND o.confirmed_at IS NOT NULL
                    AND o.actual_start<? AND o.actual_end>?
                    """, (rs, i) -> new Object[] { rs.getLong(1), rs.getObject(2, LocalDateTime.class),
                    rs.getObject(3, LocalDateTime.class), rs.getInt(4) }, v.employeeId(), id, hi, lo);
            long otherMinutes = 0;
            for (var other : others)
                otherMinutes += ledger.netMinutes((Long) other[0],
                        (LocalDateTime) other[1], (LocalDateTime) other[2], (Integer) other[3]).getOrDefault(day, 0L);
            // Kiểm tra trần thời gian làm việc ròng trong ngày (ca thường + các OT khác + OT hiện tại <= 720 phút = 12 giờ)
            need((regular == null ? 0 : regular) + otherMinutes + entry.getValue() <= 720,
                    "Daily 12-hour net limit exceeded: " + day);
        }
        return recognized;
    }

    /**
     * Re-open an OT confirmation for a documented correction. An OT that has
     * contributed to a locked payroll period must never be silently reopened.
     * The existing actual interval and break history are preserved; HR can
     * subsequently call recordActual(...) and confirm(...) again.
     */
    /**
     * Chức năng: Mở lại trạng thái chưa chốt cho một đơn OT đã xác nhận để HR thực hiện hiệu chỉnh có lý do.
     * Đầu vào: Tài khoản vận hành (principal), mã đơn (id) và lý do mở lại (reason); @Transactional quản lý giao dịch.
     * Xử lý & Kết quả: Kiểm tra lý do hợp lệ, khóa đơn, kiểm tra kỳ lương chưa chốt (DA_CHOT) và đơn không có yêu cầu OT_VUOT, xóa confirmed_by/confirmed_at, ghi audit OT_REOPEN_CONFIRMATION và trả về OvertimeView.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView reopenConfirmation(AuthenticatedAccount principal, long id, String reason) {
        if (reason == null || reason.isBlank())
            throw bad("Reopen reason required");
        if (reason.trim().length() > 1000)
            throw bad("Reopen reason too long");
        OvertimeView current = locked(id);
        VerifiedActor actor = perms.requireOperate(principal, current.employeeId(),
                current.requestedStart().toLocalDate());
        writable(current);
        need("DA_DUYET".equals(current.status()) && current.confirmedBy() != null
                && current.actualStart() != null && current.actualEnd() != null,
                "Only confirmed approved OT can be reopened");
        // Payroll batches are authoritative about finality, not only the date.
        // Lock range touches every calendar day intersecting actual OT.
        Long lockedBatches = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.payroll_batches b WITH (UPDLOCK,HOLDLOCK)
                JOIN dbo.payroll_periods p ON p.period_id=b.period_id
                WHERE b.status='DA_CHOT' AND p.period_start < ? AND p.period_end > ?
                """, Long.class, current.actualEnd().toLocalDate().plusDays(1),
                current.actualStart().toLocalDate());
        need(lockedBatches != null && lockedBatches == 0,
                "Cannot reopen confirmed OT in a locked payroll period");
        Long reviewed = db.queryForObject(
                "SELECT COUNT_BIG(*) FROM dbo.overtime_request_details d JOIN dbo.employee_requests r ON r.request_id=d.request_id WHERE d.overtime_id=? AND r.request_type='OT_VUOT'",
                Long.class, id);
        need(reviewed != null && reviewed == 0,
                "Cannot reopen confirmed OT with overflow requests without a separate amendment process");
        String before = snapshot(id);
        int changed = db.update("""
                UPDATE dbo.overtime_requests
                SET confirmed_by=NULL,confirmed_at=NULL
                WHERE overtime_id=? AND status='DA_DUYET' AND confirmed_by IS NOT NULL
                """, id);
        need(changed == 1, "Concurrent OT confirmation change");
        audit(actor.accountId(), id, "OT_REOPEN_CONFIRMATION", reason.trim(), before);
        return load(id);
    }

    /**
     * Chức năng: Lấy chi tiết một đơn OT kèm danh sách các khoảng giờ nghỉ thực tế đang hiệu lực.
     * Đầu vào: Tài khoản đăng nhập (principal) và mã đơn OT (id).
     * Xử lý & Kết quả: Tải đơn OT, kiểm tra quyền xem qua perms.requireView, truy vấn overtime_breaks và trả về OvertimeDetail.
     */
    public OvertimeDetail get(AuthenticatedAccount principal, long id) {
        OvertimeView v = load(id);
        perms.requireView(principal, v.employeeId(), v.requestedStart().toLocalDate());
        List<BreakView> rests = db.query(
                "SELECT break_id,break_start,break_end FROM dbo.overtime_breaks WHERE overtime_id=? AND is_active=1 ORDER BY break_start",
                (rs, row) -> new BreakView(rs.getLong(1), rs.getObject(2, LocalDateTime.class),
                        rs.getObject(3, LocalDateTime.class)),
                id);
        return new OvertimeDetail(v, rests, List.of());
    }

    /**
     * Chức năng: Lọc và phân trang danh sách đơn OT theo vai trò người dùng.
     * Đầu vào: Tài khoản đăng nhập (principal), bộ lọc trạng thái (status), khoảng ngày (from, to), trang (page) và kích thước trang (size).
     * Xử lý & Kết quả: Kiểm tra vai trò hợp lệ; phân quyền dữ liệu (ADMIN xem tất cả, HR xem đơn của mình hoặc nhân viên thuộc phạm vi quản lý, EMPLOYEE chỉ xem của mình); truy vấn SQL phân trang và trả về danh sách OvertimeView.
     */
    public List<OvertimeView> list(AuthenticatedAccount principal, String status, LocalDate from, LocalDate to,
            int page, int size) {
        var actor = perms.active(principal);
        // Chỉ cho phép các vai trò ADMIN, HR và EMPLOYEE đọc danh sách OT
        if (!("ADMIN".equals(actor.roleCode()) || "HR".equals(actor.roleCode()) || "EMPLOYEE".equals(actor.roleCode())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "OT read denied");
        if (page < 0 || size < 1 || size > 200)
            throw bad("Invalid pagination");
        StringBuilder q = new StringBuilder("SELECT " + FIELDS + " FROM dbo.overtime_requests o WHERE 1=1");
        List<Object> p = new ArrayList<>();
        // Giới hạn phạm vi truy vấn dữ liệu theo vai trò (ADMIN: toàn bộ, HR: đơn cá nhân + phạm vi quản lý, EMPLOYEE: chỉ đơn cá nhân)
        if (!"ADMIN".equals(actor.roleCode())) {
            if ("HR".equals(actor.roleCode())) {
                q.append(" AND (o.employee_id=? OR ").append(
                        OvertimePermissionService.hrScopeExistsSql("o.employee_id", "CONVERT(date,o.requested_start)"))
                        .append(")");
                p.add(actor.employeeId());
                p.add(actor.accountId());
            } else {
                q.append(" AND o.employee_id=?");
                p.add(actor.employeeId());
            }
        }
        if (status != null && !status.isBlank()) {
            q.append(" AND o.status=?");
            p.add(status);
        }
        if (from != null) {
            q.append(" AND o.requested_start>=?");
            p.add(from.atStartOfDay());
        }
        if (to != null) {
            q.append(" AND o.requested_start<?");
            p.add(to.plusDays(1).atStartOfDay());
        }
        q.append(" ORDER BY o.submitted_at DESC,o.overtime_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY");
        p.add(page * size);
        p.add(size);
        return db.query(q.toString(), MAPPER, p.toArray());
    }

    /**
     * Chức năng: Hủy trực tiếp đơn OT đang ở trạng thái chờ duyệt (CHO_DUYET).
     * Đầu vào: Tài khoản chính chủ (principal), mã đơn (id) và lý do hủy (reason); @Transactional quản lý giao dịch.
     * Xử lý & Kết quả: Từ chối nếu đơn đã duyệt (phải đi qua quy trình xin hủy 2 bước) hoặc đã có giờ thực tế; cập nhật trạng thái sang DA_HUY, ghi audit và trả về OvertimeView.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView cancel(AuthenticatedAccount principal, long id, String reason) {
        if (reason == null || reason.isBlank())
            throw bad("Cancellation reason required");
        OvertimeView v = locked(id);
        // Chỉ cho phép hủy trực tiếp khi đơn đang CHO_DUYET; đơn DA_DUYET phải gửi yêu cầu HUY_OT qua workflow
        if ("CHO_DUYET".equals(v.status())) {
            perms.requireOwner(principal, v.employeeId());
            writable(v);
        } else if ("DA_DUYET".equals(v.status())) {
            throw conflict("Approved OT requires a separate employee cancellation request");
        } else {
            throw conflict("Only pending or approved requests can be cancelled");
        }
        need(v.actualStart() == null && v.actualEnd() == null && v.confirmedBy() == null,
                "Cannot cancel OT with actual work or confirmation");
        String before = snapshot(id);
        int count = db.update(
                "UPDATE dbo.overtime_requests SET status='DA_HUY' WHERE overtime_id=? AND status=? AND actual_start IS NULL AND actual_end IS NULL AND confirmed_by IS NULL",
                id, v.status());
        need(count == 1, "OT cancellation conflict");
        audit(perms.active(principal).accountId(), id, "OT_CANCEL", reason.trim(), before);
        return load(id);
    }

    /**
     * Record a review of actual minutes outside the approved window. This is
     * deliberately NOT a supplemental approval and does not change payable OT.
     * The audit event is the durable review record; no new OT table is needed.
     */
    /**
     * Chức năng: Ghi nhận kết quả rà soát đối với phần giờ thực tế vượt ngoài khung đã duyệt (không làm thay đổi giờ công trả lương).
     * Đầu vào: Tài khoản có quyền rà soát vượt giờ (principal), mã đơn (id) và ghi chú (note); @Transactional quản lý giao dịch.
     * Xử lý & Kết quả: Xác nhận đơn đã duyệt có giờ thực tế vượt khung ban đầu, ghi sự kiện kiểm toán OT_OVERFLOW_REVIEW và trả về OvertimeView.
     */
    @Transactional("scheduleTransactionManager")
    public OvertimeView resolveOverflow(AuthenticatedAccount principal, long id, String note) {
        if (note == null || note.isBlank())
            throw bad("Overflow review note required");
        OvertimeView v = locked(id);
        VerifiedActor actor = perms.requireOverflowReview(principal, v.employeeId(),
                v.requestedStart().toLocalDate());
        writable(v);
        need("DA_DUYET".equals(v.status()) && v.actualStart() != null && v.actualEnd() != null,
                "No approved request with actual time to review");
        boolean exceeds = v.actualStart().isBefore(v.requestedStart())
                || v.actualEnd().isAfter(v.requestedEnd());
        need(exceeds, "Actual OT has no interval outside approved hours");
        audit(actor.accountId(), id, "OT_OVERFLOW_REVIEW", note.trim(), snapshot(id));
        return load(id);
    }
    /**
     * Chức năng: Kiểm tra đơn OT đã từng được ghi nhận giờ thực tế hay chưa dựa trên nhật ký kiểm toán.
     * Đầu vào: Mã đơn OT (id).
     * Xử lý & Kết quả: Đếm log OT_ACTUAL hoặc OT_ACTUAL_AMEND trong audit_logs và trả về true nếu đã ghi nhận.
     */
    public boolean actualRecorded(long id) {
        Long count = db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.audit_logs WHERE target_table='overtime_requests' AND target_record_key=? AND action IN ('OT_ACTUAL','OT_ACTUAL_AMEND')", Long.class, Long.toString(id));
        return count == null || count > 0;
    }
    /**
     * Chức năng: Kiểm tra đơn OT có đang ở trong trạng thái mở lại để hiệu chỉnh giờ thực tế hay không.
     * Đầu vào: Mã đơn OT (id).
     * Xử lý & Kết quả: Lấy hành động OT gần nhất trong audit_logs; trả về true nếu hành động gần nhất là OT_REOPEN_CONFIRMATION.
     */
    public boolean amendmentOpen(long id) {
        var rows=db.query("SELECT TOP(1) action FROM dbo.audit_logs WHERE target_table='overtime_requests' AND target_record_key=? AND action IN ('OT_REOPEN_CONFIRMATION','OT_ACTUAL','OT_ACTUAL_AMEND','OT_CONFIRM') ORDER BY occurred_at DESC,audit_id DESC",(rs,n)->rs.getString(1),Long.toString(id));
        return !rows.isEmpty()&&"OT_REOPEN_CONFIRMATION".equals(rows.get(0));
    }
}