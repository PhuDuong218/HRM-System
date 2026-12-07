package com.hrm.config;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
/**
 * Cấu hình kích hoạt cơ chế lập lịch (@EnableScheduling) phục vụ gửi và xử lý thông báo định kỳ.
 * Annotation @Configuration đánh dấu lớp cấu hình Spring cho phân hệ thông báo.
 */
@Configuration
@EnableScheduling
public class NotificationConfiguration {}
