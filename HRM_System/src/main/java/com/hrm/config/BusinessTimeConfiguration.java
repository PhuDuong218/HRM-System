package com.hrm.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cấu hình đồng hồ chuẩn (Clock) theo múi giờ nghiệp vụ Việt Nam cho toàn hệ thống HRM.
 * Annotation @Configuration đánh dấu lớp cung cấp bean cấu hình thời gian.
 */
@Configuration
public class BusinessTimeConfiguration {
    /**
     * Chức năng: Khởi tạo bean Clock cố định múi giờ Asia/Ho_Chi_Minh dùng thống nhất cho chấm công, đơn từ và lương.
     * Annotation: @Bean("hrmBusinessClock") đặt tên bean định danh rõ ràng để inject bằng @Qualifier.
     * Kết quả: Trả về đối tượng Clock hệ thống tại múi giờ Việt Nam (UTC+7).
     */
    @Bean("hrmBusinessClock")
    public Clock hrmBusinessClock() { return Clock.system(ZoneId.of("Asia/Ho_Chi_Minh")); }
}
