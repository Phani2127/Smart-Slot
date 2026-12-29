package com.smartslot.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String frontendUrl,
        Cors cors,
        Jwt jwt,
        PasswordReset passwordReset,
        AdminSeed adminSeed
) {
    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }

    public record Jwt(
            String issuer,
            String secret,
            long accessTokenMinutes,
            long refreshTokenDays,
            Boolean cookieSecure,
            String cookieSameSite
    ) {
        @ConstructorBinding
        public Jwt {
        }

        public Jwt(String issuer, String secret, long accessTokenMinutes, long refreshTokenDays) {
            this(issuer, secret, accessTokenMinutes, refreshTokenDays, false, "Lax");
        }
    }

    public record PasswordReset(
            long tokenMinutes,
            String fromEmail
    ) {
    }

    public record AdminSeed(
            boolean enabled,
            String email,
            String password,
            String fullName
    ) {
    }
}
