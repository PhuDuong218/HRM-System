package com.hrm.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.hrm.dto.EmployeeDTO;
import com.hrm.dto.EmployeeRequestDTO;
import com.hrm.dto.EmployeeUpdateRequestDTO;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.Employee;
import com.hrm.repository.EmployeeRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service điều phối thao tác tạo mới và cập nhật hồ sơ nhân viên gắn liền với ghi nhật ký kiểm toán (audit log).
 * Đóng vai trò lớp bọc quanh {@code EmployeeService} để ghi nhận người thao tác, lưu thông tin bổ sung (giới tính)
 * và chụp snapshot dữ liệu trước/sau khi thay đổi.
 * - {@code @Service}: Đánh dấu tầng nghiệp vụ được Spring quản lý.
 */
@Service
public class EmployeeCreationAuditService {
    @org.springframework.beans.factory.annotation.Autowired private EmployeeSupplement supplement;

    private final EmployeeService employeeService;
    private final EmployeeRepository employeeRepository;
    private final EmployeeAuditService auditService;

    /**
     * Khởi tạo service với các thành phần xử lý nhân viên, repository khóa dữ liệu và service ghi audit log.
     */
    public EmployeeCreationAuditService(
            EmployeeService employeeService,
            EmployeeRepository employeeRepository,
            EmployeeAuditService auditService) {

        this.employeeService = employeeService;
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
    }

    /**
     * Chức năng: Tạo mới hồ sơ nhân viên và ghi nhận nhật ký tạo mới (audit creation).
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo tạo nhân viên, gán người tạo, lưu giới tính và ghi log trong một giao dịch;
     * nhận {@code request} (thông tin nhân viên mới) và {@code actorAccountId} (ID tài khoản tạo).
     * Xử lý & Kết quả: Gọi {@code employeeService.addEmployee}, khóa bản ghi để cập nhật {@code createdBy} cho nhân viên và phân công đầu tiên,
     * ghi log qua {@code auditService.recordCreation}, lưu thông tin bổ sung (nếu có) và trả về {@code EmployeeDTO}.
     */
    @Transactional
    public EmployeeDTO create(
            EmployeeRequestDTO request,
            Long actorAccountId) {

        // Bắt buộc xác định tài khoản thực hiện để truy vết người tạo hồ sơ và phân công ban đầu.
        if (actorAccountId == null || actorAccountId <= 0) {
            throw new IllegalArgumentException(
                    "Phải xác định tài khoản tạo nhân viên");
        }

        // Giữ lại toàn bộ kiểm tra và nghiệp vụ tạo đang có.
        EmployeeDTO result = employeeService.addEmployee(request);

        Employee employee = employeeRepository
                .findByIdForUpdate(result.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy nhân viên vừa tạo"));

        employee.setCreatedBy(actorAccountId);

        // Phân công ban đầu cũng được tạo bởi tài khoản này.
        employee.getAssignments().forEach(
                assignment -> assignment.setCreatedBy(actorAccountId));

        employeeRepository.flush();

        Map<String, String> after = snapshot(employee);

        after.put(
                "departmentId",
                text(result.getCurrentDepartmentId()));

        after.put(
                "positionId",
                text(result.getCurrentPositionId()));

        auditService.recordCreation(
                actorAccountId,
                employee.getEmployeeId(),
                after);

        // Lưu thêm thông tin bổ sung (giới tính) vào bảng supplement nếu thành phần này được kích hoạt.
        if(supplement!=null){supplement.save(result.getEmployeeId(),request.getGender(),actorAccountId,"Tạo/cập nhật thông tin hồ sơ");result.setGender(supplement.get(result.getEmployeeId()));}
        result.setVersion(EmployeeWriteRules.version(employee));
        return result;
    }

    /** Legacy PUT keeps an omitted address; profile/contact changes share the audit snapshot. */
    /**
     * Chức năng: Cập nhật thông tin hồ sơ nhân viên (luồng PUT) và ghi nhận lịch sử thay đổi.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} nhân viên, {@code request} và {@code actorAccountId}.
     * Xử lý & Kết quả: Khóa dòng nhân viên, kiểm tra version và chuẩn hóa dữ liệu qua {@code EmployeeWriteRules},
     * chụp snapshot trước khi sửa, gọi {@code employeeService.updateEmployee}, cập nhật giới tính và ghi audit qua {@code recordProfileUpdate}.
     */
    @Transactional
    public EmployeeDTO update(Long id, EmployeeUpdateRequestDTO request, Long actorAccountId) {
        // Bắt buộc có ID tài khoản người thao tác để lưu vào updatedBy và nhật ký audit.
        if (actorAccountId == null || actorAccountId <= 0) {
            throw new IllegalArgumentException("Phải xác định tài khoản cập nhật nhân viên");
        }
        Employee employee = employeeRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên: " + id));
        EmployeeWriteRules.requireVersion(employee,request.getVersion());
        request.setReason(EmployeeWriteRules.reason(request.getReason()));
        EmployeeWriteRules.requiredIfPresent(request.hasEmail(),request.getEmail(),"Email");
        EmployeeWriteRules.requiredIfPresent(request.hasAddress(),request.getAddress(),"Địa chỉ");
        EmployeeWriteRules.requiredIfPresent(request.hasIdentityNumber(),request.getIdentityNumber(),"CCCD/CMND");
        EmployeeWriteRules.identity(request.getIdentityNumber());
        Map<String, String> before = snapshot(employee);
        employee.setUpdatedBy(actorAccountId);
        EmployeeDTO result = employeeService.updateEmployee(id, request);
        employeeRepository.flush();
        if(supplement!=null){supplement.saveProfile(id,request.getGender(),actorAccountId,request.getReason());result.setGender(supplement.get(id));}
        auditService.recordProfileUpdate(actorAccountId, id, before, snapshot(employee),request.getReason());
        result.setVersion(EmployeeWriteRules.version(employee));
        return result;
    }

    /**
     * Chức năng: Chụp toàn bộ thông tin hồ sơ cơ bản, liên hệ và giới tính của nhân viên để phục vụ so sánh audit log.
     * Đầu vào: {@code employee} entity cần chụp dữ liệu.
     * Xử lý & Kết quả: Trả về {@code Map<String, String>} chứa các trường thông tin chính của nhân viên.
     */
    private Map<String, String> snapshot(Employee employee) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put("employeeCode", employee.getEmployeeCode());
        data.put("fullName", employee.getFullName());
        data.put("birthDate", text(employee.getBirthDate()));
        data.put("hireDate", text(employee.getHireDate()));

        data.put(
                "employmentStatus",
                text(employee.getEmploymentStatus()));

        data.put("email", employee.getEmail());
        data.put("phone", employee.getPhone());
        data.put("address", employee.getAddress());
        data.put("identityNumber", employee.getIdentityNumber());
        if(supplement!=null)data.put("gender",supplement.get(employee.getEmployeeId()));

        return data;
    }

    /**
     * Chức năng: Chuyển đổi an toàn giá trị đối tượng sang chuỗi ký tự để đưa vào bản chụp audit.
     * Đầu vào: {@code value} đối tượng cần chuyển đổi.
     * Xử lý & Kết quả: Trả về {@code null} nếu đầu vào rỗng, ngược lại gọi {@code toString()}.
     */
    private String text(Object value) {
        return value == null ? null : value.toString();
    }
}
