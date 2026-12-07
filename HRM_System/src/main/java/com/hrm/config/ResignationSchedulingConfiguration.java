package com.hrm.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Cấu hình bật cơ chế lập lịch tác vụ tự động (Scheduling) cho nghiệp vụ nghỉ việc.
 * - @Configuration: đánh dấu lớp cấu hình Spring Bean.
 * - @EnableScheduling: kích hoạt các tác vụ chạy định kỳ (@Scheduled) liên quan đến xử lý đơn xin nghỉ việc và cập nhật trạng thái nhân sự.
 */
@Configuration
@EnableScheduling
public class ResignationSchedulingConfiguration {}
