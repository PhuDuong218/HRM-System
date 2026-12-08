package com.hrm.repository;

import java.time.LocalDate;
import java.util.*;
import com.hrm.enums.*;
import com.hrm.model.EmployeeDecision;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/**
 * Repository quản lý dữ liệu quyết định nhân sự ({@link EmployeeDecision}) như khen thưởng, kỷ luật, điều chỉnh lương.
 * Kế thừa {@link JpaRepository} để hỗ trợ tra cứu, khóa bi quan khi duyệt và lọc quyết định ảnh hưởng kỳ lương.
 */
public interface EmployeeDecisionRepository extends JpaRepository<EmployeeDecision,Long> {
    /**
     * Chức năng: Lấy danh sách quyết định của một nhân viên theo trạng thái phê duyệt có phân trang.
     * Đầu vào: {@code employeeId} (mã nhân viên), {@code approvalStatus} (trạng thái duyệt), {@code pageable} (thông tin phân trang).
     * Xử lý & Kết quả: Spring Data JPA tự sinh truy vấn từ tên phương thức và trả về {@link Page} các {@link EmployeeDecision}.
     */
    Page<EmployeeDecision> findByEmployee_EmployeeIdAndApprovalStatus(
            Long employeeId, DecisionApprovalStatus approvalStatus, Pageable pageable);

    /**
     * Chức năng: Kiểm tra số quyết định đã tồn tại trong hệ thống hay chưa để tránh trùng lặp.
     * Đầu vào: {@code number} (số quyết định cần kiểm tra).
     * Xử lý & Kết quả: Truy vấn tồn tại theo trường {@code decisionNumber}, trả về {@code true} nếu đã có hoặc {@code false} nếu chưa.
     */
    boolean existsByDecisionNumber(String number);
    /**
     * Chức năng: Lấy mã nhân viên gắn với một quyết định cụ thể phục vụ kiểm tra quyền truy cập dữ liệu.
     * Đầu vào: {@code id} (mã quyết định), truyền qua {@code @Param}.
     * Xử lý & Kết quả: Dùng {@code @Query} chỉ select cột {@code employeeId}, trả về {@link Optional} chứa mã nhân viên nếu tìm thấy.
     */
    @Query("select d.employee.employeeId from EmployeeDecision d where d.decisionId=:id")
    Optional<Long> findEmployeeIdById(@Param("id") Long id);

    /**
     * Chức năng: Lấy chi tiết quyết định nhân sự kèm khóa ghi bi quan để xử lý phê duyệt/hủy an toàn.
     * Đầu vào: {@code id} (mã quyết định qua {@code @Param}); dùng {@code @Lock(LockModeType.PESSIMISTIC_WRITE)} và {@code @Query}.
     * Xử lý & Kết quả: Khóa bản ghi trong transaction nhằm tránh xung đột cập nhật đồng thời, trả về {@link Optional} {@link EmployeeDecision}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from EmployeeDecision d where d.decisionId=:id")
    Optional<EmployeeDecision> findByIdForUpdate(@Param("id") Long id);

    /**
     * Chức năng: Tìm kiếm toàn bộ quyết định nhân sự có lọc tùy chọn theo nhân viên và trạng thái duyệt.
     * Đầu vào: {@code employeeId} (có thể null), {@code status} (trạng thái duyệt, có thể null), {@code pageable} (phân trang); dùng {@code @Query} và {@code @Param}.
     * Xử lý & Kết quả: Bỏ qua điều kiện lọc nếu tham số null, trả về {@link Page} các {@link EmployeeDecision} phù hợp.
     */
    @Query("""
        select d from EmployeeDecision d
        where (:employeeId is null or d.employee.employeeId=:employeeId)
          and (:status is null or d.approvalStatus=:status)
        """)
    Page<EmployeeDecision> search(@Param("employeeId") Long employeeId,
        @Param("status") DecisionApprovalStatus status, Pageable pageable);

    /**
     * Chức năng: Tìm kiếm quyết định nhân sự trong phạm vi danh sách nhân viên được phép quản lý.
     * Đầu vào: {@code employeeId}, {@code status}, {@code allowedEmployeeIds} (tập mã nhân viên trong phạm vi quyền), {@code pageable}; dùng {@code @Query} và {@code @Param}.
     * Xử lý & Kết quả: Giới hạn kết quả theo {@code allowedEmployeeIds} để đảm bảo phân quyền dữ liệu, trả về {@link Page} {@link EmployeeDecision}.
     */
    @Query("""
        select d from EmployeeDecision d
        where (:employeeId is null or d.employee.employeeId=:employeeId)
          and (:status is null or d.approvalStatus=:status)
          and d.employee.employeeId in :allowedEmployeeIds
        """)
    Page<EmployeeDecision> searchScoped(@Param("employeeId") Long employeeId,
        @Param("status") DecisionApprovalStatus status,
        @Param("allowedEmployeeIds") List<Long> allowedEmployeeIds, Pageable pageable);

    /**
     * Chức năng: Lấy các quyết định đã duyệt có tác động đến bảng lương trong khoảng ngày áp dụng của một nhân viên.
     * Đầu vào: {@code employeeId}, {@code status} (trạng thái đã duyệt), {@code noneEffect} (loại trừ mức không ảnh hưởng lương), {@code from}, {@code to}; dùng {@code @Query} và {@code @Param}.
     * Xử lý & Kết quả: Lọc quyết định thuộc kỳ lương và sắp xếp theo {@code applyDate}, {@code decisionId}, trả về danh sách {@link EmployeeDecision}.
     */
    @Query("""
        select d from EmployeeDecision d
        where d.employee.employeeId=:employeeId and d.approvalStatus=:status
          and d.payrollEffect<>:noneEffect and d.applyDate between :fromDate and :toDate
        order by d.applyDate,d.decisionId
        """)
    List<EmployeeDecision> findPayrollCandidates(@Param("employeeId") Long employeeId,
        @Param("status") DecisionApprovalStatus status,
        @Param("noneEffect") DecisionPayrollEffect noneEffect,
        @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to);
}
