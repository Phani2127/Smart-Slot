package com.smartslot.complaint.service;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.service.AppointmentService;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.complaint.dto.ComplaintResponse;
import com.smartslot.complaint.dto.CreateComplaintRequest;
import com.smartslot.complaint.dto.UpdateComplaintRequest;
import com.smartslot.complaint.entity.Complaint;
import com.smartslot.complaint.entity.ComplaintStatus;
import com.smartslot.complaint.repository.ComplaintRepository;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.entity.User;
import com.smartslot.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class ComplaintService {

    private final ComplaintRepository complaintRepository;
    private final ShopService shopService;
    private final AppointmentService appointmentService;
    private final UserService userService;
    private final NotificationService notificationService;
    private final Clock clock;

    public ComplaintService(ComplaintRepository complaintRepository,
                            ShopService shopService,
                            AppointmentService appointmentService,
                            UserService userService,
                            NotificationService notificationService,
                            Clock clock) {
        this.complaintRepository = complaintRepository;
        this.shopService = shopService;
        this.appointmentService = appointmentService;
        this.userService = userService;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    @Transactional
    public ComplaintResponse createComplaint(UserPrincipal reporterPrincipal, CreateComplaintRequest req) {
        Shop shop = shopService.findByIdOrThrow(req.shopId());
        User reporter = userService.findByIdOrThrow(reporterPrincipal.getId());

        Appointment appointment = null;
        if (req.appointmentId() != null) {
            appointment = appointmentService.findByIdOrThrow(req.appointmentId());
            if (!appointment.getShop().getId().equals(shop.getId())) {
                throw new BadRequestException("Appointment does not belong to the specified shop");
            }
            if (appointment.getCustomer() == null || !appointment.getCustomer().getId().equals(reporter.getId())) {
                throw new ForbiddenException("You can only link your own appointments to a complaint");
            }
        }

        Complaint complaint = complaintRepository.save(new Complaint(
                shop, reporter, appointment, req.category(), req.description().trim()
        ));
        return toResponse(complaint);
    }

    @Transactional(readOnly = true)
    public PageResponse<ComplaintResponse> listForAdmin(ComplaintStatus status, Pageable pageable) {
        Page<ComplaintResponse> page = complaintRepository
                .findByOptionalStatus(status, pageable)
                .map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public ComplaintResponse updateForAdmin(UserPrincipal adminPrincipal, UUID complaintId, UpdateComplaintRequest req) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found"));
        User admin = userService.findByIdOrThrow(adminPrincipal.getId());

        complaint.setStatus(req.status());
        complaint.setAdminNotes(req.adminNotes() == null || req.adminNotes().isBlank() ? null : req.adminNotes().trim());
        if (req.status() == ComplaintStatus.RESOLVED || req.status() == ComplaintStatus.DISMISSED) {
            complaint.setResolvedBy(admin);
            complaint.setResolvedAt(Instant.now(clock));
        } else {
            complaint.setResolvedBy(null);
            complaint.setResolvedAt(null);
        }
        complaint = complaintRepository.save(complaint);

        notificationService.notifyUser(
                complaint.getReporter(),
                NotificationType.COMPLAINT_UPDATED,
                "Complaint Status Updated",
                "Your complaint regarding " + complaint.getShop().getName() + " is now " + req.status() + ".",
                "COMPLAINT",
                complaint.getId()
        );
        return toResponse(complaint);
    }

    private ComplaintResponse toResponse(Complaint c) {
        return new ComplaintResponse(
                c.getId(),
                c.getShop().getId(),
                c.getShop().getName(),
                c.getReporter().getId(),
                c.getReporter().getFullName(),
                c.getAppointment() != null ? c.getAppointment().getId() : null,
                c.getCategory(),
                c.getDescription(),
                c.getStatus(),
                c.getAdminNotes(),
                c.getResolvedBy() != null ? c.getResolvedBy().getId() : null,
                c.getResolvedAt(),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }
}
