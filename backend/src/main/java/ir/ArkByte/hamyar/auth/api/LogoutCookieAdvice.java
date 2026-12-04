package ir.ArkByte.hamyar.auth.api;

import java.util.List;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import ir.ArkByte.hamyar.common.exception.ErrorResponse;

/**
 * Puts the cookies a logout expired onto the error body of a logout that failed.
 *
 * <p>A successful logout answers {@code 204} and the controller sets the two {@code Set-Cookie}
 * headers itself, because that response has no body to advise on. A failing one answers {@code 401}
 * with a body produced by {@code GlobalExceptionHandler}, which knows nothing about cookies; the
 * logout handler therefore records the clearing cookies on the request before it calls the service,
 * and this advice copies them onto any error body written afterwards. The status, the error code,
 * the message and the timestamp stay exactly as the central handler produced them, and no cookie
 * policy is repeated here: the recorded list comes from
 * {@link ir.ArkByte.hamyar.auth.service.AuthCookieService}.</p>
 */
@ControllerAdvice
public class LogoutCookieAdvice implements ResponseBodyAdvice<Object> {

    /** Request attribute holding the cookies to expire; set by {@code AuthController#logout}. */
    static final String CLEARED_COOKIES = LogoutCookieAdvice.class.getName() + ".clearedCookies";

    @Override
    public boolean supports(MethodParameter returnType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType,
                                  MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof ErrorResponse && request instanceof ServletServerHttpRequest servlet
                && servlet.getServletRequest().getAttribute(CLEARED_COOKIES) instanceof List<?> cookies) {
            for (Object cookie : cookies) {
                response.getHeaders().add(HttpHeaders.SET_COOKIE, cookie.toString());
            }
        }
        return body;
    }
}
