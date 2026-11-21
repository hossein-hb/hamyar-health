package ir.ArkByte.hamyar.common.mapper;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

import ir.ArkByte.hamyar.common.web.PageResponse;

/**
 * Stateless conversion of a Spring Data page into the API page envelope of API v2 Appendix C.
 * This is a utility, not a Spring bean: every mapper calls it as a static method.
 */
public final class PageMapper {

    private PageMapper() {
    }

    /**
     * Maps the content of a page and wraps it into {@link PageResponse}.
     *
     * @param page   the page of entities
     * @param mapper the entity to DTO function
     * @param <E>    entity type
     * @param <R>    response type
     * @return the API page envelope
     */
    public static <E, R> PageResponse<R> toPageResponse(Page<E> page, Function<E, R> mapper) {
        List<R> content = page.getContent().stream().map(mapper).toList();
        return new PageResponse<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
