package com.hrm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Lớp khởi chạy chính của ứng dụng Spring Boot quản lý nhân sự (HRM-System).
 * Annotation @SpringBootApplication kích hoạt tự động cấu hình, quét bean và cấu hình Spring Boot.
 */
@SpringBootApplication
public class HrmApplication {

	/**
	 * Chức năng: Điểm vào (entry point) khởi động toàn bộ ứng dụng HRM.
	 * Đầu vào: Mảng tham số dòng lệnh args truyền khi chạy chương trình.
	 * Xử lý & Kết quả: Gọi SpringApplication.run để dựng Spring Context và khởi chạy web server nhúng.
	 */
	public static void main(String[] args) {
		SpringApplication.run(HrmApplication.class, args);
	}

}
