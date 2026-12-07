package com.hrm.repository;

import com.hrm.enums.ProjectExpenseStatus;
import com.hrm.model.ProjectExpense;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repository quản lý chi phí phát sinh của dự án ({@link ProjectExpense}).
 * Đánh dấu {@code @Repository} và kế thừa {@link JpaRepository} hỗ trợ theo dõi, duyệt và tổng hợp chi phí dự án.
 */
@Repository
public interface ProjectExpenseRepository extends JpaRepository<ProjectExpense, Long> {

    /**
     * Chức năng: Lấy danh sách các khoản chi phí thuộc một dự án, có thể lọc thêm theo trạng thái duyệt.
     * Đầu vào / Annotation: {@code @Query} JPQL; {@code @Param("projectId")} là ID dự án, {@code @Param("status")} là trạng thái chi phí (truyền {@code null} để lấy tất cả).
     * Xử lý & Kết quả: Sắp xếp giảm dần theo ngày chi và mã chi phí, trả về {@link List} các {@link ProjectExpense}.
     */
    @Query("""
            SELECT e FROM ProjectExpense e
            WHERE e.project.projectId = :projectId
              AND (:status IS NULL OR e.status = :status)
            ORDER BY e.expenseDate DESC, e.expenseId DESC
            """)
    List<ProjectExpense> findByProjectFiltered(
            @Param("projectId") Long projectId,
            @Param("status") ProjectExpenseStatus status);

    /**
     * Chức năng: Tìm chi tiết một khoản chi phí theo ID chi phí và ID dự án để đảm bảo chi phí thuộc đúng dự án.
     * Đầu vào: {@code expenseId} là ID khoản chi, {@code projectId} là ID dự án.
     * Xử lý & Kết quả: Spring Data JPA tự sinh truy vấn theo quan hệ {@code project.projectId} và trả về {@link Optional}.
     */
    Optional<ProjectExpense> findByExpenseIdAndProject_ProjectId(Long expenseId, Long projectId);

    /**
     * Chức năng: Kiểm tra dự án có khoản chi phí nào phát sinh hay chưa (dùng kiểm tra ràng buộc trước khi xóa dự án).
     * Đầu vào: {@code projectId} là ID dự án cần kiểm tra.
     * Xử lý & Kết quả: Trả về {@code true} nếu dự án đã có ít nhất một khoản chi phí.
     */
    boolean existsByProject_ProjectId(Long projectId);

    /**
     * Chức năng: Tính tổng số tiền chi phí của một dự án theo trạng thái duyệt cụ thể.
     * Đầu vào / Annotation: {@code @Query} dùng hàm {@code COALESCE(SUM(...), 0)} để tránh giá trị {@code null}; {@code @Param("projectId")}, {@code @Param("status")}.
     * Xử lý & Kết quả: Cộng tổng {@code amount} và trả về {@link BigDecimal} (mặc định {@code 0} nếu chưa có dữ liệu).
     */
    @Query("""
            SELECT COALESCE(SUM(e.amount), 0)
            FROM ProjectExpense e
            WHERE e.project.projectId = :projectId
              AND e.status = :status
            """)
    BigDecimal sumAmountByProjectIdAndStatus(
            @Param("projectId") Long projectId,
            @Param("status") ProjectExpenseStatus status);

    /**
     * Chức năng: Thống kê tổng chi phí đã duyệt ({@code DA_DUYET}) cho nhiều dự án cùng lúc (tránh lỗi N+1 query khi hiển thị danh sách dự án).
     * Đầu vào / Annotation: {@code @Query} nhóm theo {@code projectId}; {@code @Param("projectIds")} là tập ID các dự án cần tổng hợp.
     * Xử lý & Kết quả: Trả về danh sách mảng {@code Object[]} với phần tử 0 là {@code projectId} và phần tử 1 là tổng tiền đã duyệt.
     */
    @Query("""
            SELECT e.project.projectId, COALESCE(SUM(e.amount), 0)
            FROM ProjectExpense e
            WHERE e.project.projectId IN :projectIds
              AND e.status = com.hrm.enums.ProjectExpenseStatus.DA_DUYET
            GROUP BY e.project.projectId
            """)
    List<Object[]> sumApprovedByProjectIds(@Param("projectIds") Collection<Long> projectIds);
}
