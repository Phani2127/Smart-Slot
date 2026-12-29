package com.smartslot.admin.service;

import com.smartslot.admin.dto.AdminSettingsResponse;
import com.smartslot.admin.dto.UpdateAdminSettingsRequest;
import com.smartslot.admin.entity.PlatformSetting;
import com.smartslot.admin.repository.PlatformSettingRepository;
import com.smartslot.security.UserPrincipal;
import com.smartslot.user.entity.User;
import com.smartslot.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
public class AdminSettingsService {

    private final PlatformSettingRepository settingRepository;
    private final UserService userService;
    private final Clock clock;

    public AdminSettingsService(PlatformSettingRepository settingRepository,
                                UserService userService,
                                Clock clock) {
        this.settingRepository = settingRepository;
        this.userService = userService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdminSettingsResponse getSettings() {
        PlatformSetting setting = settingRepository.findById(PlatformSetting.SINGLETON_ID)
                .orElseGet(() -> new PlatformSetting(true));
        return new AdminSettingsResponse(setting.isAiDashboardEnabled(), setting.getUpdatedAt());
    }

    @Transactional
    public AdminSettingsResponse updateSettings(UserPrincipal actor, UpdateAdminSettingsRequest req) {
        PlatformSetting setting = settingRepository.findById(PlatformSetting.SINGLETON_ID)
                .orElseGet(() -> new PlatformSetting(true));
        setting.setAiDashboardEnabled(Boolean.TRUE.equals(req.aiDashboardEnabled()));
        User admin = userService.findByIdOrThrow(actor.getId());
        setting.setUpdatedBy(admin);
        setting.setUpdatedAt(Instant.now(clock));
        PlatformSetting saved = settingRepository.save(setting);
        return new AdminSettingsResponse(saved.isAiDashboardEnabled(), saved.getUpdatedAt());
    }
}
