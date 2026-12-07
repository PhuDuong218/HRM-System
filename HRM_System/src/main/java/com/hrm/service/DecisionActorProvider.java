package com.hrm.service;
import com.hrm.dto.DecisionActor;
/**
 * Interface cung cấp thông tin người thực hiện (actor) cho nghiệp vụ quyết định nhân sự (khen thưởng, kỷ luật, bồi thường).
 * Tách riêng hợp đồng lấy thông tin bảo mật giúp tầng service dễ kiểm thử và gắn kết với SecurityContext thực tế.
 */
public interface DecisionActorProvider {
    // Adapter thật phải lấy từ SecurityContext và kiểm tra quyền quản lý đã được nhóm chốt.
    /**
     * Chức năng: Lấy thông tin người quản lý đang thực hiện thao tác và kiểm tra quyền quản lý hợp lệ.
     * Xử lý & Kết quả: Triển khai thực tế đọc từ ngữ cảnh bảo mật hiện tại và trả về {@code DecisionActor}.
     *
     * @return thông tin tài khoản/nhân sự quản lý đang thao tác
     */
    DecisionActor requireManager();
}