package com.hrm.config;

import java.io.IOException;
import java.util.UUID;
import com.hrm.util.AuditCorrelation;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Bộ lọc HTTP gắn mã truy vết (Correlation ID) cho mỗi request nhằm liên kết log và nhật ký audit.
 * Dùng @Component đăng ký filter và @Order(-200) để chạy rất sớm trước các bộ lọc bảo mật/nghiệp vụ khác.
 */
@Component @Order(-200)
public class AuditCorrelationFilter extends OncePerRequestFilter {
    /**
     * Chức năng: Trích xuất hoặc sinh mới X-Correlation-Id cho từng HTTP request và gắn vào response.
     * Đầu vào / Annotation: @Override ghi đè doFilterInternal của OncePerRequestFilter (chạy 1 lần/request).
     * Xử lý & Kết quả: Lưu ID vào AuditCorrelation (ThreadLocal), cho request đi tiếp và dọn dẹp ở khối finally.
     */
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        UUID id;
        // Ưu tiên lấy X-Correlation-Id hợp lệ từ header request; nếu thiếu hoặc sai định dạng thì tạo UUID mới
        try{id=UUID.fromString(request.getHeader("X-Correlation-Id"));}catch(RuntimeException ex){id=UUID.randomUUID();}
        AuditCorrelation.set(id);response.setHeader("X-Correlation-Id",id.toString());
        // Gắn mã truy vết trong suốt quá trình xử lý request và xóa khỏi ThreadLocal khi kết thúc để tránh rò rỉ
        try{chain.doFilter(request,response);}finally{AuditCorrelation.clear();}
    }
}
