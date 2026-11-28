package ir.ArkByte.hamyar.common.web;

import java.util.List;
import java.util.Set;

import org.springframework.core.MethodParameter;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import ir.ArkByte.hamyar.common.exception.InvalidSortPropertyException;

/**
 * Resolves {@link Pageable} exactly like Spring Data, then rejects a {@code sort} that is not on the
 * whitelist.
 *
 * <p>Without this, {@code ?sort=nonsense} reaches the repository and surfaces as a 500. The
 * whitelist is the union of properties the pageable endpoints actually expose; a client asking for
 * anything else gets a 400 (API contract: invalid input is never a server error).</p>
 */
public class SortWhitelistArgumentResolver implements HandlerMethodArgumentResolver {

    /** Properties a client may sort on (first segment of a nested path). */
    public static final Set<String> ALLOWED_PROPERTIES = Set.of(
            "id", "createdAt", "updatedAt", "startAt", "endAt", "remindAt",
            "status", "name", "title", "rating", "fullName", "email");

    private final PageableHandlerMethodArgumentResolver delegate =
            new PageableHandlerMethodArgumentResolver();

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return delegate.supportsParameter(parameter);
    }

    @Override
    public Pageable resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                    NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Pageable pageable = delegate.resolveArgument(parameter, mavContainer, webRequest, binderFactory);
        if (pageable == null) {
            return null;
        }
        requireAllowed(pageable.getSort());
        return pageable;
    }

    private static void requireAllowed(Sort sort) {
        if (sort == null) {
            return;
        }
        List<String> rejected = sort.stream()
                .map(Sort.Order::getProperty)
                .filter(property -> !ALLOWED_PROPERTIES.contains(rootOf(property)))
                .toList();
        if (!rejected.isEmpty()) {
            throw new InvalidSortPropertyException(rejected);
        }
    }

    private static String rootOf(String property) {
        int separator = property.indexOf('.');
        return separator < 0 ? property : property.substring(0, separator);
    }
}
