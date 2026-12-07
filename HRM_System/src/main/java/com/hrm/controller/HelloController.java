package com.hrm.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller chào mừng đơn giản phục vụ kiểm tra kết nối cơ bản tới ứng dụng HRM.
 * @RestController đánh dấu endpoint trả về chuỗi phản hồi trực tiếp.
 */
@RestController
public class HelloController {

    /**
     * Chức năng: GET /hello - Trả về thông điệp chào mừng của hệ thống HRM Trung tâm Giáo dục.
     * Đầu vào: Không có tham số.
     * Xử lý & Kết quả: Trả về chuỗi String cố định.
     */
    @GetMapping("/hello")
    public String hello() {
        return "Xin chào HRM Trung tâm Giáo dục!";
    }
}
