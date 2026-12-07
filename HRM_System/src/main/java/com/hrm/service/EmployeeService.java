package com.hrm.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hrm.dto.EmployeeContactPatchDTO;
import com.hrm.dto.EmployeeDTO;
import com.hrm.dto.EmployeeDetailDTO;
import com.hrm.dto.EmployeeRequestDTO;
import com.hrm.dto.EmployeeUpdateRequestDTO;
import com.hrm.enums.EmploymentStatus;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.Department;
import com.hrm.model.Employee;
import com.hrm.model.EmployeeAssignment;
import com.hrm.model.Position;
import com.hrm.repository.AccountRepository;
import com.hrm.repository.DepartmentRepository;
import com.hrm.repository.EmployeeAssignmentRepository;
import com.hrm.repository.EmployeeRepository;
import com.hrm.repository.PositionRepository;
import com.hrm.security.AuthenticatedAccount;

import com.hrm.util.PagingUtils;

/**
 * Service trung tâm quản lý hồ sơ nhân viên: tra cứu, tìm kiếm phân trang, thêm mới, cập nhật thông tin và xử lý nghỉ việc.
 * {@code @Service} đánh dấu bean xử lý nghiệp vụ tầng service trong Spring Boot.
 */
@Service
public class EmployeeService {
    @org.springframework.beans.factory.annotation.Autowired private EmploymentExitGuard exitGuard;
    @org.springframework.beans.factory.annotation.Autowired private EmployeeSupplement supplement;
    @org.springframework.beans.factory.annotation.Autowired private PersonnelScopeService personnelScope;


    private static final Comparator<EmployeeAssignment> ASSIGNMENT_ORDER = Comparator
            .comparing(EmployeeAssignment::getEffectiveFrom)
            .thenComparing(EmployeeAssignment::getAssignmentId,
                    Comparator.nullsFirst(Comparator.naturalOrder()));

    @org.springframework.beans.factory.annotation.Autowired private EmployeeCodeService employeeCodes;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final PositionRepository positionRepository;
    private final AccountRepository accountRepository;
    private final EmployeeAssignmentRepository assignmentRepository;
    private final AssignmentGuardService guard;
    private final Clock businessClock;

    /**
     * Chức năng: Khởi tạo {@code EmployeeService} với các repository quản lý nhân viên, phòng ban, chức vụ, tài khoản, phân công và khóa đồng thời.
     * Đầu vào / Annotation: {@code @Qualifier("hrmBusinessClock")} chỉ định bean {@code Clock} dùng cho ngày nghiệp vụ và thời gian audit.
     * Xử lý & Kết quả: Gán các dependency vào trường final của service.
     */
    public EmployeeService(
            EmployeeRepository employeeRepository,
            DepartmentRepository departmentRepository,
            PositionRepository positionRepository,
            AccountRepository accountRepository,
            EmployeeAssignmentRepository assignmentRepository,
            AssignmentGuardService guard,
            @Qualifier("hrmBusinessClock") Clock businessClock) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.positionRepository = positionRepository;
        this.accountRepository = accountRepository;
        this.assignmentRepository = assignmentRepository;
        this.guard = guard;
        this.businessClock = businessClock;
    }

    /**
     * Chức năng: Lấy ngày hiện tại theo đồng hồ nghiệp vụ của hệ thống HRM.
     * Đầu vào: Không có; đọc từ {@code businessClock}.
     * Xử lý & Kết quả: Trả về {@code LocalDate} hiện tại để xác định phân công hiệu lực và ngày nghỉ việc.
     */
    private LocalDate businessToday() {
        return LocalDate.now(businessClock);
    }

    /**
     * Chức năng: Lấy dấu thời gian hiện tại theo chuẩn UTC phục vụ ghi các trường {@code createdAt}/{@code updatedAt}.
     * Đầu vào: Không có; chuyển {@code businessClock} sang múi giờ UTC.
     * Xử lý & Kết quả: Trả về {@code LocalDateTime} theo UTC.
     */
    private LocalDateTime auditNow() {
        return LocalDateTime.now(businessClock.withZone(ZoneOffset.UTC));
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách nhân viên kèm kiểm tra phân quyền của tài khoản đang đăng nhập.
     * Đầu vào / Annotation: {@code actor} là tài khoản hiện tại; {@code @Transactional(readOnly = true)} đánh dấu giao dịch chỉ đọc.
     * Xử lý & Kết quả: Chặn {@code EMPLOYEE} thường (không phải trưởng phòng đương nhiệm) bằng {@code AccessDeniedException}; ngược lại gọi {@code getAllEmployees()} trả về danh sách {@code EmployeeDTO}.
     */
    @Transactional(readOnly = true)
    public List<EmployeeDTO> getAllEmployees(AuthenticatedAccount actor) {
        // Bảo mật phân quyền: nhân viên thường không được xem toàn bộ danh sách nhân sự, trừ trưởng phòng đương nhiệm.
        if ("EMPLOYEE".equals(actor.roleCode()) && (personnelScope==null||!personnelScope.isCurrentHead())) {
            throw new AccessDeniedException("EMPLOYEE không được xem danh sách nhân sự");
        }
        return getAllEmployees();
    }

    /**
     * Chức năng: Lấy danh sách nhân viên (có lọc theo phạm vi dữ liệu được phép xem) kèm phân công hiện tại.
     * Đầu vào / Annotation: Không có tham số; {@code @Transactional(readOnly = true)} tối ưu truy vấn đọc.
     * Xử lý & Kết quả: Gọi {@code employeeRepository.findAllWithAssignments()}, lọc theo {@code personnelScope.readableEmployees()} nếu có và chuyển sang {@code List<EmployeeDTO>}.
     */
    @Transactional(readOnly = true)
    public List<EmployeeDTO> getAllEmployees() {
        LocalDate asOfDate = businessToday();
        var allowed = personnelScope==null?null:personnelScope.readableEmployees();
        return employeeRepository.findAllWithAssignments().stream().filter(e -> allowed==null || allowed.contains(e.getEmployeeId()))
                .map(employee -> convertToDTO(employee, asOfDate))
                .collect(Collectors.toList());
    }

    /**
     * Chức năng: Xem thông tin một nhân viên theo ID có kiểm tra quyền truy cập hồ sơ cá nhân.
     * Đầu vào / Annotation: {@code id} (ID nhân viên) và {@code actor} (tài khoản đang thao tác); {@code @Transactional(readOnly = true)}.
     * Xử lý & Kết quả: Nếu là {@code EMPLOYEE} xem hồ sơ người khác ngoài phạm vi cho phép thì ném {@code AccessDeniedException}; ngược lại truy vấn {@code findByIdWithAssignments} và trả về {@code EmployeeDTO}.
     */
    @Transactional(readOnly = true)
    public EmployeeDTO getEmployeeById(Long id, AuthenticatedAccount actor) {
        // Nhân viên chỉ được xem hồ sơ của chính mình hoặc nhân sự thuộc phạm vi quản lý được cấp phép.
        if ("EMPLOYEE".equals(actor.roleCode()) && !Objects.equals(actor.employeeId(), id)
                && (personnelScope==null||!personnelScope.canReadPrivate(id))) {
            throw new AccessDeniedException("Không được truy cập hồ sơ của nhân viên khác");
        }
        Employee employee = employeeRepository.findByIdWithAssignments(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên có mã: " + id));
        return convertToDTO(employee);
    }

    /**
     * Chức năng: Tìm kiếm và phân trang danh sách nhân viên theo từ khóa, trạng thái, phòng ban và chức vụ.
     * Đầu vào / Annotation: Các bộ lọc {@code keyword}, {@code status}, {@code departmentId}, {@code positionId} cùng {@code page}, {@code size}; {@code @Transactional(readOnly = true)}.
     * Xử lý & Kết quả: Ủy quyền cho hàm nạp chồng {@code searchEmployees} với {@code employeeId = null} và trả về {@code Page<EmployeeDTO>}.
     */
    @Transactional(readOnly = true)
    public Page<EmployeeDTO> searchEmployees(
            String keyword,
            EmploymentStatus status,
            Long departmentId,
            Long positionId,
            int page,
            int size) {
        return searchEmployees(keyword, status, departmentId, positionId, null, page, size);
    }

    /**
     * Chức năng: Tìm kiếm, lọc nâng cao (hỗ trợ lọc theo ID và tìm tiếng Việt chuẩn hóa) và phân trang nhân viên kèm phân công hiện tại/phòng ban trước khi nghỉ.
     * Đầu vào: {@code keyword}, {@code status}, {@code departmentId}, {@code positionId}, {@code employeeId}, {@code page}, {@code size}.
     * Xử lý & Kết quả: Lọc theo phạm vi {@code PersonnelScopeService}, truy vấn {@code EmployeeRepository}, ghép phân công hiện tại qua {@code EmployeeAssignmentRepository} (và phòng ban cuối trước khi nghỉ với nhân viên {@code DA_NGHI}) rồi trả về {@code Page<EmployeeDTO>}.
     */
    public Page<EmployeeDTO> searchEmployees(
            String keyword, EmploymentStatus status, Long departmentId, Long positionId,
            Long employeeId, int page, int size) {
        LocalDate asOf = businessToday();
        String searchKeyword = "%" + (keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT)) + "%";
        Pageable pageable = PagingUtils.create(page, size, Sort.by(Sort.Direction.DESC, "employeeId"));
        Page<Employee> employees;
        var readScope=personnelScope==null?null:personnelScope.readableEmployees();
        // Khi có từ khóa hoặc lọc theo employeeId, tải tập ứng viên theo scope rồi khớp bằng PersonnelSearch trên bộ nhớ để hỗ trợ tìm không dấu/mã NV.
        if(employeeId!=null || (keyword!=null&&!keyword.isBlank())) {
        var candidates = readScope!=null ? employeeRepository.searchEmployeesScoped("%",status,departmentId,positionId,asOf,readScope,org.springframework.data.domain.Pageable.unpaged(pageable.getSort())) : employeeRepository.searchEmployees("%",status,departmentId,positionId,asOf,org.springframework.data.domain.Pageable.unpaged(pageable.getSort()));
            var matched=candidates.getContent().stream().filter(e->employeeId==null || employeeId.equals(e.getEmployeeId()))
                    .filter(e->keyword==null || keyword.isBlank() || com.hrm.util.PersonnelSearch.matches(keyword,e.getFullName(),e.getEmployeeCode())).toList();
            employees=com.hrm.util.PersonnelSearch.page(matched,page,size);
        } else {
        employees = readScope!=null ? employeeRepository.searchEmployeesScoped(searchKeyword,status,departmentId,positionId,asOf,readScope,pageable) : employeeRepository.searchEmployees(searchKeyword,status,departmentId,positionId,asOf,pageable);
        }
        List<Long> employeeIds = employees.getContent().stream()
                .map(Employee::getEmployeeId)
                .toList();

        if (employeeIds.isEmpty()) {
            return employees.map(employee -> convertToSearchDTO(employee, null));
        }

        // Keep the same deterministic choice as detail/statistics for overlapping
        // legacy assignments.
        Map<Long, EmployeeAssignment> assignments = assignmentRepository
                .findCurrentByEmployeeIds(employeeIds, asOf).stream()
                .collect(Collectors.toMap(
                        assignment -> assignment.getEmployee().getEmployeeId(),
                        assignment -> assignment,
                        (first, second) -> ASSIGNMENT_ORDER.compare(first, second) >= 0 ? first : second));

        // Với nhân viên đã nghỉ việc, tra thêm phân công gần nhất trước ngày nghỉ để hiển thị phòng ban cũ.
        List<Long> retiredIds = employees.getContent().stream()
            .filter(e -> e.getEmploymentStatus() == EmploymentStatus.DA_NGHI && e.getTerminationDate() != null)
            .map(Employee::getEmployeeId).toList();
        Map<Long, EmployeeAssignment> previous = retiredIds.isEmpty() ? Map.of()
            : assignmentRepository.findAssignmentsBeforeTermination(retiredIds).stream().collect(Collectors.toMap(
                a -> a.getEmployee().getEmployeeId(), a -> a,
                (a, b) -> ASSIGNMENT_ORDER.compare(a, b) >= 0 ? a : b));
        return employees.map(employee -> {
            EmployeeDTO dto = convertToSearchDTO(employee, assignments.get(employee.getEmployeeId()));
            EmployeeAssignment last = previous.get(employee.getEmployeeId());
            if (last != null) dto.setPreviousDepartmentName(last.getDepartment().getDepartmentName());
            return dto;
        });
    }

    /**
     * Chức năng: Lấy danh sách nhân viên phân trang mặc định không kèm điều kiện lọc.
     * Đầu vào / Annotation: {@code page}, {@code size}; {@code @Transactional(readOnly = true)}.
     * Xử lý & Kết quả: Gọi {@code searchEmployees} với toàn bộ bộ lọc null và trả về {@code Page<EmployeeDTO>}.
     */
    @Transactional(readOnly = true)
    public Page<EmployeeDTO> getEmployeesPage(int page, int size) {
        return searchEmployees(null, null, null, null, page, size);
    }

    /**
     * Chức năng: Lấy thông tin tóm tắt nhân viên theo ID (nội bộ, không kiểm tra actor).
     * Đầu vào / Annotation: {@code id} là ID nhân viên; {@code @Transactional(readOnly = true)}.
     * Xử lý & Kết quả: Tìm trong {@code employeeRepository}, ném {@code ResourceNotFoundException} nếu thiếu và chuyển đổi sang {@code EmployeeDTO}.
     */
    @Transactional(readOnly = true)
    public EmployeeDTO getEmployeeById(Long id) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên có mã: " + id));
        return convertToDTO(employee);
    }

    /**
     * Chức năng: Lấy thông tin chi tiết đầy đủ của nhân viên gồm cả địa chỉ, số CCCD và ngày nghỉ việc.
     * Đầu vào / Annotation: {@code id} là ID nhân viên; {@code @Transactional(readOnly = true)}.
     * Xử lý & Kết quả: Tìm nhân viên qua {@code employeeRepository}, sao chép các trường cơ bản từ {@code convertToDTO} sang {@code EmployeeDetailDTO} rồi bổ sung các trường chi tiết.
     */
    @Transactional(readOnly = true)
    public EmployeeDetailDTO getEmployeeDetailById(Long id) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên: " + id));
        EmployeeDetailDTO detail = new EmployeeDetailDTO();
        BeanUtils.copyProperties(convertToDTO(employee), detail);
        detail.setAddress(employee.getAddress());
        detail.setIdentityNumber(employee.getIdentityNumber());
        detail.setTerminationDate(employee.getTerminationDate());
        return detail;
    }

    /**
     * Chức năng: Tiếp nhận nhân viên mới, sinh mã nhân viên tự động và tạo phân công công tác ban đầu.
     * Đầu vào / Annotation: {@code requestDTO} chứa thông tin hồ sơ, phòng ban và chức vụ; {@code @Transactional} đảm bảo lưu đồng thời nhân viên và phân công.
     * Xử lý & Kết quả: Kiểm tra ngày sinh/ngày vào làm, khóa timeline, xác thực phòng ban/chức vụ còn hoạt động (không cho gán trực tiếp trưởng phòng), lưu qua {@code employeeRepository.saveAndFlush}, ghi nhận mã nhân viên vào {@code employeeCodes} và trả về {@code EmployeeDTO}.
     */
    @Transactional
    public EmployeeDTO addEmployee(EmployeeRequestDTO requestDTO) {
        validateEmployeeDates(requestDTO.getBirthDate(), requestDTO.getHireDate());
        validateHireDateForCreation(requestDTO.getHireDate());
        guard.lockTimeline();

        Department department = departmentRepository.findById(requestDTO.getDepartmentId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy phòng ban có ID: " + requestDTO.getDepartmentId()));
        Position position = positionRepository.findById(requestDTO.getPositionId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy chức vụ có ID: " + requestDTO.getPositionId()));

        // Chặn phân công vào phòng ban hoặc chức vụ đã ngừng hoạt động.
        if (!Boolean.TRUE.equals(department.getIsActive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không thể thêm nhân viên vào phòng ban đã ngừng hoạt động");
        }
        if (!Boolean.TRUE.equals(position.getIsActive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không thể phân công chức vụ đã ngừng hoạt động");
        }
        // Chức vụ trưởng phòng phải qua quy trình bổ nhiệm riêng để đảm bảo quy tắc mỗi phòng ban chỉ có 1 trưởng phòng.
        if (AssignmentGuardService.HEAD_CODE.equals(position.getPositionCode())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Tạo nhân viên với chức vụ thường, sau đó dùng API bổ nhiệm trưởng phòng");
        }

        Employee employee = new Employee();
        employee.setEmployeeCode(employeeCodes.next(position.getPositionCode()));
        employee.setFullName(requestDTO.getFullName().trim());
        employee.setBirthDate(requestDTO.getBirthDate());
        employee.setEmail(normalizeContactText(requestDTO.getEmail()));
        employee.setPhone(normalizeContactText(requestDTO.getPhone()));
        employee.setIdentityNumber(normalizeContactText(requestDTO.getIdentityNumber()));
        employee.setAddress(normalizeContactText(requestDTO.getAddress()));
        employee.setHireDate(requestDTO.getHireDate());
        employee.setEmploymentStatus(EmploymentStatus.DANG_LAM);
        employee.setCreatedAt(auditNow());

        EmployeeAssignment assignment = new EmployeeAssignment();
        assignment.setEmployee(employee);
        assignment.setDepartment(department);
        assignment.setPosition(position);
        assignment.setEffectiveFrom(requestDTO.getHireDate());
        assignment.setCreatedAt(auditNow());
        employee.getAssignments().add(assignment);

        Employee saved=employeeRepository.saveAndFlush(employee);
        employeeCodes.track(saved.getEmployeeId(),position.getPositionId());
        return convertToDTO(saved);
    }

    /**
     * Chức năng: Cập nhật từng phần (PATCH) thông tin liên hệ và giấy tờ tùy thân của nhân viên.
     * Đầu vào / Annotation: {@code id} (ID nhân viên) và {@code request} (các trường email, SĐT, địa chỉ, CCCD); {@code @Transactional}.
     * Xử lý & Kết quả: Khóa bản ghi bằng {@code findByIdForUpdate}, chỉ ghi đè các trường khác null, gọi {@code saveAndFlush} nếu có thay đổi và trả về {@code EmployeeDetailDTO}.
     */
    @Transactional
    public EmployeeDetailDTO patchEmployeeContact(Long id, EmployeeContactPatchDTO request) {
        Employee employee = employeeRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên: " + id));
        boolean supplied = false;
        if (request.getEmail() != null) {
            employee.setEmail(normalizeContactText(request.getEmail()));
            supplied = true;
        }
        if (request.getPhone() != null) {
            employee.setPhone(normalizeContactText(request.getPhone()));
            supplied = true;
        }
        if (request.getAddress() != null) {
            employee.setAddress(normalizeContactText(request.getAddress()));
            supplied = true;
        }
        if (request.getIdentityNumber() != null) {
            employee.setIdentityNumber(normalizeContactText(request.getIdentityNumber()));
            supplied = true;
        }
        if (supplied) {
            employee.setUpdatedAt(auditNow());
            employeeRepository.saveAndFlush(employee);
        }
        return getEmployeeDetailById(id);
    }

    /**
     * Keeps the original profile-update API without changing assignment or identity
     * data.
     */
    /**
     * Chức năng: Cập nhật thông tin hồ sơ cơ bản theo API cũ (không thay đổi phân công và số CCCD).
     * Đầu vào / Annotation: {@code id} và {@code requestDTO}; {@code @Transactional}.
     * Xử lý & Kết quả: Tìm nhân viên, kiểm tra ngày sinh/ngày vào làm, cập nhật họ tên, ngày sinh, email, SĐT rồi lưu qua {@code employeeRepository.save} và trả về {@code EmployeeDTO}.
     */
    @Transactional
    public EmployeeDTO updateEmployee(Long id, EmployeeRequestDTO requestDTO) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên có mã: " + id));
        validateEmployeeDates(requestDTO.getBirthDate(), employee.getHireDate());
        employee.setFullName(requestDTO.getFullName().trim());
        employee.setBirthDate(requestDTO.getBirthDate());
        employee.setEmail(normalizeContactText(requestDTO.getEmail()));
        employee.setPhone(normalizeContactText(requestDTO.getPhone()));
        employee.setUpdatedAt(auditNow());
        return convertToDTO(employeeRepository.save(employee));
    }

    /**
     * Chức năng: Cập nhật hồ sơ nhân viên theo DTO mở rộng (hỗ trợ cập nhật có chọn lọc CCCD, địa chỉ, SĐT).
     * Đầu vào / Annotation: {@code id} và {@code requestDTO}; {@code @Transactional}.
     * Xử lý & Kết quả: Kiểm tra ngày sinh hợp lệ, cập nhật các trường được cung cấp, lưu qua {@code employeeRepository.save} và trả về {@code EmployeeDTO}.
     */
    @Transactional
    public EmployeeDTO updateEmployee(Long id, EmployeeUpdateRequestDTO requestDTO) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên: " + id));
        validateEmployeeDates(requestDTO.getBirthDate(), employee.getHireDate());
        employee.setFullName(requestDTO.getFullName().trim());
        employee.setBirthDate(requestDTO.getBirthDate());
        if (requestDTO.getEmail()!=null) employee.setEmail(normalizeContactText(requestDTO.getEmail()));
        if (requestDTO.hasPhone()) employee.setPhone(normalizeContactText(requestDTO.getPhone()));
        if (requestDTO.getIdentityNumber()!=null) employee.setIdentityNumber(normalizeContactText(requestDTO.getIdentityNumber()));
        // Omission preserves the address for older PUT clients; an empty string clears it.
        if (requestDTO.getAddress() != null) employee.setAddress(normalizeContactText(requestDTO.getAddress()));
        employee.setUpdatedAt(auditNow());
        return convertToDTO(employeeRepository.save(employee));
    }

    /**
     * Chức năng: Xử lý cho nhân viên nghỉ việc (soft-delete nghiệp vụ), đóng phân công hiện tại và thu hồi tài khoản đăng nhập.
     * Đầu vào / Annotation: {@code id} là ID nhân viên; {@code @Transactional} bảo đảm khóa, cập nhật trạng thái và thu hồi quyền đồng bộ.
     * Xử lý & Kết quả: Khóa timeline và bản ghi nhân viên, kiểm tra ràng buộc nghỉ việc qua {@code EmploymentExitGuard}, xác nhận không đang giữ chức trưởng phòng, chốt {@code effectiveTo = terminationDate + 1} cho phân công hiện tại, chuyển trạng thái sang {@code DA_NGHI} và vô hiệu hóa tài khoản qua {@code AccountRepository}.
     */
    @Transactional
    public void deleteEmployee(Long id) {
        guard.lockTimeline();
        Employee employee = employeeRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên có ID: " + id));
        if (employee.getEmploymentStatus() == EmploymentStatus.DA_NGHI) {
            // Legacy retired employees must also lose access when this action is repeated.
            accountRepository.deactivateAndRevokeByEmployeeId(id);
            return;
        }

        LocalDate terminationDate = businessToday();
        // Kiểm tra các ràng buộc bàn giao (công, lương, hợp đồng, lịch làm việc, đơn phép) trước khi cho nghỉ.
        if(exitGuard!=null)exitGuard.check(id,terminationDate);
        List<EmployeeAssignment> currentAssignments = assignmentRepository.findCurrentAssignments(id, terminationDate);
        // Phải có đúng 1 phân công hiện tại và nhân viên không được đang giữ vị trí trưởng phòng.
        if (currentAssignments.size() != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nhân viên phải có đúng một phân công hiện tại");
        }
        EmployeeAssignment currentAssignment = currentAssignments.get(0);
        if (AssignmentGuardService.HEAD_CODE.equals(currentAssignment.getPosition().getPositionCode())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hãy kết thúc/thay trưởng phòng trước khi xử lý nghỉ việc");
        }
        if (terminationDate.isBefore(currentAssignment.getEffectiveFrom())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Ngày nghỉ việc không được trước ngày bắt đầu phân công");
        }

        // Đặt effectiveTo theo quy ước nửa mở [effectiveFrom, effectiveTo) là ngày sau ngày nghỉ việc.
        currentAssignment.setEffectiveTo(terminationDate.plusDays(1));
        currentAssignment.setUpdatedAt(auditNow());
        employee.setEmploymentStatus(EmploymentStatus.DA_NGHI);
        employee.setTerminationDate(terminationDate);
        employee.setUpdatedAt(auditNow());
        assignmentRepository.save(currentAssignment);
        employeeRepository.save(employee);

        // Flush employment changes before revoking access in the same transaction.
        accountRepository.deactivateAndRevokeByEmployeeId(id);
    }

    /**
     * Chức năng: Chuyển đổi entity {@code Employee} sang {@code EmployeeDTO} tại ngày nghiệp vụ hiện tại.
     * Đầu vào: {@code employee} là entity cần ánh xạ.
     * Xử lý & Kết quả: Gọi {@code convertToDTO(employee, businessToday())} và trả về {@code EmployeeDTO}.
     */
    private EmployeeDTO convertToDTO(Employee employee) {
        return convertToDTO(employee, businessToday());
    }

    /**
     * Chức năng: Chuyển đổi entity {@code Employee} sang {@code EmployeeDTO} tại một mốc ngày xác định.
     * Đầu vào: {@code employee} và {@code asOfDate} (ngày xét hiệu lực phân công).
     * Xử lý & Kết quả: Chọn phân công đang hiệu lực theo thứ tự {@code ASSIGNMENT_ORDER}, ánh xạ sang DTO và bổ sung tên phòng ban trước khi nghỉ nếu nhân viên đã {@code DA_NGHI}.
     */
    private EmployeeDTO convertToDTO(Employee employee, LocalDate asOfDate) {
        // Chọn phân công có hiệu lực tại asOfDate (nếu chồng lấn thì lấy bản mới nhất theo ASSIGNMENT_ORDER).
        EmployeeAssignment currentAssignment = employee.getAssignments() == null ? null
                : employee.getAssignments().stream()
                        .filter(assignment -> !assignment.getEffectiveFrom().isAfter(asOfDate)
                                && (assignment.getEffectiveTo() == null
                                        || assignment.getEffectiveTo().isAfter(asOfDate)))
                        .max(ASSIGNMENT_ORDER)
                        .orElse(null);
        EmployeeDTO dto = convertToSearchDTO(employee, currentAssignment);
        // Nếu nhân viên đã nghỉ việc, lưu tên phòng ban gần nhất trước ngày nghỉ để hiển thị trên UI.
        if (employee.getEmploymentStatus() == EmploymentStatus.DA_NGHI && employee.getTerminationDate() != null
                && employee.getAssignments() != null) {
            employee.getAssignments().stream()
                .filter(a -> !a.getEffectiveFrom().isAfter(employee.getTerminationDate()))
                .max(ASSIGNMENT_ORDER)
                .ifPresent(a -> dto.setPreviousDepartmentName(a.getDepartment().getDepartmentName()));
        }
        return dto;
    }

    /**
     * Chức năng: Ánh xạ thông tin nhân viên và một bản ghi phân công đã chọn sẵn sang {@code EmployeeDTO}.
     * Đầu vào: {@code employee} và {@code assignment} (có thể null).
     * Xử lý & Kết quả: Gán các trường cơ bản, phiên bản hồ sơ ({@code EmployeeWriteRules.version}), giới tính từ {@code EmployeeSupplement} và thông tin phòng ban/chức vụ hiện tại rồi trả về {@code EmployeeDTO}.
     */
    private EmployeeDTO convertToSearchDTO(Employee employee, EmployeeAssignment assignment) {
        EmployeeDTO dto = new EmployeeDTO();
        dto.setVersion(EmployeeWriteRules.version(employee));
        dto.setEmployeeId(employee.getEmployeeId());
        if(supplement!=null)dto.setGender(supplement.get(employee.getEmployeeId()));
        dto.setEmployeeCode(employee.getEmployeeCode());
        dto.setFullName(employee.getFullName());
        dto.setBirthDate(employee.getBirthDate());
        dto.setEmail(employee.getEmail());
        dto.setPhone(employee.getPhone());
        dto.setHireDate(employee.getHireDate());
        if (employee.getEmploymentStatus() != null) {
            dto.setEmploymentStatus(employee.getEmploymentStatus().name());
        }
        if (assignment != null) {
            dto.setCurrentDepartmentId(assignment.getDepartment().getDepartmentId());
            dto.setCurrentDepartmentName(assignment.getDepartment().getDepartmentName());
            dto.setCurrentPositionId(assignment.getPosition().getPositionId());
            dto.setCurrentPositionName(assignment.getPosition().getPositionName());
        }
        return dto;
    }

    /**
     * Chức năng: Chuẩn hóa chuỗi thông tin liên hệ (email, SĐT, địa chỉ, CCCD) trước khi lưu DB.
     * Đầu vào: {@code value} là chuỗi đầu vào.
     * Xử lý & Kết quả: Trả về {@code null} nếu null hoặc chỉ toàn khoảng trắng; ngược lại trả về chuỗi đã cắt khoảng trắng đầu/cuối.
     */
    private String normalizeContactText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ giữa ngày sinh và ngày vào làm của nhân viên.
     * Đầu vào: {@code birthDate} và {@code hireDate}.
     * Xử lý & Kết quả: Ném 400 BAD_REQUEST nếu thiếu ngày vào làm hoặc ngày sinh không đứng trước ngày vào làm.
     */
    private void validateEmployeeDates(LocalDate birthDate, LocalDate hireDate) {
        if (hireDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày vào làm không được để trống");
        }
        if (birthDate != null && !birthDate.isBefore(hireDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày sinh phải trước ngày vào làm");
        }
    }

    /**
     * Chức năng: Chặn tạo mới nhân viên có ngày vào làm nằm trong tương lai.
     * Đầu vào: {@code hireDate} là ngày vào làm dự kiến.
     * Xử lý & Kết quả: Nếu {@code hireDate} sau ngày nghiệp vụ hiện tại thì ném 400 BAD_REQUEST.
     */
    private void validateHireDateForCreation(LocalDate hireDate) {
        if (hireDate.isAfter(businessToday())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Chưa hỗ trợ tạo nhân viên có ngày vào làm trong tương lai");
        }
    }

}
