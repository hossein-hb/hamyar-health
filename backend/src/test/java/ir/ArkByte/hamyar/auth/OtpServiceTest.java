package ir.ArkByte.hamyar.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import ir.ArkByte.hamyar.auth.api.dto.OtpTokenResponse;
import ir.ArkByte.hamyar.auth.otp.OtpScope;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.common.exception.NotificationDeliveryException;
import ir.ArkByte.hamyar.notification.service.NotificationService;

/** The OTP service depends on the notification hub, never on a mail provider. */
@ExtendWith(MockitoExtension.class)
class OtpServiceTest {

    private static final String EMAIL = "ali@example.com";

    @Mock private StringRedisTemplate redis;
    @Mock private NotificationService notificationService;

    private OtpService otpService;

    @BeforeEach
    void setUp() {
        otpService = new OtpService(redis, notificationService);
    }

    @Test
    @DisplayName("the generated code is handed to the notification service")
    void codeGoesThroughTheNotificationService() {
        when(redis.execute(ArgumentMatchers.<RedisScript<Long>>any(),
                anyList(), any(), any(), any(), any()))
                .thenReturn(1L);

        OtpTokenResponse response = otpService.sendCode(EMAIL, OtpScope.REGISTRATION);

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(notificationService).sendOtp(eq(EMAIL), code.capture());
        assertTrue(code.getValue().matches("\\d{6}"), code.getValue());
        assertFalse(response.token().isBlank());
    }

    @Test
    @DisplayName("a failed mail releases the cooldown so the user can retry")
    void failedDeliveryReleasesTheCooldown() {
        when(redis.execute(ArgumentMatchers.<RedisScript<Long>>any(),
                anyList(), any(), any(), any(), any()))
                .thenReturn(1L);
        doThrow(new NotificationDeliveryException("mail down")).when(notificationService)
                .sendOtp(anyString(), anyString());

        assertThrows(NotificationDeliveryException.class,
                () -> otpService.sendCode(EMAIL, OtpScope.REGISTRATION));

        verify(redis).delete(anyList());
    }
}
