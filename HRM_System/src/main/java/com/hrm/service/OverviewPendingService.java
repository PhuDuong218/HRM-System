package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import java.time.Clock;
import java.time.Instant;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service tổng hợp số lượng đầu việc đang chờ xử lý (chấm công, nghỉ phép, duyệt OT, xác nhận OT) cho trang Tổng quan.
 * Annotation {@code @Service} đăng ký bean nghiệp vụ đọc dữ liệu từ các service nguồn và giữ nguyên quy tắc phân quyền của từng phân hệ.
 */
/** Current queues, including older months; source services own visibility and status rules. */
@Service
public class OverviewPendingService {
    /** Record chứa số lượng chờ xử lý và trạng thái truy cập ({@code READY}, {@code DENIED}, {@code ERROR}) của từng hạng mục. */
    public record Item(Long count,String state) {}
    /** Record gom toàn bộ số liệu hàng đợi chờ xử lý kèm mốc thời gian cập nhật {@code updatedAt}. */
    public record Pending(Instant updatedAt,Item attendance,Item leave,Item overtimeApproval,Item overtimeActual) {}
    private final AttendancePortalService attendance;
    private final EmployeeRequestService requests;
    private final OvertimeWorkspaceService overtime;
    private final OvertimePermissionService identities;
    private final Clock clock;

    /**
     * Chức năng: Khởi tạo OverviewPendingService với các service nguồn (chấm công, đơn từ, OT), kiểm tra danh tính và đồng hồ nghiệp vụ.
     * Đầu vào / Annotation: {@code @Qualifier("hrmBusinessClock")} chọn bean đồng hồ nghiệp vụ chuẩn của hệ thống.
     * Xử lý & Kết quả: Lưu các dependency vào trường final của service.
     */
    public OverviewPendingService(AttendancePortalService attendance,EmployeeRequestService requests,
            OvertimeWorkspaceService overtime,OvertimePermissionService identities,@Qualifier("hrmBusinessClock") Clock clock) {
        this.attendance=attendance;this.requests=requests;this.overtime=overtime;this.identities=identities;this.clock=clock;
    }
    /**
     * Chức năng: Lấy tổng số lượng công việc tồn đọng thuộc 4 hàng đợi cho bảng điều khiển ADMIN/HR.
     * Đầu vào: {@code principal} tài khoản đang đăng nhập.
     * Xử lý & Kết quả: Kiểm tra vai trò ADMIN hoặc HR rồi gọi {@code count(...)} tới từng service nguồn để trả về {@code Pending}.
     */
    public Pending get(AuthenticatedAccount principal) {
        var actor=identities.active(principal);
        // Chỉ ADMIN hoặc HR mới được xem bảng tổng hợp các hàng đợi cần xử lý
        if(!"ADMIN".equals(actor.roleCode())&&!"HR".equals(actor.roleCode()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return new Pending(Instant.now(clock),count(()->attendance.pendingCount(principal)),
            count(()->requests.pendingLeaveCount(principal)),
            count(()->overtime.pendingCount(principal,"approval")),count(()->overtime.pendingCount(principal,"actual")));
    }
    /**
     * Chức năng: Thực thi lời gọi đếm bản ghi từ service nguồn và chuyển đổi lỗi phân quyền/dữ liệu thành trạng thái hiển thị an toàn.
     * Đầu vào: {@code source} hàm cung cấp số lượng kiểu {@code LongSupplier}.
     * Xử lý & Kết quả: Trả về {@code READY} nếu thành công, {@code DENIED} nếu thiếu quyền (403/AccessDenied), {@code ERROR} nếu lỗi khác (giữ nguyên 401 UNAUTHORIZED).
     */
    private Item count(LongSupplier source) {
        try{return new Item(source.getAsLong(),"READY");}
        catch(ResponseStatusException error){
            if(error.getStatusCode()==HttpStatus.FORBIDDEN)return new Item(null,"DENIED");
            if(error.getStatusCode()==HttpStatus.UNAUTHORIZED)throw error;
            return new Item(null,"ERROR");
        } catch(org.springframework.security.access.AccessDeniedException error){return new Item(null,"DENIED");}
        catch(DataAccessException error){return new Item(null,"ERROR");}
    }
}
