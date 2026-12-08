package com.hrm.service;

import java.security.Principal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.hrm.dto.*;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.util.PagingUtils;

/** JDBC shares the Spring transaction with JPA; SQL Server owns rowversion values. */
/**
 * Service quản lý nghiệp vụ bổ nhiệm, miễn nhiệm và tra cứu lịch sử Trưởng phòng của từng phòng ban.
 * Đánh dấu @Service và @Transactional(readOnly=true) mặc định cho các hàm đọc; sử dụng JdbcTemplate kết hợp JPA để đồng bộ mã nhân viên và ghi nhận audit log.
 */
@Service
@Transactional(readOnly=true)
public class DepartmentHeadService {
    @org.springframework.beans.factory.annotation.Autowired private EmployeeCodeService employeeCodes;
    @org.springframework.beans.factory.annotation.Autowired private com.hrm.repository.EmployeeRepository employees;
    private final JdbcTemplate jdbc;
    private final AssignmentGuardService guard;
    private final DepartmentHeadAccessService access;
    private final Clock clock;
    private static final String HEAD_SELECT = """
        SELECT a.assignment_id,a.department_id,a.employee_id,e.employee_code,e.full_name,
               a.effective_from,a.effective_to
        FROM dbo.employee_assignments a
        JOIN dbo.positions p ON p.position_id=a.position_id
        JOIN dbo.employees e ON e.employee_id=a.employee_id
        WHERE p.position_code='TRUONG_PHONG'
        """;
    private static final RowMapper<DepartmentHeadDTO> HEAD_MAPPER = (r,n) -> new DepartmentHeadDTO(
        r.getLong("assignment_id"),r.getLong("department_id"),r.getLong("employee_id"),
        r.getString("employee_code"),r.getString("full_name"),
        r.getObject("effective_from",LocalDate.class),r.getObject("effective_to",LocalDate.class));

    /** Khởi tạo service với JdbcTemplate, AssignmentGuardService (khóa timeline), DepartmentHeadAccessService (phân quyền) và Clock (@Qualifier hrmBusinessClock). */
    public DepartmentHeadService(JdbcTemplate jdbc, AssignmentGuardService guard,
            DepartmentHeadAccessService access, @Qualifier("hrmBusinessClock") Clock clock) {
        this.jdbc=jdbc; this.guard=guard; this.access=access; this.clock=clock;
    }

    /**
     * Chức năng: Lấy thông tin Trưởng phòng của một phòng ban tại một thời điểm cụ thể.
     * Đầu vào: departmentId (ID phòng ban), asOf (ngày tra cứu, mặc định hôm nay nếu null), principal (người thực hiện).
     * Xử lý & Kết quả: Kiểm tra quyền quản lý và sự tồn tại phòng ban, sau đó gọi headAt() trả về DepartmentHeadDTO (hoặc null nếu chưa có).
     */
    public DepartmentHeadDTO getHead(Long departmentId, LocalDate asOf, Principal principal) {
        access.requireManager(principal);
        requireDepartment(departmentId, false);
        return headAt(departmentId, asOf == null ? LocalDate.now(clock) : asOf);
    }

    /**
     * Chức năng: Xem lịch sử các nhiệm kỳ Trưởng phòng của một phòng ban có phân trang.
     * Đầu vào: departmentId (ID phòng ban), page (số trang), size (kích thước trang), principal (người thực hiện).
     * Xử lý & Kết quả: Kiểm tra quyền, truy vấn bảng employee_assignments lọc theo chức vụ TRUONG_PHONG và trả về PageResponse<DepartmentHeadDTO>.
     */
    public PageResponse<DepartmentHeadDTO> history(Long departmentId, int page, int size, Principal principal) {
        access.requireManager(principal);
        requireDepartment(departmentId, false);
        PagingUtils.create(page,size,org.springframework.data.domain.Sort.unsorted());
        long total=jdbc.queryForObject("SELECT COUNT_BIG(*) FROM dbo.employee_assignments a JOIN dbo.positions p ON p.position_id=a.position_id WHERE a.department_id=? AND p.position_code='TRUONG_PHONG'",Long.class,departmentId);
        var items=jdbc.query(HEAD_SELECT+" AND a.department_id=? ORDER BY a.effective_from DESC,a.assignment_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                HEAD_MAPPER,departmentId,(long)page*size,size);
        return new PageResponse<>(items,page,size,total,(int)((total+size-1)/size));
    }

    /**
     * Chức năng: Lấy danh sách nhân viên đủ điều kiện ứng cử bổ nhiệm làm Trưởng phòng trong phòng ban.
     * Đầu vào: departmentId (ID phòng ban đang hoạt động), page, size, principal (người thực hiện).
     * Xử lý & Kết quả: Lọc nhân viên đang làm việc thuộc phòng ban, đã vào làm, phân công đang mở và chưa giữ chức TRUONG_PHONG; trả về PageResponse<EmployeeAssignmentDTO>.
     */
    public PageResponse<EmployeeAssignmentDTO> candidates(Long departmentId, int page, int size, Principal principal) {
        access.requireManager(principal);
        requireDepartment(departmentId, true);
        PagingUtils.create(page,size,org.springframework.data.domain.Sort.unsorted());
        LocalDate today=LocalDate.now(clock);
        String from="""
            FROM dbo.employee_assignments a JOIN dbo.employees e ON e.employee_id=a.employee_id
            JOIN dbo.departments d ON d.department_id=a.department_id
            JOIN dbo.positions p ON p.position_id=a.position_id
            WHERE a.department_id=? AND a.effective_to IS NULL AND a.effective_from<=?
              AND e.employment_status='DANG_LAM' AND e.hire_date<=?
              AND p.position_code<>'TRUONG_PHONG' AND p.is_active=1
            """;
        long total=jdbc.queryForObject("SELECT COUNT_BIG(*) "+from,Long.class,departmentId,today,today);
        var items=jdbc.query("SELECT a.*,e.employee_code,e.full_name,d.department_name,p.position_name "+from+
                " ORDER BY e.employee_code,a.assignment_id OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (r,n)->new EmployeeAssignmentDTO(r.getLong("assignment_id"),r.getLong("employee_id"),
                    r.getString("employee_code"),r.getString("full_name"),r.getLong("department_id"),
                    r.getString("department_name"),r.getLong("position_id"),r.getString("position_name"),
                    r.getObject("effective_from",LocalDate.class),r.getObject("effective_to",LocalDate.class)),
                departmentId,today,today,(long)page*size,size);
        return new PageResponse<>(items,page,size,total,(int)((total+size-1)/size));
    }

    /**
     * Chức năng: Bổ nhiệm Trưởng phòng mới cho phòng ban (có thể thay thế Trưởng phòng hiện tại).
     * Đầu vào: @Transactional (mở giao dịch ghi), departmentId, request (thông tin nhân viên, ngày hiệu lực, chức vụ mới cho người cũ, lý do), principal.
     * Xử lý & Kết quả: Khóa timeline qua AssignmentGuardService để tránh xung đột đồng thời và gọi appointLocked(); trả về DepartmentHeadDTO mới.
     */
    @Transactional
    public DepartmentHeadDTO appoint(Long departmentId, DepartmentHeadRequest request, Principal principal) {
        Long actor=access.requireManager(principal);
        guard.lockTimeline();
        return appointLocked(departmentId, request, actor, true);
    }

    /**
     * Chức năng: Thực thi logic bổ nhiệm Trưởng phòng trong trạng thái đã khóa timeline.
     * Đầu vào: departmentId, request, actor (accountId người thao tác), allowReplacement (cho phép thay thế trưởng phòng đang giữ chức hay không).
     * Xử lý & Kết quả: Kiểm tra trùng/chồng lấn nhiệm kỳ, hạ chức trưởng phòng cũ nếu có, tạo phân công TRUONG_PHONG mới, đồng bộ mã/trạng thái và ghi audit log; trả về DepartmentHeadDTO.
     */
    private DepartmentHeadDTO appointLocked(Long departmentId, DepartmentHeadRequest request, Long actor,
            boolean allowReplacement) {
        requireDepartment(departmentId,true);
        validateDate(request.effectiveFrom());
        // Nếu không cho phép thay thế (như luồng chỉnh sửa tài khoản), chặn bổ nhiệm nếu phòng đang có trưởng phòng
        if (!allowReplacement && jdbc.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.employee_assignments a
                JOIN dbo.positions p ON p.position_id=a.position_id
                WHERE p.position_code='TRUONG_PHONG' AND a.department_id=?
                  AND (a.effective_to IS NULL OR a.effective_to>?)
                """, Long.class, departmentId, request.effectiveFrom()) > 0) {
            throw conflict("Phòng ban đã có trưởng phòng trong thời gian này. Hãy xử lý ở Phân công / Điều chuyển.");
        }
        Assignment candidate=requireAssignment(request.employeeId(),departmentId,request.effectiveFrom());
        Long headPosition=activeHeadPosition();
        // Chặn bổ nhiệm nếu ứng viên đã đang giữ chức Trưởng phòng
        if (candidate.positionId().equals(headPosition)) throw conflict("Nhân viên này đang là trưởng phòng");
        // An open future head must not be silently overwritten by a backdated appointment.
        var existing=openHeads(departmentId);
        // Phát hiện dữ liệu lỗi nếu cùng lúc có nhiều hơn 1 trưởng phòng chưa kết thúc
        if (existing.size()>1) throw conflict("Dữ liệu có nhiều trưởng phòng mở; cần đối soát trước");
        DepartmentHeadDTO old=existing.isEmpty()?null:existing.get(0);
        // Không cho phép ghi đè nếu đã có quyết định bổ nhiệm trưởng phòng có hiệu lực trong tương lai
        if(old!=null && old.effectiveFrom().isAfter(LocalDate.now(clock))) throw conflict("Đã có bổ nhiệm tương lai; cần đối soát trước khi thay đổi tiếp");
        // Nếu phòng đã có trưởng phòng cũ, bắt buộc chọn chức vụ mới hợp lệ (không phải TRUONG_PHONG) để chuyển đổi cho người cũ
        if (old!=null) {
            if (Objects.equals(old.employeeId(),request.employeeId())) throw conflict("Nhân viên này đang là trưởng phòng");
            if (request.previousHeadPositionId()==null) throw bad("Phải chọn chức vụ tiếp theo cho trưởng phòng cũ");
            requireNonHeadPosition(request.previousHeadPositionId());
            Assignment previous=requireAssignment(old.employeeId(),departmentId,request.effectiveFrom());
            change(previous,request.previousHeadPositionId(),request.effectiveFrom(),actor);
        } else if(request.previousHeadPositionId()!=null) {
            // Phòng chưa có trưởng phòng thì không được phép truyền chức vụ của người cũ
            throw bad("Phòng chưa có trưởng phòng; không gửi chức vụ của người cũ");
        }
        change(candidate,headPosition,request.effectiveFrom(),actor);
        DepartmentHeadDTO result=headAt(departmentId,request.effectiveFrom());
        audit(actor,departmentId,old,result,request.reason(),"DEPARTMENT_HEAD_APPOINT");
        return result;
    }

    /**
     * Chức năng: Kết thúc nhiệm kỳ Trưởng phòng hiện tại và chuyển sang chức vụ mới.
     * Đầu vào: @Transactional (giao dịch ghi), departmentId, request (ngày hiệu lực, chức vụ tiếp theo, lý do), principal.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý, khóa timeline qua AssignmentGuardService và gọi endLocked().
     */
    @Transactional
    public void end(Long departmentId, DepartmentHeadEndRequest request, Principal principal) {
        Long actor=access.requireManager(principal);
        guard.lockTimeline();
        endLocked(departmentId, request, actor, null);
    }

    /**
     * Chức năng: Thực thi miễn nhiệm Trưởng phòng hiện tại trong trạng thái đã khóa timeline.
     * Đầu vào: departmentId, request, actor, expectedEmployeeId (ID nhân viên kỳ vọng để chống sai lệch dữ liệu khi thao tác từ màn hình tài khoản).
     * Xử lý & Kết quả: Kiểm tra đúng 1 trưởng phòng đang mở, cập nhật phân công sang chức vụ tiếp theo và ghi audit log DEPARTMENT_HEAD_END.
     */
    private void endLocked(Long departmentId, DepartmentHeadEndRequest request, Long actor, Long expectedEmployeeId) {
        requireDepartment(departmentId,false);
        validateDate(request.effectiveFrom());
        requireNonHeadPosition(request.nextPositionId());
        var heads=openHeads(departmentId);
        // Phòng ban phải có đúng 1 trưởng phòng đang đương nhiệm mới có thể kết thúc
        if(heads.size()!=1) throw conflict("Phòng phải có đúng một trưởng phòng đang đảm nhiệm");
        var old=heads.get(0);
        // Kiểm tra lạc quan (optimistic check) tránh miễn nhiệm nhầm nếu trưởng phòng vừa bị thay đổi
        if (expectedEmployeeId != null && !expectedEmployeeId.equals(old.employeeId()))
            throw conflict("Phân công trưởng phòng đã thay đổi. Vui lòng tải lại.");
        change(requireAssignment(old.employeeId(),departmentId,request.effectiveFrom()),
                request.nextPositionId(),request.effectiveFrom(),actor);
        audit(actor,departmentId,old,null,request.reason(),"DEPARTMENT_HEAD_END");
    }

    /**
     * Chức năng: Bổ nhiệm hoặc miễn nhiệm Trưởng phòng trực tiếp từ màn hình quản lý tài khoản nhân viên.
     * Đầu vào: @Transactional (giao dịch ghi), employeeId, request (cờ appoint, ngày hiệu lực, chức vụ tiếp theo, lý do), principal.
     * Xử lý & Kết quả: Khóa phân công đang mở của nhân viên bằng UPDLOCK/HOLDLOCK, rồi điều hướng sang appointLocked() hoặc endLocked().
     */
    @Transactional
    public void changeFromAccount(Long employeeId, AdminAccessDTOs.AccountHeadChange request, Principal principal) {
        Long actor = access.requireManager(principal);
        validateDate(request.effectiveFrom());
        // Luồng thao tác từ tài khoản không cho phép chọn ngày hiệu lực lùi về quá khứ
        if (request.effectiveFrom().isBefore(LocalDate.now(clock)))
            throw bad("Ngày hiệu lực không được trước hôm nay khi chỉnh sửa tài khoản.");
        guard.lockTimeline();
        // Khóa dòng phân công đang mở của nhân viên để xác định đúng phòng ban hiện tại
        var departments = jdbc.queryForList("""
                SELECT department_id FROM dbo.employee_assignments WITH (UPDLOCK,HOLDLOCK)
                WHERE employee_id=? AND effective_to IS NULL
                """, Long.class, employeeId);
        if (departments.size() != 1)
            throw conflict("Nhân viên phải có đúng một phân công phòng ban đang mở.");
        Long departmentId = departments.getFirst();
        if (request.appoint()) {
            appointLocked(departmentId,
                    new DepartmentHeadRequest(employeeId, request.effectiveFrom(), null, request.reason()), actor, false);
        } else {
            if (request.nextPositionId() == null) throw bad("Phải chọn chức vụ tiếp theo.");
            endLocked(departmentId, new DepartmentHeadEndRequest(request.effectiveFrom(), request.nextPositionId(),
                    request.reason()), actor, employeeId);
        }
    }

    /** Record nội bộ lưu trữ thông tin phân công hiện tại của nhân viên khi kiểm tra điều kiện bổ nhiệm/miễn nhiệm. */
    private record Assignment(Long id, Long employeeId, Long departmentId, Long positionId, LocalDate start) {}

    /**
     * Chức năng: Kiểm tra và khóa bản ghi nhân viên cùng phân công hiện tại trước khi thay đổi chức vụ.
     * Đầu vào: employeeId, departmentId, date (ngày hiệu lực dự kiến).
     * Xử lý & Kết quả: Khóa dòng với UPDLOCK/HOLDLOCK, xác nhận nhân viên DANG_LAM, thuộc đúng phòng ban, không có phân công tương lai và ngày hiệu lực hợp lệ; trả về Assignment.
     */
    private Assignment requireAssignment(Long employeeId, Long departmentId, LocalDate date) {
        var employees=jdbc.queryForList("SELECT employment_status,hire_date FROM dbo.employees WITH (UPDLOCK,HOLDLOCK) WHERE employee_id=?",employeeId);
        if(employees.isEmpty()) throw new ResourceNotFoundException("Không tìm thấy nhân viên: "+employeeId);
        // Chỉ nhân viên đang làm việc mới được thay đổi chức vụ Trưởng phòng
        if(!"DANG_LAM".equals(employees.get(0).get("employment_status"))) throw conflict("Nhân viên đã nghỉ việc");
        var rows=jdbc.query("""
            SELECT assignment_id,employee_id,department_id,position_id,effective_from
            FROM dbo.employee_assignments WITH (UPDLOCK,HOLDLOCK)
            WHERE employee_id=? AND effective_to IS NULL
            """,(r,n)->new Assignment(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getObject(5,LocalDate.class)),employeeId);
        // Nhân viên bắt buộc phải có đúng 1 phân công mở thuộc phòng ban đang thao tác
        if(rows.size()!=1 || !rows.get(0).departmentId().equals(departmentId)) throw conflict("Nhân viên phải có một phân công mở thuộc phòng này");
        Assignment a=rows.get(0);
        if(a.start().isAfter(LocalDate.now(clock))) throw conflict("Nhân viên đã có phân công tương lai; cần đối soát trước khi bổ nhiệm");
        // Ngày hiệu lực mới phải sau ngày bắt đầu phân công cũ để chuỗi thời gian liên tục, không tạo khoảng trống
        if(!date.isAfter(a.start())) throw bad("Ngày hiệu lực phải sau ngày bắt đầu phân công hiện tại; không tạo khoảng rỗng");
        return a;
    }

    /**
     * Chức năng: Đóng phân công cũ tại ngày hiệu lực và tạo bản ghi phân công chức vụ mới, đồng thời đồng bộ mã/hồ sơ nhân viên.
     * Đầu vào: old (phân công cũ), position (ID chức vụ mới), date (ngày hiệu lực), actor (ID tài khoản thực hiện).
     * Xử lý & Kết quả: Ghi nhận lịch sử mã chức vụ qua employeeCodes.track(), cập nhật/thêm mới bảng employee_assignments và đồng bộ qua employeeCodes.sync().
     */
    private void change(Assignment old, Long position, LocalDate date, Long actor) {
        employeeCodes.track(old.employeeId(),old.positionId());
        jdbc.update("UPDATE dbo.employee_assignments SET effective_to=?,updated_at=SYSUTCDATETIME(),updated_by=? WHERE assignment_id=?",date,actor,old.id());
        jdbc.update("""
            INSERT dbo.employee_assignments(employee_id,department_id,position_id,effective_from,created_by)
            VALUES (?,?,?,?,?)
            """,old.employeeId(),old.departmentId(),position,date,actor);
        employeeCodes.sync(employees.findByIdForUpdate(old.employeeId()).orElseThrow(),actor,"Thay đổi chức vụ trưởng phòng");
    }

    /**
     * Chức năng: Kiểm tra phòng ban có tồn tại và (tùy chọn) đang hoạt động hay không.
     * Đầu vào: id (ID phòng ban), active (true nếu bắt buộc phòng ban đang mở).
     * Xử lý & Kết quả: Truy vấn bảng departments; ném 404 nếu không thấy hoặc 409 Conflict nếu đã ngừng hoạt động.
     */
    private void requireDepartment(Long id, boolean active) {
        var flags=jdbc.queryForList("SELECT is_active FROM dbo.departments WHERE department_id=?",Boolean.class,id);
        if(flags.isEmpty()) throw new ResourceNotFoundException("Không tìm thấy phòng ban: "+id);
        if(active && !Boolean.TRUE.equals(flags.get(0))) throw conflict("Phòng ban đã ngừng hoạt động");
    }

    /**
     * Chức năng: Lấy ID chức vụ TRUONG_PHONG đang hoạt động trong hệ thống.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Truy vấn bảng positions; trả về position_id hoặc ném 409 Conflict nếu cấu hình chức vụ bị thiếu/trùng.
     */
    private Long activeHeadPosition() {
        var ids=jdbc.queryForList("SELECT position_id FROM dbo.positions WHERE position_code='TRUONG_PHONG' AND is_active=1",Long.class);
        if(ids.size()!=1) throw conflict("Chưa có chức vụ TRUONG_PHONG đang hoạt động; hãy chạy migration");
        return ids.get(0);
    }

    /**
     * Chức năng: Đảm bảo chức vụ chuyển đổi tiếp theo tồn tại, đang hoạt động và không phải là TRUONG_PHONG.
     * Đầu vào: id (ID chức vụ tiếp theo).
     * Xử lý & Kết quả: Truy vấn bảng positions; ném 404 hoặc 400 Bad Request nếu không hợp lệ.
     */
    private void requireNonHeadPosition(Long id) {
        var codes=jdbc.queryForList("SELECT position_code FROM dbo.positions WHERE position_id=? AND is_active=1",String.class,id);
        if(codes.isEmpty()) throw new ResourceNotFoundException("Chức vụ tiếp theo không tồn tại hoặc đã ngừng hoạt động");
        if(AssignmentGuardService.HEAD_CODE.equals(codes.get(0))) throw bad("Chức vụ tiếp theo phải khác TRUONG_PHONG");
    }

    /**
     * Chức năng: Kiểm tra ngày hiệu lực không được để trống.
     * Đầu vào: date (ngày hiệu lực).
     * Xử lý & Kết quả: Ném 400 Bad Request nếu date là null.
     */
    private void validateDate(LocalDate date) {
        if(date==null) throw bad("Ngày hiệu lực bắt buộc");
    }

    /**
     * Chức năng: Lấy danh sách các phân công Trưởng phòng đang mở (effective_to IS NULL) của phòng ban.
     * Đầu vào: departmentId (ID phòng ban).
     * Xử lý & Kết quả: Truy vấn bằng HEAD_SELECT và ánh xạ sang danh sách DepartmentHeadDTO.
     */
    private List<DepartmentHeadDTO> openHeads(Long departmentId) {
        return jdbc.query(HEAD_SELECT+" AND a.department_id=? AND a.effective_to IS NULL",HEAD_MAPPER,departmentId);
    }

    /**
     * Chức năng: Tìm Trưởng phòng đang đương nhiệm tại một ngày xác định.
     * Đầu vào: departmentId (ID phòng ban), date (ngày cần tra cứu).
     * Xử lý & Kết quả: Truy vấn khoảng hiệu lực chứa date; ném 409 nếu dữ liệu bị chồng lấn, trả về DepartmentHeadDTO hoặc null.
     */
    private DepartmentHeadDTO headAt(Long departmentId, LocalDate date) {
        var rows=jdbc.query(HEAD_SELECT+" AND a.department_id=? AND a.effective_from<=? AND (a.effective_to IS NULL OR a.effective_to>?)",HEAD_MAPPER,departmentId,date,date);
        if(rows.size()>1) throw conflict("Dữ liệu trưởng phòng bị chồng hiệu lực");
        return rows.isEmpty()?null:rows.get(0);
    }

    /**
     * Chức năng: Ghi nhật ký kiểm toán (audit log) cho thao tác bổ nhiệm hoặc miễn nhiệm Trưởng phòng.
     * Đầu vào: actor, departmentId, before/after (trạng thái trước/sau), reason (lý do bắt buộc <= 1000 ký tự), action (mã hành động).
     * Xử lý & Kết quả: Kiểm tra tính hợp lệ của lý do và chèn bản ghi JSON snapshot vào bảng audit_logs.
     */
    private void audit(Long actor,Long departmentId,DepartmentHeadDTO before,DepartmentHeadDTO after,String reason,String action) {
        if(reason==null || reason.isBlank() || reason.length()>1000) throw bad("Lý do bắt buộc, tối đa 1000 ký tự");
        // Snapshot only contains server-generated numeric IDs and dates, no interpolated user text.
        jdbc.update("""
            INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,before_data_json,after_data_json,correlation_id)
            VALUES (?,?,'departments',?,?,?,?,NEWID())
            """,actor,action,departmentId.toString(),reason.trim(),snapshot(before),snapshot(after));
    }

    /**
     * Chức năng: Tạo chuỗi JSON tối giản lưu vết ID phân công, ID nhân viên và ngày hiệu lực phục vụ audit log.
     * Đầu vào: h (DepartmentHeadDTO, có thể null).
     * Xử lý & Kết quả: Trả về chuỗi JSON hoặc null nếu không có đối tượng.
     */
    private String snapshot(DepartmentHeadDTO h) {
        return h==null?null:"{\"assignmentId\":"+h.assignmentId()+",\"employeeId\":"+h.employeeId()+",\"effectiveFrom\":\""+h.effectiveFrom()+"\"}";
    }
    /** Tạo ngoại lệ ResponseStatusException với mã HTTP 409 Conflict cho lỗi xung đột trạng thái dữ liệu. */
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT,message); }
    /** Tạo ngoại lệ ResponseStatusException với mã HTTP 400 Bad Request cho lỗi dữ liệu đầu vào không hợp lệ. */
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
}
