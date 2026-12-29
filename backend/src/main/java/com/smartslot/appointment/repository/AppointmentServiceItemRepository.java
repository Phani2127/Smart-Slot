package com.smartslot.appointment.repository;

import com.smartslot.appointment.entity.AppointmentServiceItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AppointmentServiceItemRepository extends JpaRepository<AppointmentServiceItem, UUID> {

    @Query("""
            SELECT i FROM AppointmentServiceItem i
            JOIN FETCH i.service
            WHERE i.appointment.id = :appointmentId
            ORDER BY i.sortOrder ASC
            """)
    List<AppointmentServiceItem> findByAppointmentIdOrderBySortOrderAsc(@Param("appointmentId") UUID appointmentId);

    @Query("""
            SELECT i FROM AppointmentServiceItem i
            JOIN FETCH i.service
            WHERE i.appointment.id IN :appointmentIds
            ORDER BY i.appointment.id ASC, i.sortOrder ASC
            """)
    List<AppointmentServiceItem> findByAppointmentIdIn(@Param("appointmentIds") Collection<UUID> appointmentIds);
}
