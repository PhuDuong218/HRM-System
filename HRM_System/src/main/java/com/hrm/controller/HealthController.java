package com.hrm.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller kiểm tra trạng thái sống (health check) của hệ thống HRM.
 * @RestController đánh dấu REST API trả về dữ liệu JSON trực tiếp.
 */
@RestController
public class HealthController {
    /**
     * Chức năng: GET /health hoặc /api/health - Kiểm tra dịch vụ backend đã khởi động và sẵn sàng nhận request.
     * Đầu vào: Không có tham số.
     * Xử lý & Kết quả: Trả về Map chứa cặp {"status": "UP"}.
     */
    @GetMapping({"/health", "/api/health"})
    public java.util.Map<String,String> health() { return java.util.Map.of("status","UP"); }
}
