package com.hrm.dto;
/**
 * DTO (Java record) đại diện cho tác nhân (người dùng) thực hiện thao tác trên quyết định nhân sự.
 *
 * @param accountId  ID tài khoản đăng nhập của người thực hiện
 * @param employeeId ID hồ sơ nhân viên tương ứng với tài khoản (nếu có)
 */
public record DecisionActor(Long accountId, Long employeeId) {}