package com.hrm.exception;

import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ nghiệp vụ dùng chung cho toàn hệ thống HRM (kế thừa RuntimeException).
 * Mang theo mã trạng thái HTTP (HttpStatus) để GlobalExceptionHandler trả về đúng HTTP status code và thông báo lỗi nghiệp vụ cho client.
 */
public class BusinessException extends RuntimeException {
    /** Mã trạng thái HTTP tương ứng với lỗi nghiệp vụ (ví dụ: 400, 403, 404, 409). */
    private final HttpStatus status;
    /**
     * Chức năng: Khởi tạo ngoại lệ nghiệp vụ kèm mã trạng thái HTTP và thông báo lỗi chi tiết.
     * Đầu vào: status (HttpStatus trả về cho client), message (thông điệp mô tả lỗi nghiệp vụ).
     * Xử lý & Kết quả: Truyền message lên RuntimeException cha và lưu lại HttpStatus.
     */
    public BusinessException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
    public HttpStatus getStatus() { return status; }
}