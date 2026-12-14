package ir.ArkByte.hamyar.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;

/**
 * The single OpenAPI definition of the REST API.
 *
 * <p>Swagger UI is served at {@code /swagger-ui/index.html} and the machine-readable document at
 * {@code /v3/api-docs} ({@code /v3/api-docs.yaml} for YAML); both are public, see
 * {@code SecurityConfig}.</p>
 *
 * <p>The {@code bearerAuth} scheme is the only authentication mechanism of the API: the access
 * token issued by {@code /auth/login} is sent as {@code Authorization: Bearer <access_token>}. The
 * auth endpoints set the same token as an HttpOnly cookie, which the filter also accepts, but a
 * token is never written into a response body.</p>
 */
@Configuration
public class OpenApiConfig {

    /** Name the controllers reference from {@code @SecurityRequirement}. */
    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI hamyarOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Hamyar Health API")
                        .version("1.0.0")
                        .description("""
                                REST API of Hamyar, a smart health assistant for patients and their
                                doctors: account and session handling, reminders and the daily
                                schedule, doctor discovery and availability, appointments and
                                virtual sessions, in-app notifications, AI symptom assessment and
                                the admin verification and moderation console, and simulated appointment financial accounting.

                                **Authentication.** Protected endpoints expect the 15-minute access
                                token as `Authorization: Bearer <access_token>`. The token is issued
                                by `POST /auth/login` (or `/auth/register` and `/auth/refresh`) as an
                                HttpOnly cookie named `hamyar_access_token`; it is never returned in
                                a JSON body. To use *Authorize* here, sign in with the same browser,
                                copy that cookie value from the browser's developer tools, paste it
                                into *Authorize* and call the endpoint. Endpoints marked in this
                                document without the lock icon are public and need no token.

                                **Errors.** Every failure uses the same envelope:
                                `{ "timestamp", "status", "code", "message", "fieldErrors": [] }`.
                                `code` is the stable identifier (`AUTH-011`, `BIZ-004`, `VAL-010`,
                                ...); `message` is a user-facing Persian sentence for the front end.
                                The shared codes are documented once per operation by the response
                                list below, and endpoint-specific codes are named in each
                                operation's description.

                                **Pagination.** Pageable endpoints accept
                                `?page=0&size=20&sort=field,asc` and answer with the page envelope
                                `{ "content", "page", "size", "totalElements", "totalPages" }`.

                                **Roles.** `PATIENT`, `DOCTOR` and `ADMIN`. Role rules are enforced
                                per endpoint and stated in each operation's description; a caller
                                without the required role receives `403 AUTH-011`.

                                **Financial accounting.** Amounts use Toman (IRT). Wallet top-ups
                                remain separate from appointment collections. Appointment payment,
                                doctor allocations and Hamyar platform entries are simulated internal
                                accounting only: no actual bank transfer, provider-confirmed split,
                                refund or settlement is performed. Appointment payment requires a
                                booking-time price snapshot and an explicitly activated commission
                                policy. Doctor and platform ledger records are append-oriented and
                                refer to their source payment/appointment.
                                """)
                        .contact(new Contact().name("Team ArcByte").url("https://github.com/ArkByte")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("""
                                        Access token of the API (HS256 JWT, 15 minutes). Send it as
                                        `Authorization: Bearer <access_token>`. Obtain it from the
                                        `hamyar_access_token` HttpOnly cookie set by
                                        `POST /auth/login`.
                                        """)))
                // Relative to the server that serves the document, so "Try it out" always calls
                // this backend, whatever host and port it is reached on.
                .addServersItem(new Server().url("/").description("This server"));
    }
}
