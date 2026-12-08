
package com.hrm.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hrm.dto.LeaveEntitlementDTO;
import com.hrm.dto.LeaveEntitlementRequestDTO;
import com.hrm.enums.EmploymentStatus;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.Employee;
import com.hrm.model.LeaveEntitlement;
import com.hrm.model.LeaveType;
import com.hrm.repository.EmployeeRepository;
import com.hrm.repository.LeaveEntitlementRepository;
import com.hrm.repository.LeaveTypeRepository;
import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
/**
 * Service quản lý hạn mức nghỉ phép (Leave Entitlement) của nhân viên trong hệ thống HRM.
 * Annotation @Service đăng ký bean tầng nghiệp vụ; hỗ trợ tra cứu phân trang (tự động giới hạn theo phạm vi phòng ban nếu là HR),
 * xem chi tiết, cấp mới và cập nhật hạn mức phép với khóa bi quan trên bản ghi nhân viên để tránh cấp trùng kỳ.
 */
@Service
public class LeaveEntitlementService {
    @org.springframework.beans.factory.annotation.Autowired private PersonnelScopeService personnelScope;


    private final LeaveEntitlementRepository entitlementRepository;
    private final EmployeeRepository employeeRepository;
    private final LeaveTypeRepository leaveTypeRepository;

    /**
     * Khởi tạo service quản lý hạn mức nghỉ phép với các repository của hạn mức, nhân viên và loại nghỉ.
     */
    public LeaveEntitlementService(
            LeaveEntitlementRepository entitlementRepository,
            EmployeeRepository employeeRepository,
            LeaveTypeRepository leaveTypeRepository) {

        this.entitlementRepository = entitlementRepository;
        this.employeeRepository = employeeRepository;
        this.leaveTypeRepository = leaveTypeRepository;
    }

    
/**
 * Chức năng: Tìm kiếm và phân trang danh sách hạn mức nghỉ phép theo bộ lọc nhân viên, loại nghỉ và khoảng thời gian.
 * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code employeeId}, {@code leaveTypeId}, {@code fromDate}, {@code toDate}, {@code page}, {@code size}.
 * Xử lý & Kết quả: Kiểm tra hợp lệ phân trang và ngày lọc, sắp xếp kỳ mới nhất trước; nếu tài khoản là HR sẽ gọi
 * {@code entitlementRepository.searchEntitlementsScoped} theo phạm vi phòng ban, ngược lại gọi {@code searchEntitlements} và trả về {@code Page<LeaveEntitlementDTO>}.
 */
@Transactional(readOnly = true)
public Page<LeaveEntitlementDTO> getAllEntitlements(
        Long employeeId,
        Long leaveTypeId,
        LocalDate fromDate,
        LocalDate toDate,
        int page,
        int size) {

    // 1. Kiểm tra tham số phân trang
    if (page < 0 || size < 1 || size > 100) {
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "page phải >= 0 và size phải từ 1 đến 100"
        );
    }

    // 2. Kiểm tra khoảng thời gian tìm kiếm
    if (fromDate != null && toDate != null
            && !fromDate.isBefore(toDate)) {
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "fromDate phải trước toDate"
        );
    }

    // 3. Sắp xếp kỳ mới nhất trước
    Sort sort = Sort.by(
            Sort.Order.desc("periodStart"),
            Sort.Order.desc("entitlementId")
    );

    // 4. Tạo thông tin phân trang
    PageRequest pageable = PageRequest.of(page, size, sort);

    // 5. Truy vấn Repository và chuyển Entity sang DTO
    if(PersonnelScopeService.isHr()) return entitlementRepository.searchEntitlementsScoped(employeeId,leaveTypeId,fromDate,toDate,personnelScope.employees(),pageable).map(this::toDTO);
    return entitlementRepository.searchEntitlements(
            employeeId,
            leaveTypeId,
            fromDate,
            toDate,
            pageable
    ).map(this::toDTO);
}


    // 1. Lấy danh sách hạn mức theo nhân viên
    /**
     * Chức năng: Lấy toàn bộ danh sách hạn mức nghỉ phép của một nhân viên.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code employeeId}.
     * Xử lý & Kết quả: Kiểm tra nhân viên tồn tại qua {@code employeeRepository.existsById}, truy vấn {@code entitlementRepository.findByEmployeeId} và chuyển sang DTO.
     */
    @Transactional(readOnly = true)
    public List<LeaveEntitlementDTO> getByEmployeeId(Long employeeId) {

        if (!employeeRepository.existsById(employeeId)) {
            throw new ResourceNotFoundException(
                    "Không tìm thấy nhân viên: " + employeeId
            );
        }

        return entitlementRepository.findByEmployeeId(employeeId)
                .stream()
                .map(this::toDTO)
                .toList();
    }

    // 2. Lấy chi tiết hạn mức
    /**
     * Chức năng: Lấy thông tin chi tiết một bản ghi hạn mức nghỉ phép theo ID.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận mã hạn mức {@code id}.
     * Xử lý & Kết quả: Gọi {@code findRequired(id)} và ánh xạ sang {@code LeaveEntitlementDTO}.
     */
    @Transactional(readOnly = true)
    public LeaveEntitlementDTO getById(Long id) {
        return toDTO(findRequired(id));
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách hạn mức nghỉ phép hiện có (không phân trang).
     * Xử lý & Kết quả: Truy vấn {@code entitlementRepository.findAll()} và chuyển đổi sang danh sách {@code LeaveEntitlementDTO}.
     */
    public List<LeaveEntitlementDTO> getAll() {
        return entitlementRepository.findAll()
                .stream()
                .map(this::toDTO)
                .toList();
    }

    // 3. Cấp hạn mức nghỉ mới
    /**
     * Chức năng: Cấp mới hạn mức nghỉ phép cho nhân viên theo loại nghỉ và kỳ hiệu lực.
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo đồng bộ khi khóa nhân viên và lưu DB; nhận {@code LeaveEntitlementRequestDTO}.
     * Xử lý & Kết quả: Kiểm tra kỳ hợp lệ, khóa dòng nhân viên ({@code requiredLockedEmployee}), kiểm tra nhân viên đang làm việc ({@code DANG_LAM}),
     * loại nghỉ đang hoạt động và không trùng kỳ ({@code existsOverlappingPeriod}), lưu {@code LeaveEntitlement} và trả về DTO.
     */
    @Transactional
    public LeaveEntitlementDTO addLeaveEntitlement(
            LeaveEntitlementRequestDTO request) {

        validatePeriod(request);

        Employee employee = requiredLockedEmployee(
                request.getEmployeeId()
        );

        if (employee.getEmploymentStatus() != EmploymentStatus.DANG_LAM) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Không thể cấp hạn mức cho nhân viên đã nghỉ việc"
            );
        }

        LeaveType leaveType = requiredActiveLeaveType(
                request.getLeaveTypeId()
        );

        // Kiểm tra trùng khoảng thời gian
        boolean overlapping = entitlementRepository.existsOverlappingPeriod(
                request.getEmployeeId(),
                request.getLeaveTypeId(),
                request.getPeriodStart(),
                request.getPeriodEnd()
        );

        if (overlapping) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Hạn mức nghỉ bị trùng khoảng thời gian"
            );
        }

        LeaveEntitlement entitlement = new LeaveEntitlement();

        entitlement.setEmployee(employee);
        entitlement.setLeaveType(leaveType);
        entitlement.setPeriodStart(request.getPeriodStart());
        entitlement.setPeriodEnd(request.getPeriodEnd());
        entitlement.setEntitledHours(request.getEntitledHours());
        entitlement.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));

        return toDTO(entitlementRepository.saveAndFlush(entitlement));
    }

    // 4. Cập nhật hạn mức nghỉ
    /**
     * Chức năng: Cập nhật khoảng thời gian kỳ và số giờ phép của một bản ghi hạn mức đã tồn tại.
     * Đầu vào / Annotation: {@code @Transactional}; nhận mã hạn mức {@code id} và dữ liệu cập nhật {@code request}.
     * Xử lý & Kết quả: Khóa nhân viên sở hữu bản ghi, chặn thay đổi nhân viên hoặc loại nghỉ lịch sử, kiểm tra không chồng lấn với các kỳ khác cùng loại,
     * lưu thay đổi qua {@code entitlementRepository.saveAndFlush} và trả về {@code LeaveEntitlementDTO}.
     */
    @Transactional
    public LeaveEntitlementDTO updateLeaveEntitlement(
            Long id,
            LeaveEntitlementRequestDTO request) {

        validatePeriod(request);

        LeaveEntitlement entitlement = findRequired(id);

        Long employeeId = entitlement.getEmployee().getEmployeeId();
        requiredLockedEmployee(employeeId);

        // Không cho chuyển hạn mức sang nhân viên khác
        if (!employeeId.equals(request.getEmployeeId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Không được thay đổi nhân viên của hạn mức"
            );
        }

        // Không cho đổi loại nghỉ của bản ghi lịch sử
        if (!entitlement.getLeaveType().getLeaveTypeId()
                .equals(request.getLeaveTypeId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Không được thay đổi loại nghỉ của hạn mức"
            );
        }

        // Kiểm tra các hạn mức khác, bỏ qua chính bản ghi đang sửa
        boolean overlapping = entitlementRepository
                .findByEmployeeId(employeeId)
                .stream()
                .filter(other ->
                        !other.getEntitlementId().equals(id)
                        && other.getLeaveType().getLeaveTypeId()
                                .equals(request.getLeaveTypeId())
                )
                .anyMatch(other ->
                        other.getPeriodStart().isBefore(request.getPeriodEnd())
                        && other.getPeriodEnd().isAfter(request.getPeriodStart())
                );

        if (overlapping) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Khoảng thời gian cập nhật bị trùng hạn mức khác"
            );
        }

        entitlement.setPeriodStart(request.getPeriodStart());
        entitlement.setPeriodEnd(request.getPeriodEnd());
        entitlement.setEntitledHours(request.getEntitledHours());
        entitlement.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));

        return toDTO(entitlementRepository.saveAndFlush(entitlement));
    }

    // 5. Kiểm tra ngày bắt đầu và kết thúc
    /**
     * Chức năng: Xác thực ngày bắt đầu kỳ phải đứng trước ngày kết thúc kỳ.
     * Xử lý & Kết quả: Ném BAD_REQUEST nếu {@code periodStart} không trước {@code periodEnd}.
     */
    private void validatePeriod(LeaveEntitlementRequestDTO request) {

        if (!request.getPeriodStart().isBefore(request.getPeriodEnd())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ngày bắt đầu phải trước ngày kết thúc kỳ"
            );
        }
    }

    // 6. Tìm và khóa nhân viên
    /**
     * Chức năng: Tìm và khóa bản ghi nhân viên (FOR UPDATE) nhằm đồng bộ các thao tác cấp/sửa hạn mức đồng thời.
     * Xử lý & Kết quả: Gọi {@code employeeRepository.findByIdForUpdate}; ném {@code ResourceNotFoundException} nếu không thấy.
     */
    private Employee requiredLockedEmployee(Long employeeId) {

        return employeeRepository.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy nhân viên: " + employeeId
                ));
    }

    // 7. Kiểm tra loại nghỉ còn hoạt động
    /**
     * Chức năng: Lấy thông tin loại nghỉ và đảm bảo loại nghỉ đang ở trạng thái hoạt động.
     * Xử lý & Kết quả: Truy vấn {@code leaveTypeRepository.findById}; ném {@code ResourceNotFoundException} hoặc CONFLICT nếu đã ngừng hoạt động.
     */
    private LeaveType requiredActiveLeaveType(Long leaveTypeId) {

        LeaveType leaveType = leaveTypeRepository.findById(leaveTypeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy loại nghỉ: " + leaveTypeId
                ));

        if (!Boolean.TRUE.equals(leaveType.getIsActive())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Loại nghỉ đã ngừng hoạt động"
            );
        }

        return leaveType;
    }

    // 8. Tìm hạn mức theo ID
    /**
     * Chức năng: Tìm bản ghi hạn mức nghỉ phép theo ID, ném ngoại lệ nếu không tồn tại.
     * Xử lý & Kết quả: Truy vấn {@code entitlementRepository.findById}; ném {@code ResourceNotFoundException} nếu không có.
     */
    private LeaveEntitlement findRequired(Long id) {

        return entitlementRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy hạn mức nghỉ: " + id
                ));
    }

    // 9. Chuyển Entity sang DTO
    /**
     * Chức năng: Chuyển đổi entity {@code LeaveEntitlement} sang {@code LeaveEntitlementDTO} trả về tầng Controller.
     */
    private LeaveEntitlementDTO toDTO(LeaveEntitlement entitlement) {

        return new LeaveEntitlementDTO(
                entitlement.getEntitlementId(),
                entitlement.getEmployee().getEmployeeId(),
                entitlement.getEmployee().getFullName(),
                entitlement.getLeaveType().getLeaveTypeId(),
                entitlement.getLeaveType().getTypeName(),
                entitlement.getPeriodStart(),
                entitlement.getPeriodEnd(),
                entitlement.getEntitledHours()
        );
    }
}
