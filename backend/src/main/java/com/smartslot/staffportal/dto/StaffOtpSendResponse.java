package com.smartslot.staffportal.dto;

import java.util.List;

public record StaffOtpSendResponse(
        String message,
        List<String> sentToMasked,
        int expiresInMinutes
) {
}
