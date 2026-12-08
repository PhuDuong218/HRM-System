package com.hrm.service;

import com.hrm.dto.AttendanceDTOs.AttendanceCorrection;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hrm.dto.AttendanceDTOs.AttendanceInput;
import com.hrm.dto.AttendanceDTOs.AttendanceView;

/**
 * Service nghiệp vụ cốt lõi xử lý quy trình chấm công: tra cứu, ghi nhận công thủ công (vắng/bổ sung qua đơn),
 * điều chỉnh bản ghi chưa duyệt, xác nhận và hủy xác nhận công kèm ghi nhật ký kiểm toán.
 * Annotation {@code @Service} đăng ký bean tầng dịch vụ; sử dụng {@code JdbcTemplate} thao tác SQL Server và kiểm tra quyền qua {@code AttendancePermissionService}.
 */
@Service
public class AttendanceService {

        @org.springframework.beans.factory.annotation.Autowired(required=false) private AttendanceNotifications notifications;
        private final JdbcTemplate db;
        private final AttendancePermissionService permissionService;

        /**
         * Khởi tạo {@code AttendanceService} với {@code JdbcTemplate} và dịch vụ kiểm tra quyền chấm công.
         */
        public AttendanceService(JdbcTemplate db, AttendancePermissionService permissionService) {
                this.db = db;
                this.permissionService = java.util.Objects.requireNonNull(permissionService, "permissionService");
        }

        // Chuyển dữ liệu SQL Server sang AttendanceView
        private static final RowMapper<AttendanceView> MAPPER = (rs, rowNum) -> new AttendanceView(
                        rs.getLong("attendance_id"),
                        rs.getLong("employee_id"),
                        rs.getObject("schedule_id", Long.class),
                        rs.getDate("work_date").toLocalDate(),
                        toDateTime(rs.getTimestamp("actual_start")),
                        toDateTime(rs.getTimestamp("actual_end")),
                        rs.getInt("actual_break_minutes"),
                        rs.getString("attendance_result"),
                        rs.getString("verification_status"),
                        rs.getObject("confirmed_by", Long.class),
                        toDateTime(rs.getTimestamp("confirmed_at")),
                        rs.getString("correction_reason"));

        /**
         * Chức năng: Chuyển đổi {@link Timestamp} từ cơ sở dữ liệu sang {@link LocalDateTime}.
         * Đầu vào: {@code value} - giá trị thời gian đọc từ SQL Server.
         * Xử lý & Kết quả: Trả về {@code null} nếu chưa có dữ liệu, ngược lại trả về {@code LocalDateTime}.
         */
        private static LocalDateTime toDateTime(Timestamp value) {
                return value == null ? null : value.toLocalDateTime();
        }

        /**
         * Chức năng: Lấy thông tin chi tiết một bản ghi chấm công còn hiệu lực theo mã định danh.
         * Đầu vào: {@code attendanceId} - mã bản ghi chấm công cần tra cứu.
         * Xử lý & Kết quả: Truy vấn bảng {@code dbo.attendance_records} (loại trừ bản ghi đã vô hiệu hóa) và ánh xạ sang {@link AttendanceView};
         * ném lỗi 404 NOT_FOUND nếu không tồn tại.
         */
        // Lấy một bản ghi chấm công theo ID
        public AttendanceView get(long attendanceId) {

                return db.query(
                                """
                                                SELECT *
                                                FROM dbo.attendance_records
                                                WHERE attendance_id = ? AND invalidated_at IS NULL
                                                """,
                                MAPPER,
                                attendanceId).stream().findFirst().orElseThrow(
                                                () -> new ResponseStatusException(
                                                                HttpStatus.NOT_FOUND,
                                                                "Không tìm thấy bản ghi chấm công"));
        }

        /**
         * Chức năng: Kiểm tra tính hợp lệ của dữ liệu chấm công đầu vào trước khi lưu hoặc cập nhật.
         * Đầu vào: {@code input} - dữ liệu gồm nhân viên, lịch làm việc, ngày công, giờ vào/ra, phút nghỉ và kết quả công.
         * Xử lý & Kết quả: Kiểm tra kết quả công chỉ là {@code DI_LAM} hoặc {@code VANG}, ràng buộc giờ vào/ra và số phút nghỉ hợp lý;
         * ném 400 BAD_REQUEST nếu vi phạm quy tắc nghiệp vụ.
         */
        // Kiểm tra dữ liệu đầu vào
        private void validate(AttendanceInput input) {

                // Ràng buộc các trường định danh bắt buộc (nhân viên, lịch làm việc, ngày công)
                if (input == null
                                || input.employeeId() == null
                                || input.employeeId() <= 0
                                || input.scheduleId() == null
                                || input.scheduleId() <= 0
                                || input.workDate() == null) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Phải chọn nhân viên, lịch làm việc và ngày công");
                }

                if (input.actualBreakMinutes() < 0) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Thời gian nghỉ không được âm");
                }

                String result = input.attendanceResult();

                // Kết quả công chỉ được phép là DI_LAM hoặc VANG
                if (!"DI_LAM".equals(result)
                                && !"VANG".equals(result)) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Kết quả công chỉ được là DI_LAM hoặc VANG");
                }

                LocalDateTime start = input.actualStart();
                LocalDateTime end = input.actualEnd();

                // Nhân viên vắng mặt không có giờ vào/ra
                if ("VANG".equals(result)) {

                        if (start != null
                                        || end != null
                                        || input.actualBreakMinutes() != 0) {

                                throw new ResponseStatusException(
                                                HttpStatus.BAD_REQUEST,
                                                "Công vắng mặt không được có giờ vào, giờ ra hoặc phút nghỉ");
                        }

                        return;
                }

                // Nhân viên đi làm phải có giờ vào
                if (start == null) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Chấm công đi làm phải có giờ bắt đầu");
                }

                // Có thể chưa check-out, tức actualEnd = null
                if (end != null) {

                        if (!end.isAfter(start)) {
                                throw new ResponseStatusException(
                                                HttpStatus.BAD_REQUEST,
                                                "Giờ ra phải sau giờ vào");
                        }

                        long duration = Duration.between(
                                        start, end).toMinutes();

                        if (input.actualBreakMinutes() > duration) {
                                throw new ResponseStatusException(
                                                HttpStatus.BAD_REQUEST,
                                                "Phút nghỉ vượt quá thời gian làm việc");
                        }

                } else if (input.actualBreakMinutes() != 0) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Chưa có giờ ra thì phút nghỉ phải bằng 0");
                }
        }

        /**
         * Chức năng: Kiểm tra lịch làm việc hợp lệ và khóa dòng dữ liệu trong suốt transaction để tránh ghi trùng đồng thời.
         * Đầu vào: {@code input} - thông tin chứa {@code scheduleId}, {@code employeeId} và {@code workDate}.
         * Xử lý & Kết quả: Truy vấn {@code dbo.work_schedules} với {@code UPDLOCK, HOLDLOCK}, xác minh lịch tồn tại, chưa hủy và khớp ngày công.
         */
        // Kiểm tra và khóa lịch làm việc trong transaction
        private void validateAndLockSchedule(
                        AttendanceInput input) {

                /*
                 * UPDLOCK + HOLDLOCK:
                 * Ngăn hai yêu cầu đồng thời cùng tạo công
                 * cho một lịch làm việc.
                 *
                 * Phải thực hiện trong JDBC transaction.
                 */
                List<LocalDate> scheduleDates = db.query(
                                """
                                                SELECT work_date
                                                FROM dbo.work_schedules WITH (UPDLOCK, HOLDLOCK)
                                                WHERE schedule_id = ?
                                                  AND employee_id = ?
                                                  AND cancelled_at IS NULL
                                                """,
                                (rs, rowNum) -> rs.getDate("work_date").toLocalDate(),
                                input.scheduleId(),
                                input.employeeId());

                // Báo lỗi 404 nếu lịch không tồn tại, đã bị hủy hoặc không thuộc nhân viên này
                if (scheduleDates.isEmpty()) {
                        throw new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Lịch làm việc không tồn tại hoặc không thuộc nhân viên");
                }

                LocalDate scheduleDate = scheduleDates.get(0);

                // Ngăn chấm công sai ngày so với ngày dự kiến trên lịch làm việc
                if (!scheduleDate.equals(input.workDate())) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Ngày chấm công không khớp ngày của lịch làm việc");
                }
        }

        /**
         * Chức năng: Đảm bảo một lịch làm việc chưa có bản ghi chấm công nào còn hiệu lực.
         * Đầu vào: {@code scheduleId} - mã lịch làm việc cần kiểm tra.
         * Xử lý & Kết quả: Đếm bản ghi trong {@code dbo.attendance_records} chưa vô hiệu hóa; ném 409 CONFLICT nếu đã tồn tại công.
         */
        // Ngăn một lịch có nhiều bản ghi chấm công
        private void assertNoDuplicate(long scheduleId) {

                Integer count = db.queryForObject(
                                """
                                                SELECT COUNT(1)
                                                FROM dbo.attendance_records
                                                WHERE schedule_id = ? AND invalidated_at IS NULL
                                                """,
                                Integer.class,
                                scheduleId);

                if (count != null && count > 0) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "Lịch làm việc này đã có bản ghi chấm công");
                }
        }

        /**
         * Chức năng: Cho phép HR hoặc Quản lý ghi nhận công vắng ({@code VANG}) thủ công khi đã quá thời hạn giải trình của nhân viên.
         * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")} bọc toàn bộ bước khóa lịch và ghi DB trong một giao dịch;
         * nhận {@code input} và {@code actorAccountId}.
         * Xử lý & Kết quả: Kiểm tra quyền {@code MANAGE}, khóa lịch, xác minh hết hạn giải trình, không có đơn portal đang mở và kỳ lương chưa chốt trước khi gọi {@code insertManual}.
         */
        // HR / Quản lý nhập công thủ công
        @Transactional("scheduleTransactionManager")
        public AttendanceView createManual(
                        AttendanceInput input, long actorAccountId) {

                validate(input);
                // Bắt buộc nhập lý do khi ghi nhận vắng thủ công
                if(input.correctionReason()==null||input.correctionReason().isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Phải nhập lý do ghi nhận vắng.");
                // Chặn nhập trực tiếp công DI_LAM; bổ sung giờ công phải thông qua đơn yêu cầu của nhân viên
                if (!"VANG".equals(input.attendanceResult()))
                        throw new ResponseStatusException(HttpStatus.CONFLICT,"Chỉ bổ sung giờ công qua yêu cầu của người lao động đã được tiếp nhận và phê duyệt.");
                permissionService.requireAttendanceAccess(actorAccountId,input.employeeId(),input.workDate(),AttendancePermissionService.MANAGE);
                validateAndLockSchedule(input);
                java.time.LocalDateTime end=db.queryForObject("SELECT planned_end FROM dbo.work_schedules WHERE schedule_id=?",java.time.LocalDateTime.class,input.scheduleId());
                java.time.LocalDateTime now=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
                // Chỉ được phép ghi nhận vắng sau khi đã qua thời hạn giải trình theo giờ Việt Nam
                if(end==null||!now.isAfter(end.toLocalDate().plusDays(requestDays).atTime(23,59,59)))
                        throw new ResponseStatusException(HttpStatus.CONFLICT,"Chưa hết hạn giải trình; không được ghi nhận vắng.");
                // Không được ghi nhận vắng nếu ca làm đang có đơn giải trình/bổ sung chờ hoặc đang xử lý
                Long open=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.attendance_portal_requests WITH(UPDLOCK,HOLDLOCK) WHERE schedule_id=? AND status IN ('CHO_XU_LY','DANG_XU_LY')",Long.class,input.scheduleId());
                if(open==null||open>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Lịch đang có yêu cầu cần xử lý.");
                // Chặn thao tác nếu ngày công thuộc kỳ lương đã khóa, đã công bố hoặc đã chốt
                Long closed=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.payroll_periods p WITH(HOLDLOCK) JOIN dbo.payroll_batches b WITH(HOLDLOCK) ON b.period_id=p.period_id WHERE p.period_start<=? AND p.period_end>=? AND (b.locked_at IS NOT NULL OR b.published_at IS NOT NULL OR b.status='DA_CHOT')",Long.class,input.workDate(),input.workDate());
                if(closed==null||closed>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Kỳ đã khóa.");
                return insertManual(input,actorAccountId);
        }

        // Số ngày cho phép người lao động gửi đơn giải trình/bổ sung công sau khi kết thúc ca (cấu hình từ properties, mặc định 7 ngày)
        @org.springframework.beans.factory.annotation.Value("${hrm.attendance.checkout-request-days:7}")
        private int requestDays=7;

        /**
         * Chức năng: Tạo bản ghi chấm công bổ sung từ đơn yêu cầu ({@code MISSING_ATTENDANCE}) của nhân viên đã được tiếp nhận.
         * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}; nhận {@code input}, {@code actorAccountId} và {@code requestId}.
         * Xử lý & Kết quả: Xác minh đơn hợp lệ, đang ở trạng thái {@code DANG_XU_LY}, đúng người tiếp nhận và không tự duyệt đơn mình gửi, rồi gọi {@code insertManual}.
         */
        @Transactional("scheduleTransactionManager")
        AttendanceView createApprovedRequest(AttendanceInput input,long actorAccountId,long requestId){
                validate(input);
                // Đảm bảo tồn tại đúng 1 đơn MISSING_ATTENDANCE đang xử lý do actorAccountId tiếp nhận và không phải tự gửi tự duyệt
                Long valid=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.attendance_portal_requests WITH(UPDLOCK,HOLDLOCK) WHERE request_id=? AND schedule_id=? AND request_type='MISSING_ATTENDANCE' AND status='DANG_XU_LY' AND received_by=? AND submitted_by<>?",Long.class,requestId,input.scheduleId(),actorAccountId,actorAccountId);
                if(valid==null||valid!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Không có yêu cầu hợp lệ đang xử lý.");
                return insertManual(input,actorAccountId);
        }

        /**
         * Chức năng: Thực hiện quy trình nội bộ tạo mới bản ghi chấm công ở trạng thái {@code CHUA_XAC_NHAN}.
         * Đầu vào: {@code input} - dữ liệu chấm công; {@code actorAccountId} - tài khoản thực hiện.
         * Xử lý & Kết quả: Kiểm tra quyền {@code MANAGE}, khóa lịch, chống trùng, chèn vào {@code dbo.attendance_records},
         * ghi audit {@code ATTENDANCE_CREATE} và trả về {@link AttendanceView} vừa tạo.
         */
        private AttendanceView insertManual(AttendanceInput input,long actorAccountId){
                validate(input);

                // Actor ID must be supplied by trusted internal/authenticated code.
                permissionService.requireAttendanceAccess(actorAccountId, input.employeeId(),
                                input.workDate(), AttendancePermissionService.MANAGE);

                // 2. Khóa và kiểm tra lịch
                validateAndLockSchedule(input);

                // 3. Kiểm tra đã có công chưa
                assertNoDuplicate(input.scheduleId());

                // 4. Tạo bản ghi chưa xác nhận
                Long attendanceId = db.queryForObject(
                                """
                                                INSERT INTO dbo.attendance_records
                                                (
                                                    employee_id,
                                                    schedule_id,
                                                    work_date,
                                                    actual_start,
                                                    actual_end,
                                                    actual_break_minutes,
                                                    attendance_result,
                                                    verification_status,
                                                    correction_reason,
                                                    created_by
                                                )
                                                OUTPUT INSERTED.attendance_id
                                                VALUES
                                                (
                                                    ?, ?, ?, ?, ?, ?, ?,
                                                    'CHUA_XAC_NHAN', ?, ?
                                                )
                                                """,
                                Long.class,
                                input.employeeId(),
                                input.scheduleId(),
                                input.workDate(),
                                input.actualStart() == null
                                                ? null
                                                : Timestamp.valueOf(input.actualStart()),
                                input.actualEnd() == null
                                                ? null
                                                : Timestamp.valueOf(input.actualEnd()),
                                input.actualBreakMinutes(),
                                input.attendanceResult(),
                                input.correctionReason(),
                                actorAccountId);

                // 5. Trả kết quả vừa tạo
                if (attendanceId == null) {
                        throw new IllegalStateException(
                                        "Không nhận được ID bản ghi chấm công");
                }

                writeAudit(actorAccountId, attendanceId, "ATTENDANCE_CREATE",
                                "Nhap cong thu cong", null, attendanceSnapshot(attendanceId));
                return get(attendanceId);
        }

        /**
         * Chức năng: Lấy bản ghi chấm công kèm khóa cập nhật ({@code UPDLOCK, HOLDLOCK}) để ngăn tranh chấp dữ liệu khi sửa/duyệt.
         * Đầu vào: {@code attendanceId} - mã bản ghi chấm công.
         * Xử lý & Kết quả: Trả về {@link AttendanceView} còn hiệu lực hoặc ném 404 NOT_FOUND nếu không tìm thấy.
         */
        // Lấy bản ghi và khóa trong suốt transaction
        private AttendanceView getForUpdate(long attendanceId) {

                return db.query(
                                """
                                                SELECT *
                                                FROM dbo.attendance_records
                                                     WITH (UPDLOCK, HOLDLOCK)
                                                WHERE attendance_id = ? AND invalidated_at IS NULL
                                                """,
                                MAPPER,
                                attendanceId).stream().findFirst().orElseThrow(
                                                () -> new ResponseStatusException(
                                                                HttpStatus.NOT_FOUND,
                                                                "Không tìm thấy bản ghi chấm công"));
        }

        /**
         * Chức năng: Xác thực tài khoản thực hiện thao tác có tồn tại trong hệ thống.
         * Đầu vào: {@code actorAccountId} - mã tài khoản thực hiện.
         * Xử lý & Kết quả: Kiểm tra ID dương và đếm trong bảng {@code dbo.accounts}; ném 400 hoặc 404 nếu không hợp lệ.
         */
        // Kiểm tra tài khoản thực hiện có tồn tại
        // CHƯA thay thế được kiểm tra quyền HR/Quản lý
        private void validateActor(long actorAccountId) {

                if (actorAccountId <= 0) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Tài khoản thực hiện không hợp lệ");
                }

                Integer count = db.queryForObject(
                                """
                                                SELECT COUNT(*)
                                                FROM dbo.accounts
                                                WHERE account_id = ?
                                                """,
                                Integer.class,
                                actorAccountId);

                if (count == null || count == 0) {
                        throw new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Không tìm thấy tài khoản thực hiện");
                }
        }

        /**
         * Chức năng: Tạo ảnh chụp dữ liệu bản ghi chấm công dạng JSON từ SQL Server phục vụ lưu lịch sử trước/sau.
         * Đầu vào: {@code attendanceId} - mã bản ghi chấm công.
         * Xử lý & Kết quả: Truy vấn bằng {@code FOR JSON PATH, INCLUDE_NULL_VALUES, WITHOUT_ARRAY_WRAPPER} và trả về chuỗi JSON.
         */
        // Lấy ảnh chụp bản ghi ở dạng JSON từ SQL Server
        private String attendanceSnapshot(long attendanceId) {

                return db.queryForObject(
                                """
                                                SELECT (
                                                    SELECT
                                                        attendance_id,
                                                        employee_id,
                                                        schedule_id,
                                                        work_date,
                                                        actual_start,
                                                        actual_end,
                                                        actual_break_minutes,
                                                        attendance_result,
                                                        verification_status,
                                                        confirmed_by,
                                                        confirmed_at,
                                                        correction_reason
                                                    FROM dbo.attendance_records
                                                    WHERE attendance_id = ? AND invalidated_at IS NULL
                                                    FOR JSON PATH,
                                                        INCLUDE_NULL_VALUES,
                                                        WITHOUT_ARRAY_WRAPPER
                                                )
                                                """,
                                String.class,
                                attendanceId);
        }

        /**
         * Chức năng: Ghi nhật ký kiểm toán ({@code dbo.audit_logs}) cho thao tác chấm công và gửi thông báo nếu có.
         * Đầu vào: {@code actorAccountId}, {@code attendanceId}, {@code action} (mã hành động), {@code reason}, {@code beforeJson}, {@code afterJson}.
         * Xử lý & Kết quả: Chèn log vào {@code dbo.audit_logs} theo thời gian UTC và kích hoạt {@code notifications.publishRecord} nếu bean tồn tại.
         */
        // Ghi lịch sử trước/sau trong cùng transaction
        private void writeAudit(
                        long actorAccountId,
                        long attendanceId,
                        String action,
                        String reason,
                        String beforeJson,
                        String afterJson) {

                db.update(
                                """
                                                INSERT INTO dbo.audit_logs
                                                (
                                                    actor_account_id,
                                                    occurred_at,
                                                    action,
                                                    target_table,
                                                    target_record_key,
                                                    reason,
                                                    before_data_json,
                                                    after_data_json
                                                )
                                                VALUES (?, SYSUTCDATETIME(), ?, 'attendance_records', ?, ?, ?, ?)
                                                """,
                                actorAccountId,
                                action,
                                String.valueOf(attendanceId),
                                reason,
                                beforeJson,
                                afterJson);
                if(notifications!=null)notifications.publishRecord(attendanceId,action,actorAccountId);
        }

        /**
         * Chức năng: Điều chỉnh thông tin bản ghi chấm công đang ở trạng thái {@code CHUA_XAC_NHAN} (ví dụ: phút nghỉ, lý do điều chỉnh).
         * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}; nhận {@code attendanceId}, {@code correction} và {@code actorAccountId}.
         * Xử lý & Kết quả: Khóa bản ghi, kiểm tra quyền {@code MANAGE}, chặn sửa trực tiếp giờ vào/ra hoặc kết quả công (bắt buộc qua đơn của nhân viên),
         * cập nhật bản ghi, ghi audit {@code ATTENDANCE_CORRECT} và trả về {@link AttendanceView} mới.
         */
        // HR/Quản lý điều chỉnh công CHƯA xác nhận
        @Transactional("scheduleTransactionManager")
        public AttendanceView correct(
                        long attendanceId,
                        AttendanceCorrection correction,
                        long actorAccountId) {

                // Bắt buộc nhập lý do khi thực hiện điều chỉnh chấm công
                if (correction == null
                                || correction.correctionReason() == null
                                || correction.correctionReason().isBlank()) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Phải nhập lý do điều chỉnh chấm công");
                }

                AttendanceView current = getForUpdate(attendanceId);
                // B1: always authorize the locked record before any update/audit.
                permissionService.requireAttendanceAccess(
                                actorAccountId, current.employeeId(), current.workDate(),
                                AttendancePermissionService.MANAGE);

                // Cấm điều chỉnh sau khi đã xác nhận
                // Chỉ được xác nhận những bản ghi đang ở trạng thái CHUA_XAC_NHAN
                if (!"CHUA_XAC_NHAN".equals(
                                current.verificationStatus())) {

                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "Chấm công đã xác nhận, phải hủy xác nhận trước");
                }

                // Tận dụng validate() hiện có
                AttendanceInput proposed = new AttendanceInput(
                                current.employeeId(),
                                current.scheduleId(),
                                current.workDate(),
                                correction.actualStart(),
                                correction.actualEnd(),
                                correction.actualBreakMinutes(),
                                correction.attendanceResult(),
                                correction.correctionReason());

                // Chặn bổ sung giờ vào/ra hoặc thay đổi kết quả công trực tiếp; mọi sửa đổi giờ công phải đi qua đơn yêu cầu của nhân viên
                if(current.actualStart()==null && "DI_LAM".equals(correction.attendanceResult()))
                        throw new ResponseStatusException(HttpStatus.CONFLICT,"Bổ sung giờ vào/ra phải qua yêu cầu của người lao động.");
                if(!java.util.Objects.equals(current.actualStart(),correction.actualStart())||!java.util.Objects.equals(current.actualEnd(),correction.actualEnd())||!java.util.Objects.equals(current.attendanceResult(),correction.attendanceResult()))
                        throw new ResponseStatusException(HttpStatus.CONFLICT,"Sửa giờ/kết quả công phải qua đơn yêu cầu của người lao động.");
                validate(proposed);

                String beforeJson = attendanceSnapshot(attendanceId);

                db.update(
                                """
                                                UPDATE dbo.attendance_records
                                                SET actual_start = ?,
                                                    actual_end = ?,
                                                    actual_break_minutes = ?,
                                                    attendance_result = ?,
                                                    correction_reason = ?,
                                                    updated_at = SYSUTCDATETIME(),
                                                    updated_by = ?
                                                WHERE attendance_id = ? AND invalidated_at IS NULL
                                                """,
                                correction.actualStart() == null
                                                ? null
                                                : Timestamp.valueOf(correction.actualStart()),
                                correction.actualEnd() == null
                                                ? null
                                                : Timestamp.valueOf(correction.actualEnd()),
                                correction.actualBreakMinutes(),
                                correction.attendanceResult(),
                                correction.correctionReason(),
                                actorAccountId,
                                attendanceId);

                String afterJson = attendanceSnapshot(attendanceId);

                writeAudit(
                                actorAccountId,
                                attendanceId,
                                "ATTENDANCE_CORRECT",
                                correction.correctionReason(),
                                beforeJson,
                                afterJson);

                return get(attendanceId);
        }

        /**
         * Chức năng: Xác nhận bản ghi chấm công ({@code DA_XAC_NHAN}) để chốt dữ liệu công hợp lệ cho tính lương.
         * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}; nhận {@code attendanceId} và {@code actorAccountId}.
         * Xử lý & Kết quả: Kiểm tra quyền {@code CONFIRM}, áp dụng kiểm soát chéo đối với HR (không tự duyệt bản ghi mình tạo/sửa),
         * yêu cầu công {@code DI_LAM} phải đối soát đủ check-in/check-out, cập nhật trạng thái và ghi audit {@code ATTENDANCE_CONFIRM}.
         */
        // HR/Quản lý xác nhận công
        @Transactional("scheduleTransactionManager")
        public AttendanceView confirm(
                        long attendanceId,
                        long actorAccountId) {

                AttendanceView current = getForUpdate(attendanceId);
                var actor = permissionService.requireAttendanceAccess(
                                actorAccountId, current.employeeId(), current.workDate(),
                                AttendancePermissionService.CONFIRM);

                // Quy tắc tách bạch nhiệm vụ: HR không được tự phê duyệt công do chính mình tạo hoặc từng chỉnh sửa
                if ("HR".equals(actor.roleCode())) {
                        Long creator = db.query("""
                                        SELECT created_by FROM dbo.attendance_records WITH (HOLDLOCK)
                                        WHERE attendance_id = ? AND invalidated_at IS NULL
                                        """, rs -> rs.next() ? rs.getObject(1, Long.class) : null, attendanceId);
                        // Legacy records without a verifiable creator require a separate workflow.
                        if (creator == null || creator == actorAccountId) {
                                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                                                "HR cannot approve own or unattributed attendance");
                        }
                        Long ownEdits = db.queryForObject("""
                                        SELECT COUNT_BIG(*) FROM dbo.audit_logs WITH (HOLDLOCK)
                                        WHERE target_table='attendance_records' AND target_record_key=?
                                          AND actor_account_id=? AND action IN ('ATTENDANCE_CREATE',
                                              'ATTENDANCE_CORRECT', 'ATTENDANCE_CORRECTION_APPLIED',
                                              'ATTENDANCE_PORTAL_REQUEST_APPLIED')
                                        """, Long.class, String.valueOf(attendanceId), actorAccountId);
                        if (ownEdits == null || ownEdits > 0) {
                                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                                                "HR cannot approve attendance they have created or corrected");
                        }
                }

                // Chỉ được xác nhận những bản ghi đang ở trạng thái CHUA_XAC_NHAN
                if (!"CHUA_XAC_NHAN".equals(
                                current.verificationStatus())) {

                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "Bản ghi chấm công đã được xác nhận");
                }

                // Đối với công DI_LAM, bắt buộc cả giờ check-in và check-out đã được đối soát khớp trước khi xác nhận
                if("DI_LAM".equals(current.attendanceResult())){
                        Integer reviewed=db.queryForObject("SELECT COUNT(*) FROM dbo.attendance_records WHERE attendance_id=? AND check_in_reviewed_at IS NOT NULL AND check_out_reviewed_at IS NOT NULL AND check_in_reviewed_value=actual_start AND check_out_reviewed_value=actual_end",Integer.class,attendanceId);
                        if(reviewed==null||reviewed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Phải đối soát riêng check-in và check-out trước khi xác nhận công.");
                }
                // Công đi làm phải có giờ ra mới được xác nhận
                if ("DI_LAM".equals(current.attendanceResult())
                                && current.actualEnd() == null) {

                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "Chưa check-out nên không thể xác nhận công");
                }

                String beforeJson = attendanceSnapshot(attendanceId);

                db.update(
                                """
                                                UPDATE dbo.attendance_records
                                                SET verification_status = 'DA_XAC_NHAN',
                                                    confirmed_by = ?,
                                                    confirmed_at = SYSUTCDATETIME(),
                                                    updated_at = SYSUTCDATETIME(),
                                                    updated_by = ?
                                                WHERE attendance_id = ? AND invalidated_at IS NULL
                                                """,
                                actorAccountId,
                                actorAccountId,
                                attendanceId);

                String afterJson = attendanceSnapshot(attendanceId);

                writeAudit(
                                actorAccountId,
                                attendanceId,
                                "ATTENDANCE_CONFIRM",
                                "Xac nhan cham cong",
                                beforeJson,
                                afterJson);

                return get(attendanceId);
        }

        /**
         * Chức năng: Hủy xác nhận bản ghi chấm công (chuyển từ {@code DA_XAC_NHAN} về {@code CHUA_XAC_NHAN}) khi cần điều chỉnh lại.
         * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}; nhận {@code attendanceId}, {@code reason} (bắt buộc) và {@code actorAccountId}.
         * Xử lý & Kết quả: Kiểm tra quyền {@code UNCONFIRM}, chặn HR tự hủy xác nhận do chính mình thực hiện,
         * cập nhật trạng thái nguyên tử trên DB và ghi audit {@code ATTENDANCE_UNCONFIRM}.
         */
        // Hủy xác nhận chấm công; giữ nguyên giờ công và lịch sử xác nhận trong audit.
        @Transactional("scheduleTransactionManager")
        public AttendanceView unconfirm(
                        long attendanceId,
                        String reason,
                        long actorAccountId) {

                // Hủy xác nhận bắt buộc phải ghi rõ lý do để phục vụ hậu kiểm
                if (reason == null || reason.isBlank()) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Phải nhập lý do hủy xác nhận chấm công");
                }

                AttendanceView current = getForUpdate(attendanceId);
                var actor = permissionService.requireAttendanceAccess(
                                actorAccountId,
                                current.employeeId(),
                                current.workDate(),
                                AttendancePermissionService.UNCONFIRM);

                // Chỉ cho phép hủy xác nhận khi bản ghi hiện tại đang ở trạng thái DA_XAC_NHAN
                if (!"DA_XAC_NHAN".equals(current.verificationStatus())) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "Bản ghi chấm công chưa được xác nhận");
                }

                // Ngăn HR tự hủy xác nhận đối với bản ghi do chính mình đã xác nhận trước đó
                if ("HR".equals(actor.roleCode())
                                && java.util.Objects.equals(current.confirmedBy(), actor.accountId())) {
                        throw new ResponseStatusException(
                                        HttpStatus.FORBIDDEN,
                                        "HR không được tự hủy xác nhận do mình thực hiện");
                }

                String beforeJson = attendanceSnapshot(attendanceId);

                int updated = db.update(
                                """
                                                UPDATE dbo.attendance_records
                                                SET verification_status = 'CHUA_XAC_NHAN',
                                                    confirmed_by = NULL,
                                                    confirmed_at = NULL,
                                                    updated_at = SYSUTCDATETIME(),
                                                    updated_by = ?
                                                WHERE attendance_id = ? AND invalidated_at IS NULL
                                                  AND verification_status = 'DA_XAC_NHAN'
                                                """,
                                actorAccountId,
                                attendanceId);

                // Kiểm tra cập nhật đúng 1 dòng để đảm bảo trạng thái không bị thay đổi đồng thời bởi luồng khác
                if (updated != 1) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "Trạng thái chấm công đã thay đổi");
                }

                String afterJson = attendanceSnapshot(attendanceId);
                writeAudit(
                                actorAccountId,
                                attendanceId,
                                "ATTENDANCE_UNCONFIRM",
                                reason.trim(),
                                beforeJson,
                                afterJson);

                return get(attendanceId);
        }
}
