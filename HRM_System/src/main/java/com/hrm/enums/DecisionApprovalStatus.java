package com.hrm.enums;

/**
 * Enum quản lý trạng thái phê duyệt của các quyết định nhân sự (khen thưởng, kỷ luật, bồi thường).
 * Các giá trị: CHO_DUYET (đang chờ phê duyệt), DA_DUYET (đã được duyệt), TU_CHOI (bị từ chối), DA_THU_HOI (đã thu hồi sau khi ban hành).
 */
public enum DecisionApprovalStatus {
    // CHO_DUYET: Chờ duyệt | DA_DUYET: Đã duyệt | TU_CHOI: Từ chối | DA_THU_HOI: Đã thu hồi
    CHO_DUYET, DA_DUYET, TU_CHOI, DA_THU_HOI
}