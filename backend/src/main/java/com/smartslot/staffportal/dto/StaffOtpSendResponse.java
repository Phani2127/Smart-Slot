package com.smartslot.staffportal.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record StaffOtpSendResponse(
        String message,
        List<String> sentToMasked,
        int expiresInMinutes,
        String devOtp
) {
    public StaffOtpSendResponse(String message, List<String> sentToMasked, int expiresInMinutes) {
        this(message, sentToMasked, expiresInMinutes, null);
    }
}
