
package com.hrm.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.hrm.model.LeaveEntitlement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
/**
 * Repository JPA quản lý hạn mức/quỹ ngày phép của nhân viên ({@link LeaveEntitlement}),
 * kế thừa {@link JpaRepository} để cung cấp CRUD và các truy vấn kiểm tra trùng kỳ phép, tìm kiếm phân trang theo phạm vi quyền.
 */
public interface LeaveEntitlementRepository
        extends JpaRepository<LeaveEntitlement, Long> {

    /**
     * Chức năng: Lấy toàn bộ danh sách quỹ phép của một nhân viên, sắp xếp theo kỳ bắt đầu mới nhất.
     * Đầu vào: {@code @Param("employeeId")} là ID nhân viên cần tra cứu.
     * Xử lý & Kết quả: Dùng {@code @Query} JPQL kết hợp {@code JOIN FETCH} tải sẵn {@code employee} và {@code leaveType} (tránh N+1 query), trả về {@code List<LeaveEntitlement>}.
     */
    @Query("""
        SELECT le
        FROM LeaveEntitlement le
        JOIN FETCH le.employee
        JOIN FETCH le.leaveType
        WHERE le.employee.employeeId = :employeeId
        ORDER BY le.periodStart DESC
        """)
    List<LeaveEntitlement> findByEmployeeId(
            @Param("employeeId") Long employeeId);

    /**
     * Chức năng: Kiểm tra nhân viên đã có quỹ phép cùng loại bị giao nhau về thời gian với khoảng {@code [periodStart, periodEnd)} hay chưa.
     * Đầu vào: {@code @Param} gồm {@code employeeId}, {@code leaveTypeId}, {@code periodStart}, {@code periodEnd}.
     * Xử lý & Kết quả: Dùng {@code @Query} JPQL kiểm tra điều kiện chồng lấn khoảng ngày, trả về {@code boolean}.
     */
    @Query("""
        SELECT CASE WHEN COUNT(le) > 0
                    THEN true ELSE false END
        FROM LeaveEntitlement le
        WHERE le.employee.employeeId = :employeeId
        AND le.leaveType.leaveTypeId = :leaveTypeId
        AND le.periodStart < :periodEnd
        AND le.periodEnd > :periodStart
        """)
    boolean existsOverlappingPeriod(
            @Param("employeeId") Long employeeId,
            @Param("leaveTypeId") Long leaveTypeId,
            @Param("periodStart") LocalDate periodStart,
            @Param("periodEnd") LocalDate periodEnd);

    
    /**
     * Chức năng: Tìm kiếm và lọc quỹ phép có phân trang trên toàn hệ thống theo nhân viên, loại phép và khoảng thời gian.
     * Đầu vào: Các {@code @Param} lọc tùy chọn ({@code employeeId}, {@code leaveTypeId}, {@code fromDate}, {@code toDate}) và {@link Pageable}.
     * Xử lý & Kết quả: Dùng {@code @Query} có {@code JOIN FETCH} kèm {@code countQuery} tách riêng để phân trang chính xác, trả về {@code Page<LeaveEntitlement>}.
     */
@Query(
    value = """
        SELECT le
        FROM LeaveEntitlement le
        JOIN FETCH le.employee
        JOIN FETCH le.leaveType
        WHERE (:employeeId IS NULL
               OR le.employee.employeeId = :employeeId)
          AND (:leaveTypeId IS NULL
               OR le.leaveType.leaveTypeId = :leaveTypeId)
          AND (:fromDate IS NULL
               OR le.periodEnd > :fromDate)
          AND (:toDate IS NULL
               OR le.periodStart < :toDate)
        """,
    countQuery = """
        SELECT COUNT(le)
        FROM LeaveEntitlement le
        WHERE (:employeeId IS NULL
               OR le.employee.employeeId = :employeeId)
          AND (:leaveTypeId IS NULL
               OR le.leaveType.leaveTypeId = :leaveTypeId)
          AND (:fromDate IS NULL
               OR le.periodEnd > :fromDate)
          AND (:toDate IS NULL
               OR le.periodStart < :toDate)
        """
)
Page<LeaveEntitlement> searchEntitlements(
        @Param("employeeId") Long employeeId,
        @Param("leaveTypeId") Long leaveTypeId,
        @Param("fromDate") LocalDate fromDate,
        @Param("toDate") LocalDate toDate,
        Pageable pageable
);

    /**
     * Chức năng: Tìm kiếm quỹ phép có phân trang nhưng giới hạn trong tập nhân viên thuộc phạm vi phụ trách ({@code scopeIds}, phục vụ phân quyền HR).
     * Đầu vào: Các {@code @Param} lọc tùy chọn, {@code scopeIds} là tập ID nhân viên được phép xem, và {@link Pageable}.
     * Xử lý & Kết quả: Lọc điều kiện {@code le.employee.employeeId IN :scopeIds} kèm {@code JOIN FETCH} và {@code countQuery}, trả về {@code Page<LeaveEntitlement>}.
     */
    @Query(
    value = """
        SELECT le
        FROM LeaveEntitlement le
        JOIN FETCH le.employee
        JOIN FETCH le.leaveType
        WHERE le.employee.employeeId IN :scopeIds AND (:employeeId IS NULL
               OR le.employee.employeeId = :employeeId)
          AND (:leaveTypeId IS NULL
               OR le.leaveType.leaveTypeId = :leaveTypeId)
          AND (:fromDate IS NULL
               OR le.periodEnd > :fromDate)
          AND (:toDate IS NULL
               OR le.periodStart < :toDate)
        """,
    countQuery = """
        SELECT COUNT(le)
        FROM LeaveEntitlement le
        WHERE le.employee.employeeId IN :scopeIds AND (:employeeId IS NULL
               OR le.employee.employeeId = :employeeId)
          AND (:leaveTypeId IS NULL
               OR le.leaveType.leaveTypeId = :leaveTypeId)
          AND (:fromDate IS NULL
               OR le.periodEnd > :fromDate)
          AND (:toDate IS NULL
               OR le.periodStart < :toDate)
        """
)
Page<LeaveEntitlement> searchEntitlementsScoped(
        @Param("employeeId") Long employeeId,
        @Param("leaveTypeId") Long leaveTypeId,
        @Param("fromDate") LocalDate fromDate,
        @Param("toDate") LocalDate toDate,
        @org.springframework.data.repository.query.Param("scopeIds") java.util.Collection<Long> scopeIds, org.springframework.data.domain.Pageable pageable
);
        
}
