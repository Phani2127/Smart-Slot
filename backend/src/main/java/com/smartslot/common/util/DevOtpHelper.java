package com.smartslot.common.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Guards dev-only OTP previews so raw OTP codes are returned in API responses
 * strictly during non-production environments (dev, Cloudflare tunnel under dev, and test).
 * Production profiles ("prod" / "production") and unset profiles NEVER expose OTPs.
 */
@Component
public class DevOtpHelper {

    private final Environment environment;
    private final boolean showDevOtp;

    public DevOtpHelper(Environment environment,
                        @Value("${app.auth.show-dev-otp:false}") boolean showDevOtp) {
        this.environment = environment;
        this.showDevOtp = showDevOtp;
    }

    /** Creates a helper with fixed visibility (useful in unit tests). */
    public static DevOtpHelper fixed(boolean visible) {
        return new DevOtpHelper(null, visible) {
            @Override
            public boolean isVisible() {
                return visible;
            }
        };
    }

    public boolean isVisible() {
        if (!showDevOtp || environment == null) {
            return false;
        }
        boolean isDevOrTest = environment.acceptsProfiles(Profiles.of("dev", "test"));
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod", "production"));
        return isDevOrTest && !isProd;
    }

    public String exposeIfAllowed(String otp) {
        return isVisible() ? otp : null;
    }
}
