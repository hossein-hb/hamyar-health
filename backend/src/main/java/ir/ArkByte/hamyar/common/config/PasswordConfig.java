package ir.ArkByte.hamyar.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing for accounts.
 *
 * <p>Spring Boot does not publish a {@link PasswordEncoder} bean on its own, so the auth service
 * would have nothing to inject. BCrypt is the documented choice of the schema
 * ({@code users.password_hash VARCHAR(255)}), keeps the salt inside the hash and is deliberately
 * slow.</p>
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
