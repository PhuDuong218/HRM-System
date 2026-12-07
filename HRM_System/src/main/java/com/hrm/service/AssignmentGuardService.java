package com.hrm.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Shared transaction lock for writes to the assignment timeline. */
/**
 * Service bảo vệ tính toàn vẹn dữ liệu khi thay đổi phân công phòng ban và chức vụ.
 * Đánh dấu @Service, sử dụng khóa ứng dụng (sp_getapplock) trong SQL Server và kiểm tra ràng buộc trước khi ngừng hoạt động phòng ban/chức vụ.
 */
@Service
public class AssignmentGuardService {
    public static final String HEAD_CODE = "TRUONG_PHONG";
    private final JdbcTemplate jdbc;

    /**
     * Chức năng: Khởi tạo AssignmentGuardService với JdbcTemplate.
     * Đầu vào: jdbc (công cụ thực thi truy vấn SQL).
     * Xử lý & Kết quả: Lưu JdbcTemplate để thực hiện khóa giao dịch và kiểm tra phân công.
     */
    public AssignmentGuardService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /**
     * Chức năng: Xin khóa độc quyền ở mức transaction cho toàn bộ luồng cập nhật lịch sử phân công nhân sự.
     * Đầu vào: @Transactional(propagation = Propagation.MANDATORY) bắt buộc phải được gọi bên trong một giao dịch đang mở.
     * Xử lý & Kết quả: Đọc nhẹ bảng departments để kích hoạt giao dịch vật lý trên SQL Server rồi gọi sys.sp_getapplock; ném lỗi 409 CONFLICT nếu hết thời gian chờ khóa.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockTimeline() {
        // SQL Server JDBC starts its physical transaction lazily. A table read starts it
        // before sp_getapplock requests a Transaction-owned lock (also for an empty table).
        jdbc.queryForList("SELECT TOP (1) department_id FROM dbo.departments", Long.class);
        // Xin khóa ứng dụng độc quyền theo transaction với thời gian chờ tối đa 10 giây
        Integer result = jdbc.queryForObject("""
            SET NOCOUNT ON;
            DECLARE @result int;
            EXEC @result = sys.sp_getapplock @Resource=N'HRM_ASSIGNMENT_TIMELINE',
                @LockMode='Exclusive', @LockOwner='Transaction', @LockTimeout=10000;
            SELECT @result;
            """, Integer.class);
        // Mã trả về âm nghĩa là không lấy được khóa (timeout hoặc bị hủy)
        if (result == null || result < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Phân công đang được xử lý; vui lòng thử lại");
        }
    }

    /**
     * Chức năng: Kiểm tra phòng ban hiện không còn trưởng phòng đang đương nhiệm trước khi ngừng sử dụng phòng ban.
     * Đầu vào: departmentId (ID phòng ban cần kiểm tra).
     * Xử lý & Kết quả: Đếm số phân công chức vụ TRUONG_PHONG chưa có ngày kết thúc (effective_to IS NULL); nếu > 0 thì ném 409 CONFLICT.
     */
    public void requireNoOpenHead(Long departmentId) {
        // Chặn ngừng sử dụng phòng ban nếu vẫn còn trưởng phòng đang hiệu lực
        if (jdbc.queryForObject("""
            SELECT COUNT_BIG(*) FROM dbo.employee_assignments a
            JOIN dbo.positions p ON p.position_id=a.position_id
            WHERE a.department_id=? AND p.position_code=? AND a.effective_to IS NULL
            """, Long.class, departmentId, HEAD_CODE) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hãy kết thúc hoặc thay trưởng phòng trước khi ngừng sử dụng phòng ban");
        }
    }

    /**
     * Chức năng: Kiểm tra phòng ban không còn phân công nhân sự hiện tại hoặc tương lai kể từ mốc ngày asOf.
     * Đầu vào: id (ID phòng ban), asOf (mốc ngày kiểm tra).
     * Xử lý & Kết quả: Ủy quyền cho hàm nội bộ requireNoAssignments theo cột department_id.
     */
    public void requireNoDepartmentAssignments(Long id, java.time.LocalDate asOf) {
        requireNoAssignments("department_id", id, asOf);
    }

    /**
     * Chức năng: Kiểm tra chức vụ không còn phân công nhân sự hiện tại hoặc tương lai kể từ mốc ngày asOf.
     * Đầu vào: id (ID chức vụ), asOf (mốc ngày kiểm tra).
     * Xử lý & Kết quả: Ủy quyền cho hàm nội bộ requireNoAssignments theo cột position_id.
     */
    public void requireNoPositionAssignments(Long id, java.time.LocalDate asOf) {
        requireNoAssignments("position_id", id, asOf);
    }

    /**
     * Chức năng: Hàm dùng chung kiểm tra còn phân công mở hoặc phân công tương lai gắn với phòng ban/chức vụ hay không.
     * Đầu vào: column (tên cột khóa ngoại an toàn), id (ID đối tượng), asOf (mốc ngày kiểm tra).
     * Xử lý & Kết quả: Truy vấn đếm bản ghi trong dbo.employee_assignments; nếu còn bản ghi hiệu lực thì ném 409 CONFLICT.
     */
    private void requireNoAssignments(String column, Long id, java.time.LocalDate asOf) {
        // Column names come only from the two internal methods above, never from a request.
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.employee_assignments WHERE "
                + column + "=? AND (effective_to IS NULL OR effective_to>?)", Integer.class, id, asOf);
        // Nếu vẫn còn nhân sự đang hoặc sẽ giữ phân công thì không cho ngừng sử dụng
        if (count != null && count > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Còn phân công hiện tại hoặc tương lai; hãy điều chuyển/kết thúc trước khi ngừng sử dụng");
        }
    }
}
