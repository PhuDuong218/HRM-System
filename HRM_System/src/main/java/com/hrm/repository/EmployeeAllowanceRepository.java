package com.hrm.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import com.hrm.model.EmployeeAllowance;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/**
 * Repository quản lý các khoản phụ cấp gán cho từng nhân viên ({@link EmployeeAllowance}),
 * hỗ trợ kiểm tra trùng giai đoạn áp dụng và truy xuất phụ cấp theo kỳ lương.
 */
public interface EmployeeAllowanceRepository extends JpaRepository<EmployeeAllowance, Long> {
    /**
     * Chức năng: Lấy danh sách phụ cấp của một nhân viên, sắp xếp tăng dần theo ngày bắt đầu hiệu lực.
     * Đầu vào: {@code @EntityGraph} tải sẵn {@code allowanceType} để tránh truy vấn N+1; tham số {@code employeeId}.
     * Kết quả: Danh sách {@link EmployeeAllowance} của nhân viên.
     */
    @EntityGraph(attributePaths = { "allowanceType" })
    List<EmployeeAllowance> findByEmployee_EmployeeIdOrderByEffectiveFromAsc(Long employeeId);

    /**
     * Chức năng: Tìm một khoản phụ cấp theo ID và xác minh thuộc đúng nhân viên chỉ định.
     * Đầu vào: {@code id} (employeeAllowanceId) và {@code employeeId}.
     * Kết quả: {@link Optional} chứa {@link EmployeeAllowance} nếu khớp.
     */
    Optional<EmployeeAllowance> findByEmployeeAllowanceIdAndEmployee_EmployeeId(Long id, Long employeeId);

    /**
     * Chức năng: Đếm số khoản phụ cấp cùng loại của nhân viên bị chồng chéo khoảng thời gian hiệu lực.
     * Đầu vào: {@code @Query} lọc theo {@code employeeId}, {@code typeId}, khoảng [{@code from}, {@code to}] và loại trừ {@code exceptId} khi cập nhật.
     * Kết quả: Số lượng khoản phụ cấp bị trùng thời gian.
     */
    @Query("""
            select count(a) from EmployeeAllowance a
            where a.employee.employeeId=:employeeId and a.allowanceType.allowanceTypeId=:typeId
              and (:exceptId is null or a.employeeAllowanceId<>:exceptId)
              and (a.effectiveTo is null or a.effectiveTo>=:fromDate)
              and (:toDate is null or a.effectiveFrom<=:toDate)
            """)
    long countOverlapping(@Param("employeeId") Long employeeId, @Param("typeId") Long typeId,
            @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to, @Param("exceptId") Long exceptId);

    /**
     * Chức năng: Lấy các khoản phụ cấp của nhân viên có hiệu lực giao với khoảng thời gian tính lương.
     * Đầu vào: {@code @EntityGraph} tải sẵn {@code allowanceType}; {@code @Query} lọc theo {@code employeeId}, [{@code from}, {@code to}]
     * và sắp xếp theo loại phụ cấp, ngày hiệu lực, ID.
     * Kết quả: Danh sách {@link EmployeeAllowance} áp dụng trong kỳ.
     */
    @EntityGraph(attributePaths = { "allowanceType" })
    @Query("""
            select a from EmployeeAllowance a where a.employee.employeeId=:employeeId
              and a.effectiveFrom<=:toDate and (a.effectiveTo is null or a.effectiveTo>=:fromDate)
            order by a.allowanceType.allowanceTypeId,a.effectiveFrom,a.employeeAllowanceId
            """)
    List<EmployeeAllowance> findIntersecting(@Param("employeeId") Long employeeId,
            @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to);
}