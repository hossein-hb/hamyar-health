package ir.ArkByte.hamyar.common.security;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.security.core.context.SecurityContextHolder;

import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.user.domain.RoleName;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final Instant NOW = Instant.parse("2026-11-09T12:00:00Z");

    @Mock private JwtAccessTokenIssuer accessTokenIssuer;
    @Mock private AccessTokenStore accessTokenStore;
    @Mock private ActiveUserDirectory activeUserDirectory;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void revokedAccessTokenDoesNotAuthenticateTheRequest() throws Exception {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(accessTokenIssuer,
                accessTokenStore, activeUserDirectory, Clock.fixed(NOW, ZoneOffset.UTC));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer revoked-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(accessTokenIssuer.verify(eq("revoked-token"), any())).thenReturn(Optional.of(
                new JwtAccessTokenIssuer.TokenClaims(17L, RoleName.PATIENT,
                        NOW.plusSeconds(900))));
        when(accessTokenStore.isActive("revoked-token")).thenReturn(false);

        filter.doFilter(request, response, new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(activeUserDirectory, never()).isActive(any());
    }
}