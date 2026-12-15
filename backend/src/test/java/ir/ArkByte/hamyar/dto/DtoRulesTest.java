
package ir.ArkByte.hamyar.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.Annotation;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;

import jakarta.persistence.Entity;
import jakarta.validation.constraints.Size;

/**
 * Enforces the DTO conventions of API v2 by reflection, without a Spring context or a database.
 */
class DtoRulesTest {

    private static final String BASE_PACKAGE = "ir.ArkByte.hamyar";

    /** Names that must never appear as a response component (ERD D15, D16, D21). */
    private static final Set<String> FORBIDDEN_RESPONSE_COMPONENTS = Set.of(
            "passwordHash", "password", "tokenHash", "nationalId",
            "failedLoginAttempts", "lockedUntil", "passwordChangedAt",
            "storageKey", "oldData", "newData");

    /** Own-view or secret fields that only the named response may expose. */
    private static final Map<String, Set<String>> RESTRICTED_COMPONENTS = Map.of(
            "meetingUrl", Set.of("DoctorSlotResponse"),
            "joinUrl", Set.of("SessionInfoResponse"),
            "licenseNumber", Set.of("DoctorOwnProfileResponse", "AdminDoctorSummaryResponse"),
            "symptomText", Set.of("SharedSummaryResponse"),
            "text", Set.of("AssessmentResponse"));

    /** Client-supplied fields that would let a caller control identifiers or state. */
    private static final Set<String> FORBIDDEN_REQUEST_COMPONENTS = Set.of(
            "id", "userId", "patientId", "status", "isActive", "isApproved",
            "verificationStatus", "createdAt");

    @Test
    void everyDtoRecordIsNamedRequestResponseOrParams() {
        List<Class<?>> records = dtoRecords();

        assertTrue(records.size() >= 60,
                "expected the complete DTO layer, found only " + records.size() + " records");

        for (Class<?> record : records) {
            // Nested records مثل Turn بخشی از DTO والد هستند.
            if (record.getEnclosingClass() != null) {
                continue;
            }

            String name = record.getSimpleName();

            // AssistantReply نام معتبر DTO در ماژول Assistant است.
            assertTrue(
                    name.endsWith("Request")
                            || name.endsWith("Response")
                            || name.endsWith("Params")
                            || name.equals("AssistantReply"),
                    name + " must end with Request, Response or Params"
            );
        }
    }

    @Test
    void responsesNeverExposeForbiddenComponents() {
        for (Class<?> record : dtoRecords()) {
            if (!record.getSimpleName().endsWith("Response")) {
                continue;
            }

            for (RecordComponent component : record.getRecordComponents()) {
                String name = component.getName();
                assertFalse(FORBIDDEN_RESPONSE_COMPONENTS.contains(name),
                        record.getSimpleName() + " exposes " + name);

                Set<String> allowedIn = RESTRICTED_COMPONENTS.get(name);
                if (allowedIn != null) {
                    assertTrue(allowedIn.contains(record.getSimpleName()),
                            record.getSimpleName() + " must not expose " + name);
                }
            }
        }
    }

    @Test
    void responsesCarryNoBeanValidation() {
        for (Class<?> record : dtoRecords()) {
            if (!record.getSimpleName().endsWith("Response")) {
                continue;
            }

            for (RecordComponent component : record.getRecordComponents()) {
                for (Annotation annotation : component.getAnnotations()) {
                    assertFalse(annotation.annotationType().getName().startsWith("jakarta.validation"),
                            record.getSimpleName() + "." + component.getName()
                                    + " carries " + annotation.annotationType().getSimpleName());
                }
            }
        }
    }

    @Test
    void requestsNeverCarryIdentifiersOrState() {
        for (Class<?> record : dtoRecords()) {
            if (!record.getSimpleName().endsWith("Request")) {
                continue;
            }

            for (RecordComponent component : record.getRecordComponents()) {
                String name = component.getName();

                // AdminUpdateUserStatusRequest.isActive is the documented admin control of API 3.7.4.
                boolean documentedAdminFlag = record.getSimpleName().equals("AdminUpdateUserStatusRequest")
                        && name.equals("isActive");
                // UpdateTicketStatusRequest.status is the documented target status of the admin transition.
                boolean documentedTicketStatus = record.getSimpleName().equals("UpdateTicketStatusRequest")
                        && name.equals("status");
                documentedAdminFlag = documentedAdminFlag || documentedTicketStatus;

                assertFalse(FORBIDDEN_REQUEST_COMPONENTS.contains(name) && !documentedAdminFlag,
                        record.getSimpleName() + " accepts " + name + " from the client");
            }
        }
    }

    @Test
    void componentsAreTypedAndClean() {
        for (Class<?> record : dtoRecords()) {
            for (RecordComponent component : record.getRecordComponents()) {
                Class<?> type = component.getType();
                String where = record.getSimpleName() + "." + component.getName();

                assertNotEquals(Object.class, type, where + " must not be Object");
                assertNotEquals(Double.class, type, where + " must not be Double");
                assertNotEquals(double.class, type, where + " must not be double");
                assertFalse(type.isAnnotationPresent(Entity.class), where + " must not be an entity");

                if (Collection.class.isAssignableFrom(type)) {
                    Type generic = component.getGenericType();
                    assertTrue(generic instanceof ParameterizedType,
                            where + " must not be a raw collection");
                }

                if (component.isAnnotationPresent(Size.class)) {
                    assertEquals(String.class, type, where + " may only use @Size on a String");
                }
            }
        }
    }

    private static List<Class<?>> dtoRecords() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter((metadataReader, factory) -> true);

        List<Class<?>> records = new ArrayList<>();

        for (var candidate : scanner.findCandidateComponents(BASE_PACKAGE)) {
            String className = candidate.getBeanClassName();
            String packageName = className.substring(0, className.lastIndexOf('.'));

            if (!packageName.startsWith(BASE_PACKAGE + ".common") && !packageName.contains(".api.dto")) {
                continue;
            }

            try {
                Class<?> type = Class.forName(className);
                if (type.isRecord()) {
                    records.add(type);
                }
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }

        return records;
    }
}
