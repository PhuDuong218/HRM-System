package com.hrm.enums;

/**
 * Enum biểu diễn trạng thái hiệu lực của hợp đồng lao động trong quản lý nhân sự.
 * Các giá trị: DA_KY (đã ký và đang có hiệu lực), DA_KET_THUC (đã hết hạn hoặc hoàn thành), DA_HUY (đã bị hủy bỏ).
 */
public enum ContractStatus {
    // DA_KY: Đã ký kết | DA_KET_THUC: Đã kết thúc/hết hạn | DA_HUY: Đã hủy hợp đồng
    DA_KY, DA_KET_THUC, DA_HUY
}
