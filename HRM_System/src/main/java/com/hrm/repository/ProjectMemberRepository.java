package com.hrm.repository;

import com.hrm.model.ProjectMember;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repository quản lý thành viên tham gia dự án ({@link ProjectMember}) và phụ cấp dự án.
 * Đánh dấu {@code @Repository} và kế thừa {@link JpaRepository} hỗ trợ phân công nhân sự, kiểm tra thành viên và tính phụ cấp theo kỳ lương.
 */
@Repository
public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {

    /**
     * Chức năng: Lấy danh sách thành viên của một dự án (tùy chọn chỉ lấy thành viên đang hoạt động hay cả người đã rời dự án).
     * Đầu vào / Annotation: {@code @Query} với {@code JOIN FETCH pm.employee}; {@code @Param("projectId")} và {@code @Param("activeOnly")}.
     * Xử lý & Kết quả: Sắp xếp thành viên đang tham gia lên đầu, ưu tiên {@code TRUONG_DU_AN}, trả về {@link List} {@link ProjectMember}.
     */
    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.employee e
            WHERE pm.project.projectId = :projectId
              AND (:activeOnly = FALSE OR pm.leftDate IS NULL)
            ORDER BY
                CASE WHEN pm.leftDate IS NULL THEN 0 ELSE 1 END ASC,
                CASE pm.projectRole
                    WHEN com.hrm.enums.ProjectMemberRole.TRUONG_DU_AN THEN 0
                    ELSE 1
                END ASC,
                pm.joinedDate DESC,
                pm.projectMemberId DESC
            """)
    List<ProjectMember> findMembersByProjectId(
            @Param("projectId") Long projectId,
            @Param("activeOnly") boolean activeOnly);

    /**
     * Chức năng: Lấy toàn bộ thành viên kèm thông tin nhân viên của nhiều dự án cùng lúc (tối ưu truy vấn hàng loạt).
     * Đầu vào / Annotation: {@code @Query} với {@code JOIN FETCH pm.employee}; {@code @Param("projectIds")} là tập ID dự án.
     * Xử lý & Kết quả: Sắp xếp theo trạng thái đang tham gia, vai trò trưởng dự án và ngày tham gia tăng dần, trả về {@link List} {@link ProjectMember}.
     */
    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.employee e
            WHERE pm.project.projectId IN :projectIds
            ORDER BY
                CASE WHEN pm.leftDate IS NULL THEN 0 ELSE 1 END ASC,
                CASE pm.projectRole
                    WHEN com.hrm.enums.ProjectMemberRole.TRUONG_DU_AN THEN 0
                    ELSE 1
                END ASC,
                pm.joinedDate ASC,
                pm.projectMemberId ASC
            """)
    List<ProjectMember> findAllByProjectIdsWithEmployee(@Param("projectIds") Collection<Long> projectIds);

    /**
     * Chức năng: Lấy danh sách các dự án mà một nhân viên đã hoặc đang tham gia.
     * Đầu vào / Annotation: {@code @Query} fetch sẵn cả {@code project} và {@code employee}; {@code @Param("employeeId")} là ID nhân viên.
     * Xử lý & Kết quả: Ưu tiên dự án chưa rời, dự án đang thực hiện/chuẩn bị lên đầu, trả về {@link List} {@link ProjectMember}.
     */
    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.project p
            JOIN FETCH pm.employee e
            WHERE pm.employee.employeeId = :employeeId
            ORDER BY
                CASE WHEN pm.leftDate IS NULL THEN 0 ELSE 1 END ASC,
                CASE p.status
                    WHEN com.hrm.enums.ProjectStatus.DANG_THUC_HIEN THEN 0
                    WHEN com.hrm.enums.ProjectStatus.CHUAN_BI THEN 1
                    ELSE 2
                END ASC,
                pm.joinedDate DESC,
                pm.projectMemberId DESC
            """)
    List<ProjectMember> findAllByEmployeeIdWithProject(@Param("employeeId") Long employeeId);

    /**
     * Chức năng: Kiểm tra nhân viên hiện có đang tham gia hoạt động ({@code leftDate} là {@code null}) trong dự án hay không.
     * Đầu vào: {@code projectId} và {@code employeeId}.
     * Xử lý & Kết quả: Trả về {@code true} nếu nhân viên đang là thành viên hiện tại của dự án.
     */
    boolean existsByProject_ProjectIdAndEmployee_EmployeeIdAndLeftDateIsNull(Long projectId, Long employeeId);

    /**
     * Chức năng: Kiểm tra nhân viên đã từng có bản ghi tham gia dự án hay chưa (kể cả đã rời dự án).
     * Đầu vào: {@code projectId} và {@code employeeId}.
     * Xử lý & Kết quả: Trả về {@code true} nếu tồn tại bản ghi phân công nhân viên vào dự án.
     */
    boolean existsByProject_ProjectIdAndEmployee_EmployeeId(Long projectId, Long employeeId);

    /**
     * Chức năng: Kiểm tra dự án có thành viên nào được phân công hay chưa (phục vụ ràng buộc xóa dự án).
     * Đầu vào: {@code projectId} là ID dự án.
     * Xử lý & Kết quả: Trả về {@code true} nếu dự án đã có ít nhất một thành viên.
     */
    boolean existsByProject_ProjectId(Long projectId);

    /**
     * Chức năng: Tìm bản ghi thành viên dự án theo ID thành viên dự án và ID dự án để đảm bảo thao tác đúng phạm vi dự án.
     * Đầu vào: {@code projectMemberId} và {@code projectId}.
     * Xử lý & Kết quả: Trả về {@link Optional} chứa {@link ProjectMember} nếu hợp lệ.
     */
    Optional<ProjectMember> findByProjectMemberIdAndProject_ProjectId(Long projectMemberId, Long projectId);

    /**
     * Chức năng: Lấy tất cả thành viên đang hoạt động ({@code leftDate IS NULL}) thuộc danh sách các dự án chỉ định.
     * Đầu vào / Annotation: {@code @Query} với {@code JOIN FETCH pm.project}; {@code @Param("projectIds")} là tập ID dự án.
     * Xử lý & Kết quả: Trả về {@link List} các thành viên đang còn tham gia trong các dự án đó.
     */
    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.project p
            WHERE pm.leftDate IS NULL
              AND pm.project.projectId IN :projectIds
            """)
    List<ProjectMember> findActiveByProjectIds(@Param("projectIds") Collection<Long> projectIds);

    /**
     * Chức năng: Lấy danh sách phân công thành viên có hưởng phụ cấp dự án ({@code projectAllowance > 0}) còn hiệu lực trong kỳ lương.
     * Đầu vào / Annotation: {@code @Query} kiểm tra giao khoảng thời gian tham gia với {@code @Param("periodStart")} và {@code @Param("periodEnd")}.
     * Xử lý & Kết quả: Tải sẵn thông tin {@code project}, sắp xếp theo nhân viên và mã dự án, trả về {@link List} {@link ProjectMember} phục vụ tính lương.
     */
    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.project p
            WHERE pm.joinedDate <= :periodEnd
              AND (pm.leftDate IS NULL OR pm.leftDate >= :periodStart)
              AND pm.projectAllowance > 0
            ORDER BY pm.employee.employeeId ASC, p.projectCode ASC, pm.projectMemberId ASC
            """)
    List<ProjectMember> findActiveAllowancesForPeriod(
            @Param("periodStart") LocalDate periodStart,
            @Param("periodEnd") LocalDate periodEnd);
}
