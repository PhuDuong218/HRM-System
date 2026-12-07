package com.hrm.exception;

/**
 * Ngoại lệ biểu thị không tìm thấy dữ liệu/tài nguyên nghiệp vụ trong hệ thống HRM (nhân viên, hợp đồng, phòng ban...).
 * Kế thừa RuntimeException và được GlobalExceptionHandler tự động ánh xạ sang HTTP 404 Not Found.
 */
public class ResourceNotFoundException extends RuntimeException {

    /**
     * Chức năng: Khởi tạo ngoại lệ không tìm thấy tài nguyên kèm thông điệp mô tả chi tiết.
     * Đầu vào: message là nội dung thông báo lỗi cụ thể trả về cho người dùng.
     * Xử lý & Kết quả: Truyền thông điệp lên lớp cha RuntimeException.
     */
    public ResourceNotFoundException(String message) {
        super(message);
    }
}