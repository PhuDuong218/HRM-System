package com.hrm.service;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;

import com.hrm.dto.EmployeeContactPatchDTO;
import com.hrm.dto.EmployeeDetailDTO;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.Employee;
import com.hrm.repository.EmployeeRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service quản lý cập nhật thông tin liên hệ nhân viên (email, số điện thoại, địa chỉ, CCCD/CMND).
 * Hỗ trợ hai luồng: quản lý/HR cập nhật cho nhân viên và nhân viên tự cập nhật thông tin cá nhân,
 * kèm kiểm tra version, khóa bản ghi (pessimistic lock) và ghi nhật ký thay đổi (audit log).
 * - {@code @Service}: Đánh dấu tầng xử lý nghiệp vụ được Spring quản lý.
 */
@Service
public class EmployeeContactService {

    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;
    private final DepartmentHeadAccessService accessService;
    private final EmployeeAuditService auditService;

    /**
     * Khởi tạo service với các dependency phục vụ truy vấn nhân viên, kiểm tra quyền và ghi audit log.
     */
    public EmployeeContactService(
            EmployeeRepository employeeRepository,
            EmployeeService employeeService,
            DepartmentHeadAccessService accessService,
            EmployeeAuditService auditService) {

        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
        this.accessService = accessService;
        this.auditService = auditService;
    }

    /**
     * Chức năng: Cập nhật thông tin liên hệ của nhân viên theo yêu cầu từ quản lý/HR.
     * Đầu vào / Annotation: {@code @Transactional} gói toàn bộ kiểm tra, cập nhật và ghi log trong một giao dịch;
     * nhận {@code employeeId}, {@code request} (các trường cần sửa) và {@code principal} (người đăng nhập).
     * Xử lý & Kết quả: Xác thực quyền quản lý qua {@code accessService.requireManager}, gọi {@code updateContact} và trả về {@code EmployeeDetailDTO}.
     */
    @Transactional
    public EmployeeDetailDTO patchContact(
            Long employeeId,
            EmployeeContactPatchDTO request,
            Principal principal) {

        // ID tài khoản được xác định từ đăng nhập phía server.
        Long actorAccountId = accessService.requireManager(principal);

        return updateContact(employeeId, request, actorAccountId);
    }

    /**
     * Chức năng: Cho phép nhân viên tự cập nhật thông tin liên hệ cá nhân (email, SĐT, địa chỉ).
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code actor} (tài khoản đã xác thực) và {@code request}.
     * Xử lý & Kết quả: Kiểm tra vai trò hợp lệ, chặn hành vi tự sửa số CCCD/CMND và gọi {@code updateContact} để lưu thay đổi.
     */
    @Transactional
    public void updateOwnContact(com.hrm.security.AuthenticatedAccount actor, EmployeeContactPatchDTO request) {
        // Chỉ cho phép tài khoản có gắn hồ sơ nhân viên và thuộc vai trò hợp lệ tự cập nhật.
        if (actor == null || actor.employeeId() == null || !java.util.Set.of("ADMIN", "HR", "EMPLOYEE").contains(actor.roleCode()))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        // Ngăn nhân viên tự ý thay đổi số CCCD/CMND để đảm bảo tính pháp lý hồ sơ.
        if (request.getIdentityNumber() != null)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Không được tự sửa CCCD");
        updateContact(actor.employeeId(), request, actor.accountId());
    }

    /**
     * Chức năng: Thực hiện quy trình cập nhật thông tin liên hệ kèm khóa bi quan và ghi nhật ký thay đổi.
     * Đầu vào: {@code employeeId}, {@code request} chứa dữ liệu mới và {@code actorAccountId} thực hiện thao tác.
     * Xử lý & Kết quả: Khóa dòng nhân viên qua {@code findByIdForUpdate}, kiểm tra version và ràng buộc qua {@code EmployeeWriteRules},
     * bỏ qua nếu dữ liệu không đổi, ngược lại gọi {@code employeeService.patchEmployeeContact} và ghi audit log.
     */
    private EmployeeDetailDTO updateContact(Long employeeId, EmployeeContactPatchDTO request, Long actorAccountId) {
        Employee employee = employeeRepository
                .findByIdForUpdate(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy nhân viên: " + employeeId));

        Map<String, String> before = snapshot(employee);
        EmployeeWriteRules.requireVersion(employee,request.getVersion());
        request.setReason(EmployeeWriteRules.reason(request.getReason()));
        EmployeeWriteRules.requiredIfPresent(request.hasEmail(),request.getEmail(),"Email");
        EmployeeWriteRules.requiredIfPresent(request.hasAddress(),request.getAddress(),"Địa chỉ");
        EmployeeWriteRules.requiredIfPresent(request.hasIdentityNumber(),request.getIdentityNumber(),"CCCD/CMND");
        EmployeeWriteRules.identity(request.getIdentityNumber());

        // Tính dữ liệu dự kiến sau cập nhật để phát hiện request không đổi gì.
        Map<String, String> proposed = new LinkedHashMap<>(before);

        putIfSupplied(proposed, "email", request.getEmail());
        putIfSupplied(proposed, "phone", request.getPhone());
        putIfSupplied(proposed, "address", request.getAddress());
        putIfSupplied(
                proposed, "identityNumber", request.getIdentityNumber());

        // Nếu dữ liệu dự kiến hoàn toàn giống hiện tại thì trả về ngay, không cập nhật hay ghi audit dư thừa.
        if (before.equals(proposed)) {
            return employeeService.getEmployeeDetailById(employeeId);
        }

        employee.setUpdatedBy(actorAccountId);

        EmployeeDetailDTO result =
                employeeService.patchEmployeeContact(employeeId, request);

        // Chụp dữ liệu thực tế sau khi service cập nhật.
        Map<String, String> after = snapshot(employee);

        auditService.recordContactUpdate(actorAccountId,employeeId,before,after,request.getReason());

        return result;
    }

    /**
     * Chức năng: Chụp lại trạng thái các trường thông tin liên hệ hiện tại của nhân viên để đối chiếu trước/sau khi sửa.
     * Đầu vào: {@code employee} entity cần lấy dữ liệu.
     * Xử lý & Kết quả: Trả về {@code Map<String, String>} gồm email, phone, address và identityNumber.
     */
    private Map<String, String> snapshot(Employee employee) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put("email", employee.getEmail());
        data.put("phone", employee.getPhone());
        data.put("address", employee.getAddress());
        data.put("identityNumber", employee.getIdentityNumber());

        return data;
    }

    /**
     * Chức năng: Đưa giá trị mới vào bản chụp dự kiến nếu người dùng có truyền trường tương ứng trong request.
     * Đầu vào: {@code data} (map đích), {@code field} (tên trường) và {@code value} (giá trị mới).
     * Xử lý & Kết quả: Nếu {@code value != null}, chuẩn hóa chuỗi trắng thành {@code null} hoặc cắt khoảng trắng hai đầu rồi cập nhật map.
     */
    private void putIfSupplied(
            Map<String, String> data,
            String field,
            String value) {

        if (value != null) {
            data.put(field, value.isBlank() ? null : value.trim());
        }
    }
}
