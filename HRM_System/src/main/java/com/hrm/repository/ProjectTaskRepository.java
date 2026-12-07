package com.hrm.repository;

import com.hrm.enums.ProjectPriority;
import com.hrm.enums.ProjectTaskStatus;
import com.hrm.model.ProjectTask;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repository quản lý công việc / đầu việc trong dự án ({@link ProjectTask}).
 * Đánh dấu {@code @Repository} và kế thừa {@link JpaRepository} hỗ trợ lọc task, theo dõi tiến độ và thống kê theo dự án/nhân viên.
 */
@Repository
public interface ProjectTaskRepository extends JpaRepository<ProjectTask, Long> {

    /**
     * Chức năng: Lấy danh sách công việc của dự án theo bộ lọc trạng thái, mức độ ưu tiên và người được giao.
     * Đầu vào / Annotation: {@code @Query} dùng {@code LEFT JOIN FETCH t.assignee}; các {@code @Param} lọc cho phép {@code null} nếu không lọc theo tiêu chí đó.
     * Xử lý & Kết quả: Đẩy công việc chưa hoàn thành lên trước, sắp xếp theo hạn chót ({@code dueDate}) tăng dần (null ở cuối) và trả về {@link List} {@link ProjectTask}.
     */
    @Query("""
            SELECT t FROM ProjectTask t
            LEFT JOIN FETCH t.assignee a
            WHERE t.project.projectId = :projectId
              AND (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:assigneeId IS NULL OR a.employeeId = :assigneeId)
            ORDER BY
                CASE t.status
                    WHEN com.hrm.enums.ProjectTaskStatus.HOAN_THANH THEN 1
                    ELSE 0
                END ASC,
                CASE WHEN t.dueDate IS NULL THEN 1 ELSE 0 END ASC,
                t.dueDate ASC,
                t.taskId DESC
            """)
    List<ProjectTask> findByProjectFiltered(
            @Param("projectId") Long projectId,
            @Param("status") ProjectTaskStatus status,
            @Param("priority") ProjectPriority priority,
            @Param("assigneeId") Long assigneeId);

    /**
     * Chức năng: Lấy danh sách công việc được giao cho một nhân viên cụ thể trong phạm vi một dự án.
     * Đầu vào / Annotation: {@code @Query} với {@code LEFT JOIN FETCH t.assignee}; {@code @Param("projectId")} và {@code @Param("assigneeId")}.
     * Xử lý & Kết quả: Sắp xếp công việc chưa hoàn thành và có hạn chót gần nhất lên đầu, trả về {@link List} {@link ProjectTask}.
     */
    @Query("""
            SELECT t FROM ProjectTask t
            LEFT JOIN FETCH t.assignee a
            WHERE t.project.projectId = :projectId
              AND a.employeeId = :assigneeId
            ORDER BY
                CASE t.status
                    WHEN com.hrm.enums.ProjectTaskStatus.HOAN_THANH THEN 1
                    ELSE 0
                END ASC,
                CASE WHEN t.dueDate IS NULL THEN 1 ELSE 0 END ASC,
                t.dueDate ASC,
                t.taskId DESC
            """)
    List<ProjectTask> findByProjectAndAssignee(
            @Param("projectId") Long projectId,
            @Param("assigneeId") Long assigneeId);

    /**
     * Chức năng: Tìm chi tiết một công việc theo ID công việc và ID dự án, kèm thông tin người được giao.
     * Đầu vào / Annotation: {@code @Query} với {@code LEFT JOIN FETCH t.assignee}; {@code @Param("taskId")} và {@code @Param("projectId")}.
     * Xử lý & Kết quả: Trả về {@link Optional} chứa {@link ProjectTask} nếu công việc thuộc đúng dự án.
     */
    @Query("""
            SELECT t FROM ProjectTask t
            LEFT JOIN FETCH t.assignee a
            WHERE t.taskId = :taskId AND t.project.projectId = :projectId
            """)
    Optional<ProjectTask> findByTaskIdAndProjectId(
            @Param("taskId") Long taskId,
            @Param("projectId") Long projectId);

    /**
     * Chức năng: Đếm tổng số công việc hiện có của một dự án.
     * Đầu vào: {@code projectId} là ID dự án.
     * Xử lý & Kết quả: Trả về tổng số task thuộc dự án kiểu {@code long}.
     */
    long countByProject_ProjectId(Long projectId);

    /**
     * Chức năng: Đếm số công việc của dự án theo một trạng thái cụ thể (ví dụ: đã hoàn thành).
     * Đầu vào: {@code projectId} là ID dự án và {@code status} là trạng thái công việc cần đếm.
     * Xử lý & Kết quả: Trả về số lượng công việc khớp trạng thái kiểu {@code long}.
     */
    long countByProject_ProjectIdAndStatus(Long projectId, ProjectTaskStatus status);

    /**
     * Chức năng: Đếm số công việc của dự án chưa đạt tới trạng thái chỉ định (thường dùng để đếm task chưa hoàn thành).
     * Đầu vào: {@code projectId} là ID dự án và {@code status} là trạng thái cần loại trừ.
     * Xử lý & Kết quả: Trả về số lượng công việc còn lại kiểu {@code long}.
     */
    long countByProject_ProjectIdAndStatusNot(Long projectId, ProjectTaskStatus status);

    /**
     * Chức năng: Kiểm tra dự án đã có công việc nào được tạo hay chưa (dùng kiểm tra ràng buộc xóa dự án).
     * Đầu vào: {@code projectId} là ID dự án.
     * Xử lý & Kết quả: Trả về {@code true} nếu tồn tại ít nhất một công việc trong dự án.
     */
    boolean existsByProject_ProjectId(Long projectId);

    /**
     * Chức năng: Thống kê tổng số công việc và số công việc đã {@code HOAN_THANH} cho nhiều dự án cùng lúc.
     * Đầu vào / Annotation: {@code @Query} dùng {@code GROUP BY} và biểu thức {@code SUM(CASE WHEN ...)} trên {@code @Param("projectIds")}.
     * Xử lý & Kết quả: Trả về {@link List} mảng {@code Object[]} gồm {@code [projectId, totalTasks, completedTasks]} phục vụ tính phần trăm tiến độ.
     */
    @Query("""
            SELECT t.project.projectId, COUNT(t),
                   SUM(CASE WHEN t.status = com.hrm.enums.ProjectTaskStatus.HOAN_THANH THEN 1 ELSE 0 END)
            FROM ProjectTask t
            WHERE t.project.projectId IN :projectIds
            GROUP BY t.project.projectId
            """)
    List<Object[]> summarizeCountsByProjectIds(@Param("projectIds") Collection<Long> projectIds);

    /**
     * Chức năng: Thống kê tổng số công việc được giao và số công việc chưa hoàn thành của một nhân viên trên danh sách dự án.
     * Đầu vào / Annotation: {@code @Query} lọc theo {@code @Param("projectIds")} và {@code @Param("employeeId")}, nhóm theo {@code projectId}.
     * Xử lý & Kết quả: Trả về {@link List} mảng {@code Object[]} gồm {@code [projectId, totalMyTasks, openMyTasks]} hiển thị trên màn hình "Dự án của tôi".
     */
    @Query("""
            SELECT t.project.projectId, COUNT(t),
                   SUM(CASE WHEN t.status <> com.hrm.enums.ProjectTaskStatus.HOAN_THANH THEN 1 ELSE 0 END)
            FROM ProjectTask t
            WHERE t.project.projectId IN :projectIds
              AND t.assignee.employeeId = :employeeId
            GROUP BY t.project.projectId
            """)
    List<Object[]> summarizeMyTaskCounts(
            @Param("projectIds") Collection<Long> projectIds,
            @Param("employeeId") Long employeeId);
}
