package com.smartslot.admin.repository;

import com.smartslot.admin.entity.PlatformSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlatformSettingRepository extends JpaRepository<PlatformSetting, Short> {
}
