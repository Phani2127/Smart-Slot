package com.smartslot.staffportal.dto;

import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.receipt.dto.ReceiptResponse;

public record StaffCompleteAndBillResponse(
        AppointmentResponse appointment,
        ReceiptResponse receipt
) {
}
