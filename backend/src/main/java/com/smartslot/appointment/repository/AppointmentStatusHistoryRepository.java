package com.smartslot.appointment.repository;

import com.smartslot.appointment.entity.AppointmentStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AppointmentStatusHistoryRepository extends JpaRepository<AppointmentStatusHistory, UUID> {

    List<AppointmentStatusHistory> findByAppointmentIdOrderByCreatedAtAsc(UUID appointmentId);
}
