package ir.ArkByte.hamyar.common.config;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import ir.ArkByte.hamyar.common.web.SortWhitelistArgumentResolver;

/**
 * MVC wiring that is not security related.
 *
 * <p>Registers the sort whitelist ahead of Spring Data's own pageable resolver, so
 * {@code ?sort=<unknown>} answers 400 instead of failing inside the repository.</p>
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(0, new SortWhitelistArgumentResolver());
    }
}
