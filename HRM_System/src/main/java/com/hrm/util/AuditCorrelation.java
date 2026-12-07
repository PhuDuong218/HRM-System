package com.hrm.util;

import java.util.UUID;

/**
 * Lớp tiện ích quản lý mã tương quan (correlationId) theo từng luồng xử lý bằng ThreadLocal.
 * Dùng để liên kết các bản ghi nhật ký kiểm toán (AuditLog) phát sinh trong cùng một HTTP request hoặc luồng nghiệp vụ.
 */
public final class AuditCorrelation {
    // Lưu UUID mã tương quan riêng cho từng luồng thực thi hiện tại
    private static final ThreadLocal<UUID> CURRENT=new ThreadLocal<>();
    /** Ngăn khởi tạo thể hiện bên ngoài vì đây là lớp tiện ích tĩnh. */
    private AuditCorrelation(){}
    /**
     * Chức năng: Lấy mã tương quan của luồng hiện tại để gắn vào bản ghi audit log.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Trả về UUID đang lưu trong ThreadLocal; nếu chưa được gán thì sinh một UUID ngẫu nhiên mới.
     */
    public static UUID current(){UUID id=CURRENT.get();return id==null?UUID.randomUUID():id;}
    /**
     * Chức năng: Thiết lập mã tương quan cho luồng hiện tại (thường gọi ở Filter/Interceptor khi bắt đầu request).
     * Đầu vào: id là UUID định danh cho phiên xử lý hiện tại.
     * Xử lý & Kết quả: Lưu giá trị id vào biến CURRENT.
     */
    public static void set(UUID id){CURRENT.set(id);}
    /**
     * Chức năng: Xóa mã tương quan khỏi ThreadLocal sau khi kết thúc request nhằm tránh rò rỉ dữ liệu sang request khác trên cùng thread pool.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Gọi CURRENT.remove() để giải phóng tài nguyên luồng.
     */
    public static void clear(){CURRENT.remove();}
}
