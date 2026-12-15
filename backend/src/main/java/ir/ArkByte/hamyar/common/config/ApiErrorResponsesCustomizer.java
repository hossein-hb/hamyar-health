package ir.ArkByte.hamyar.common.config;

import java.time.OffsetDateTime;
import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.DateTimeSchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

/**
 * Documents shared error responses and CSRF requirements across API operations.
 *
 * <p>The matrix follows what {@code GlobalExceptionHandler} and {@code SecurityConfig} really do,
 * so nothing here is aspirational. State-changing operations also expose the required CSRF header
 * in the generated contract; the {@code /webhooks/jaas} route is the documented exception.</p>
 *
 * <ul>
 *   <li>400 {@code VAL-001} on every operation - unreadable body, wrong parameter type, missing
 *       query parameter or required header;</li>
 *   <li>422 {@code VAL-010} when the operation binds a body or parameters - bean validation,
 *       including the {@code @AssertTrue} cross-field rules;</li>
 *   <li>401 {@code AUTH-002} on secured operations; 403 {@code AUTH-011} on secured operations or
 *       state-changing operations (role/ownership denial or CSRF rejection);</li>
 *   <li>404 {@code RES-001} when the path carries an {@code {id}};</li>
 *   <li>405 {@code VAL-001} on every operation - the path exists but not for the method sent, and
 *       the {@code Allow} header lists the methods it serves;</li>
 *   <li>409 on state-changing methods - operation-specific conflicts such as duplicate or
 *       idempotency conflicts ({@code BIZ-001}), booking-slot conflicts ({@code BIZ-002}), time
 *       overlap ({@code BIZ-003}), or invalid state transitions ({@code BIZ-004});</li>
 *   <li>413 {@code VAL-003} and 415 {@code VAL-002} on {@code multipart/form-data} uploads;</li>
 *   <li>500 {@code SRV-001} on every operation.</li>
 * </ul>
 *
 * <p>Responses declared on the operation itself win: this customiser only fills the gaps, so
 * endpoint-specific codes (503 {@code SRV-002}, 403 {@code AUTH-012}, ...) stay where they belong.
 * </p>
 */
@Component
public class ApiErrorResponsesCustomizer implements OpenApiCustomizer {

    private static final String JSON = "application/json";
    private static final String MULTIPART = "multipart/form-data";

    @Override
    public void customise(OpenAPI openApi) {
        if (openApi.getPaths() == null) {
            return;
        }
        openApi.getPaths().forEach((path, item) ->
                item.readOperationsMap().forEach((method, operation) ->
                        decorate(path, method, operation)));
    }

    private void decorate(String path, PathItem.HttpMethod method, Operation operation) {
        ApiResponses responses = operation.getResponses() == null
                ? new ApiResponses()
                : operation.getResponses();
        operation.setResponses(responses);

        List<io.swagger.v3.oas.models.parameters.Parameter> parameters =
                operation.getParameters() == null ? List.of() : operation.getParameters();
        boolean hasBody = operation.getRequestBody() != null;
        boolean secured = operation.getSecurity() != null && !operation.getSecurity().isEmpty();
        boolean hasPathVariable = parameters.stream()
                .anyMatch(parameter -> "path".equals(parameter.getIn()));
        boolean multipart = hasBody && operation.getRequestBody().getContent() != null
                && operation.getRequestBody().getContent().containsKey(MULTIPART);
        boolean stateChanging = isStateChanging(method);
        boolean csrfExempt = "POST".equalsIgnoreCase(method.name())
                && "/webhooks/jaas".equals(path);

        if (stateChanging && !csrfExempt && parameters.stream().noneMatch(parameter ->
                "header".equals(parameter.getIn()) && "X-XSRF-TOKEN".equals(parameter.getName()))) {
            if (operation.getParameters() == null) {
                operation.setParameters(new java.util.ArrayList<>());
            }
            operation.addParametersItem(new Parameter()
                    .name("X-XSRF-TOKEN")
                    .in("header")
                    .required(true)
                    .description("CSRF token returned by GET /auth/csrf; the matching "
                            + "XSRF-TOKEN cookie must also be sent.")
                    .schema(new StringSchema()));
        }

        add(responses, "400", "Malformed request (`VAL-001`): the JSON body cannot be read, a "
                + "parameter has the wrong type, or a required query parameter or HTTP header is missing.");
        if (hasBody || !parameters.isEmpty()) {
            add(responses, "422", "Field validation failed (`VAL-010`): a body field, query "
                    + "parameter or cross-field rule was rejected; each failure is listed in "
                    + "`fieldErrors`.");
        }
        if (secured) {
            add(responses, "401", "Missing, invalid, expired or revoked access token "
                    + "(`AUTH-002`).");
        }
        if (secured || (stateChanging && !csrfExempt)) {
            add(responses, "403", "The caller is authenticated but not allowed (`AUTH-011`), "
                    + "or the required CSRF cookie/header pair is missing or invalid.");
        }
        if (hasPathVariable) {
            add(responses, "404", "The resource does not exist or is not visible to the caller "
                    + "(`RES-001`).");
        }
        if (stateChanging) {
            add(responses, "409", "A domain conflict rejected the change. Depending on the "
                    + "operation this can indicate duplicate/idempotency use (`BIZ-001`), a booking "
                    + "slot conflict (`BIZ-002`), overlapping time (`BIZ-003`), or an invalid state "
                    + "transition (`BIZ-004`); it is not necessarily a booking conflict.");
        }
        add(responses, "405", "The path exists but the HTTP method is not supported "
                + "(`VAL-001`); the `Allow` header lists the methods this operation serves.");
        if (multipart) {
            add(responses, "413", "The upload is larger than the configured limit (`VAL-003`).");
            add(responses, "415", "The uploaded media type is not supported (`VAL-002`).");
        }
        add(responses, "500", "Unexpected server error (`SRV-001`); the cause is logged and never "
                + "returned to the client.");
        responses.forEach((code, response) -> {
            if (!isErrorStatus(code)) {
                return;
            }
            Content content = response.getContent();
            if (content == null) {
                content = new Content();
            }
            if (!content.containsKey(JSON)) {
                content.addMediaType(JSON, new MediaType().schema(errorSchema()));
                response.setContent(content);
            }
        });
    }

    private static boolean isErrorStatus(String code) {
        try {
            return Integer.parseInt(code) >= 400;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static boolean isStateChanging(PathItem.HttpMethod method) {
        return method == PathItem.HttpMethod.POST || method == PathItem.HttpMethod.PUT
                || method == PathItem.HttpMethod.PATCH || method == PathItem.HttpMethod.DELETE;
    }

    /** Keeps an explicitly documented response untouched. */
    private static void add(ApiResponses responses, String code, String description) {
        if (responses.containsKey(code)) {
            return;
        }
        ApiResponse response = new ApiResponse().description(description);
        if (!"204".equals(code)) {
            response.content(new Content().addMediaType(JSON, new MediaType().schema(errorSchema())));
        }
        responses.addApiResponse(code, response);
    }

    /** The error envelope of {@code ErrorResponse}, spelled out once for every operation. */
    private static Schema<?> errorSchema() {
        ObjectSchema fieldError = new ObjectSchema();
        fieldError.setDescription("One rejected input field.");
        fieldError.addProperty("field", string("Name of the rejected field or parameter.",
                "remindAt"));
        fieldError.addProperty("message", string("Why the value was rejected.",
                "must be a future date"));
        fieldError.setRequired(List.of("field", "message"));

        ArraySchema fieldErrors = new ArraySchema();
        fieldErrors.setDescription("Always an array; empty for failures that are not about a "
                + "single field.");
        fieldErrors.setItems(fieldError);

        DateTimeSchema timestamp = new DateTimeSchema();
        timestamp.setDescription("When the error was produced (ISO-8601, UTC).");
        timestamp.setExample(OffsetDateTime.parse("2026-11-09T07:30:00Z"));

        IntegerSchema status = new IntegerSchema();
        status.setDescription("HTTP status code, repeated inside the body.");
        status.setExample(422);

        ObjectSchema schema = new ObjectSchema();
        schema.setDescription("Standard error envelope of the API (API v2, Appendix B).");
        schema.addProperty("timestamp", timestamp);
        schema.addProperty("status", status);
        schema.addProperty("code", string("Stable machine-readable error code.",
                "VAL-010"));
        schema.addProperty("message", string("User-facing Persian description of the failure.",
                "اطلاعات ارسالی معتبر نیست"));
        schema.addProperty("fieldErrors", fieldErrors);
        schema.setRequired(List.of("timestamp", "status", "code", "message", "fieldErrors"));
        return schema;
    }

    private static StringSchema string(String description, String example) {
        StringSchema schema = new StringSchema();
        schema.setDescription(description);
        schema.setExample(example);
        return schema;
    }
}
