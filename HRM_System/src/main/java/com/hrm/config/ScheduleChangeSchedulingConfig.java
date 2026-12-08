package com.hrm.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Cấu hình bật cơ chế lập lịch tác vụ tự động (Scheduling) cho nghiệp vụ thay đổi lịch làm việc.
 * - @Configuration: đánh dấu lớp cấu hình trong Spring Context.
 * - @EnableScheduling: cho phép thực thi các job chạy ngầm theo lịch (@Scheduled) xử lý yêu cầu đổi ca/đổi lịch làm việc.
 */
@Configuration
@EnableScheduling
public class ScheduleChangeSchedulingConfig {
}
