package com.hrm.repository.projection;

/**
 * Interface Projection của Spring Data JPA dùng để ánh xạ kết quả truy vấn thống kê hợp đồng lao động.
 * Giảm tải bộ nhớ bằng cách chỉ lấy các số liệu tổng hợp thay vì tải toàn bộ entity hợp đồng.
 */
public interface ContractStatisticsRow {

    /**
     * Chức năng: Lấy tổng số lượng hợp đồng lao động thỏa mãn điều kiện thống kê.
     * Kết quả: Tổng số hợp đồng kiểu {@link Long}.
     */
    Long getContractCount();

    /**
     * Chức năng: Lấy số lượng hợp đồng đang có hiệu lực.
     * Kết quả: Số hợp đồng đang hiệu lực kiểu {@link Long}.
     */
    Long getEffectiveCount();

    /**
     * Chức năng: Lấy số lượng hợp đồng sắp hết hạn để HR theo dõi tái ký.
     * Kết quả: Số hợp đồng sắp hết hạn kiểu {@link Long}.
     */
    Long getExpiringCount();
}
