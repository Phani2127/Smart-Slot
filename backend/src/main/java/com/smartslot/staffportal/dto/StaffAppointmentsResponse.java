package com.smartslot.staffportal.dto;

import com.smartslot.appointment.dto.AppointmentResponse;

import java.util.List;

public record StaffAppointmentsResponse(
        List<AppointmentResponse> upcoming,
        List<AppointmentResponse> history
) {
}
