package com.hrm.enums;

/**
 * Enum phân loại lý do chấm dứt hợp đồng lao động trong nghiệp vụ nhân sự.
 */
public enum TerminationReasonType {
    // Hợp đồng hết thời hạn theo thỏa thuận ban đầu
    HET_HAN,
    // Hai bên thỏa thuận chấm dứt hợp đồng trước hạn
    THOA_THUAN,
    // Người lao động đơn phương chấm dứt hợp đồng
    NLD_DON_PHUONG,
    // Người sử dụng lao động đơn phương chấm dứt hợp đồng
    NSDLD_DON_PHUONG,
    // Chấm dứt hợp đồng do áp dụng hình thức kỷ luật sa thải
    SA_THAI
}
