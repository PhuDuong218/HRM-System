package com.hrm.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.hrm.enums.EmploymentStatus;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.Employee;
import com.hrm.repository.EmployeeRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service điều phối nghiệp vụ cho nhân viên nghỉ việc kết hợp khóa dòng, lưu vết người sửa và ghi nhật ký audit.
 * {@code @Service} đăng ký bean tầng service trong Spring context.
 */
@Service
public class EmployeeTerminationAuditService {

    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;
    private final EmployeeAuditService auditService;
    private final AssignmentGuardService guard;

    /**
     * Chức năng: Khởi tạo service với các dependency phục vụ khóa dòng, xử lý nghỉ việc và ghi audit.
     * Đầu vào: {@code employeeRepository}, {@code employeeService}, {@code auditService} và {@code guard}.
     * Xử lý & Kết quả: Lưu các dependency vào trường final của service.
     */
    public EmployeeTerminationAuditService(
            EmployeeRepository employeeRepository,
            EmployeeService employeeService,
            EmployeeAuditService auditService,
            AssignmentGuardService guard) {

        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
        this.auditService = auditService;
        this.guard = guard;
    }

    /**
     * Chức năng: Thực hiện cho nhân viên nghỉ việc và từ chối nếu nhân viên đã nghỉ trước đó.
     * Đầu vào / Annotation: {@code employeeId} (ID nhân viên), {@code actorAccountId} (ID tài khoản thao tác); {@code @Transactional} bảo đảm toàn vẹn dữ liệu trong một giao dịch.
     * Xử lý & Kết quả: Gọi {@code terminateEmployee(..., true)} để xử lý nghỉ việc, thu hồi tài khoản và ghi audit.
     */
    @Transactional
    public void terminate(Long employeeId, Long actorAccountId) {
        terminateEmployee(employeeId, actorAccountId, true);
    }

    /**
     * Chức năng: Thực hiện cho nhân viên nghỉ việc theo chế độ idempotent (nếu đã nghỉ vẫn đảm bảo thu hồi tài khoản).
     * Đầu vào / Annotation: {@code employeeId}, {@code actorAccountId}; {@code @Transactional} quản lý giao dịch DB.
     * Xử lý & Kết quả: Gọi {@code terminateEmployee(..., false)} để xử lý hoặc thu hồi tài khoản lặp lại mà không ghi trùng audit.
     */
    @Transactional
    public void terminateIfActive(Long employeeId, Long actorAccountId) {
        terminateEmployee(employeeId, actorAccountId, false);
    }

    /**
     * Chức năng: Xử lý lõi quy trình nghỉ việc có khóa đồng thời, chụp snapshot trước/sau và ghi nhận audit.
     * Đầu vào: {@code employeeId}, {@code actorAccountId} và cờ {@code rejectRepeatedTermination} quyết định chặn hay cho phép gọi lặp.
     * Xử lý & Kết quả: Kiểm tra tài khoản thực hiện, khóa timeline qua {@code AssignmentGuardService}, khóa bản ghi bằng {@code findByIdForUpdate}, gọi {@code EmployeeService.deleteEmployee} rồi ghi audit qua {@code EmployeeAuditService}.
     */
    private void terminateEmployee(Long employeeId, Long actorAccountId, boolean rejectRepeatedTermination) {
        // Bắt buộc có ID tài khoản hợp lệ để lưu vết người thực hiện thay đổi.
        if (actorAccountId == null || actorAccountId <= 0) {
            throw new IllegalArgumentException(
                    "Phải xác định tài khoản thực hiện");
        }

        // Giữ đúng thứ tự khóa của các luồng thay đổi phân công.
        guard.lockTimeline();

        Employee employee = employeeRepository
                .findByIdForUpdate(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy nhân viên: " + employeeId));

        // Xử lý riêng trường hợp nhân viên đã ở trạng thái nghỉ việc tùy theo cờ rejectRepeatedTermination.
        if (employee.getEmploymentStatus() == EmploymentStatus.DA_NGHI) {
            if (rejectRepeatedTermination) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Nhân viên đã nghỉ việc");
            }
            // DELETE lặp lại vẫn thu hồi tài khoản, không đổi người sửa hoặc ghi audit nghỉ việc lần nữa.
            employeeService.deleteEmployee(employeeId);
            return;
        }

        Map<String, String> before = snapshot(employee);

        employee.setUpdatedBy(actorAccountId);

        // Dùng lại nghiệp vụ đang có, không viết lại quy tắc nghỉ việc.
        employeeService.deleteEmployee(employeeId);

        Map<String, String> after = snapshot(employee);

        auditService.recordTermination(
                actorAccountId,
                employeeId,
                before,
                after);
    }

    /**
     * Chức năng: Chụp ảnh trạng thái làm việc và ngày nghỉ việc của nhân viên phục vụ so sánh trước/sau trong audit log.
     * Đầu vào: {@code employee} là entity nhân viên.
     * Xử lý & Kết quả: Đưa {@code employmentStatus} và {@code terminationDate} vào {@code LinkedHashMap} và trả về.
     */
    private Map<String, String> snapshot(Employee employee) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put(
                "employmentStatus",
                employee.getEmploymentStatus() == null
                        ? null
                        : employee.getEmploymentStatus().name());

        data.put(
                "terminationDate",
                employee.getTerminationDate() == null
                        ? null
                        : employee.getTerminationDate().toString());

        return data;
    }
}
