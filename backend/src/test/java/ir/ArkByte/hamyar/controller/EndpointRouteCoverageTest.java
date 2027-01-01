package ir.ArkByte.hamyar.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import ir.ArkByte.hamyar.admin.api.AdminAppointmentController;
import ir.ArkByte.hamyar.admin.api.AdminController;
import ir.ArkByte.hamyar.appointment.api.AppointmentController;
import ir.ArkByte.hamyar.appointment.api.BookingProposalController;
import ir.ArkByte.hamyar.appointment.api.FallbackLinkController;
import ir.ArkByte.hamyar.appointment.api.MedicalDocumentController;
import ir.ArkByte.hamyar.appointment.api.PrescriptionDocumentController;
import ir.ArkByte.hamyar.appointment.api.ReviewController;
import ir.ArkByte.hamyar.appointment.api.SessionController;
import ir.ArkByte.hamyar.appointment.api.SharedSummaryController;
import ir.ArkByte.hamyar.assessment.api.AssessmentController;
import ir.ArkByte.hamyar.auth.api.AuthController;
import ir.ArkByte.hamyar.doctor.api.AvailabilitySlotController;
import ir.ArkByte.hamyar.doctor.api.DoctorController;
import ir.ArkByte.hamyar.doctor.api.SpecialtyController;
import ir.ArkByte.hamyar.notification.api.NotificationController;
import ir.ArkByte.hamyar.payment.api.AdminPaymentController;
import ir.ArkByte.hamyar.payment.api.AdminTransactionController;
import ir.ArkByte.hamyar.payment.api.PaymentController;
import ir.ArkByte.hamyar.reminder.api.ReminderController;
import ir.ArkByte.hamyar.reminder.api.ScheduleController;
import ir.ArkByte.hamyar.ticket.api.AdminTicketController;
import ir.ArkByte.hamyar.ticket.api.TicketController;
import ir.ArkByte.hamyar.user.api.UserController;
import ir.ArkByte.hamyar.wallet.api.DoctorWalletController;
import ir.ArkByte.hamyar.wallet.api.WalletController;

/**
 * Guards the mapping table: every endpoint of the API document must still be served by a route.
 *
 * <p>Reads the annotations reflectively instead of starting a context, so a removed or renamed
 * mapping fails here with the endpoint id in the message.</p>
 */
class EndpointRouteCoverageTest {

    private static final Class<?>[] CONTROLLERS = {
            AuthController.class, UserController.class, SpecialtyController.class,
            DoctorController.class, AvailabilitySlotController.class, AppointmentController.class,
            SessionController.class, FallbackLinkController.class, BookingProposalController.class,
            ReviewController.class,
            MedicalDocumentController.class, PrescriptionDocumentController.class,
            SharedSummaryController.class, ReminderController.class, ScheduleController.class,
            NotificationController.class,
            AssessmentController.class, AdminController.class, AdminAppointmentController.class,
            WalletController.class, DoctorWalletController.class,
            PaymentController.class, AdminPaymentController.class, AdminTransactionController.class,
            TicketController.class,
            AdminTicketController.class
    };

    /** Endpoint id | HTTP method | path. */
    private static final String[][] EXPECTED = {
            {"2.1.1", "POST", "/auth/register"},
            {"3.1.1", "POST", "/auth/doctor/register"},
            {"2.1.2", "POST", "/auth/login"},
            {"2.1.3", "POST", "/auth/refresh"},
            {"2.1.4", "POST", "/auth/logout"},
            {"2.1.5", "GET", "/users/me"},
            {"2.1.6", "PUT", "/users/me"},
            {"3.1.2", "PUT", "/users/me/password"},
            {"3.1.3", "DELETE", "/users/me"},
            {"2.1.7", "GET", "/users/me/preferences"},
            {"2.1.8", "PUT", "/users/me/preferences"},
            {"4.3.1", "GET", "/users/me/data-export"},
            {"2.2.2", "GET", "/reminders"},
            {"2.2.3", "GET", "/reminders/today"},
            {"2.2.4", "GET", "/reminders/{id}"},
            {"2.2.6", "PATCH", "/reminders/{id}/complete"},
            {"2.2.8", "PATCH", "/reminders/{id}/dismiss"},
            {"2.2.10", "PATCH", "/reminders/{id}/lead-time"},
            {"2.3.1", "GET", "/schedule"},
            {"3.3.1", "GET", "/notifications"},
            {"3.3.2", "PATCH", "/notifications/{id}/read"},
            {"3.3.3", "POST", "/notifications/read-all"},
            {"3.4.1", "GET", "/specialties"},
            {"3.4.2", "GET", "/doctors"},
            {"3.4.3", "GET", "/doctors/{id}"},
            {"3.4.4", "GET", "/doctors/{id}/slots"},
            {"3.4.5", "GET", "/doctors/{id}/next-available"},
            {"3.4.6", "GET", "/doctors/nearby"},
            {"3.4.7", "GET", "/doctors/me/profile"},
            {"3.4.8", "PUT", "/doctors/me/profile"},
            {"3.4.9", "POST", "/doctors/me/slots"},
            {"3.4.10", "POST", "/doctors/me/slots/bulk"},
            {"3.4.11", "GET", "/doctors/me/slots"},
            {"3.4.12", "PUT", "/doctors/me/slots/{slotId}"},
            {"3.4.13", "DELETE", "/doctors/me/slots/{slotId}"},
            {"3.4.14", "GET", "/doctors/me/appointments"},
            {"3.4.15", "GET", "/doctors/me/appointments/{id}/patient-summary"},
            {"3.5.1", "POST", "/appointments/preview"},
            {"3.5.2", "POST", "/appointments"},
            {"3.5.3", "GET", "/appointments"},
            {"3.5.4", "GET", "/appointments/{id}"},
            {"3.5.5", "PATCH", "/appointments/{id}/reschedule"},
            {"3.5.6", "PATCH", "/appointments/{id}/cancel"},
            {"3.5.7", "PATCH", "/appointments/{id}/complete"},
            {"3.5.8", "PUT", "/appointments/{id}/share-summary"},
            {"3.5.9", "GET", "/appointments/{id}/session"},
            {"3.5.10", "PUT", "/appointments/{id}/session/link"},
            {"FALLBACK-1", "GET", "/appointments/{id}/session/fallback-link"},
            {"FALLBACK-2", "PUT", "/appointments/{id}/session/fallback-link"},
            {"3.6.1", "POST", "/voice-assistant/appointments"},
            {"3.6.2", "GET", "/voice-assistant/appointments/{proposalId}"},
            {"3.6.3", "PUT", "/voice-assistant/appointments/{proposalId}"},
            {"3.6.4", "POST", "/voice-assistant/appointments/{proposalId}/confirm"},
            {"3.6.5", "DELETE", "/voice-assistant/appointments/{proposalId}"},
            {"3.7.1", "GET", "/admin/doctors"},
            {"3.7.2", "PATCH", "/admin/doctors/{id}/verify"},
            {"3.7.3", "PATCH", "/admin/doctors/{id}/reject"},
            {"3.7.4", "PATCH", "/admin/users/{id}/status"},
            {"3.7.5", "POST", "/admin/specialties"},
            {"3.7.6", "PUT", "/admin/specialties/{id}"},
            {"3.7.7", "GET", "/admin/reviews"},
            {"3.7.8", "PATCH", "/admin/reviews/{id}/approve"},
            {"4.1.1", "POST", "/assessments"},
            {"4.1.2", "POST", "/assessments/voice"},
            {"4.1.3", "GET", "/assessments"},
            {"4.1.4", "GET", "/assessments/{id}"},
            {"4.1.5", "POST", "/assessments/{id}/book"},
            {"4.1.6", "POST", "/assessments/{id}/feedback"},
            {"4.1.7", "DELETE", "/assessments/{id}"},
            {"4.2.1", "GET", "/admin/assessment-scenarios"},
            {"ADMIN-APPT-1", "GET", "/admin/appointments"},
            {"4.3.2", "POST", "/appointments/{id}/review"},
            {"4.3.3", "GET", "/doctors/{id}/reviews"},
            {"4.3.4", "DELETE", "/reviews/{id}"},
            {"WALLET-1", "GET", "/wallet"},
            {"WALLET-2", "GET", "/wallet/transactions"},
            {"WALLET-3", "POST", "/wallet/topup"},
            {"DOCTOR-WALLET-1", "GET", "/wallet/doctor"},
            {"DOCTOR-WALLET-2", "GET", "/wallet/doctor/transactions"},
            {"PAYMENT-1", "POST", "/payments/initiate"},
            {"PAYMENT-2", "GET", "/payments/callback"},
            {"PAYMENT-3", "POST", "/payments/{id}/approve"},
            {"PAYMENT-4", "POST", "/payments/{id}/reject"},
            {"PAYMENT-5", "GET", "/payments"},
            {"PAYMENT-6", "GET", "/payments/{id}"},
            {"PAYMENT-7", "GET", "/admin/payments"},
            {"PAYMENT-8", "GET", "/admin/payments/{id}/logs"},
            {"ADMIN-TXN-1", "GET", "/admin/transactions"},
            {"TICKET-1", "POST", "/tickets"},
            {"TICKET-2", "GET", "/tickets"},
            {"TICKET-3", "GET", "/tickets/{id}"},
            {"TICKET-4", "GET", "/tickets/meta"},
            {"TICKET-5", "GET", "/admin/tickets"},
            {"TICKET-6", "GET", "/admin/tickets/stats"},
            {"TICKET-7", "GET", "/admin/tickets/{id}"},
            {"TICKET-8", "PATCH", "/admin/tickets/{id}/status"},
            {"TICKET-9", "PATCH", "/admin/tickets/{id}/priority"},
            {"TICKET-10", "POST", "/admin/tickets/{id}/messages"},
            {"HM08-1", "POST", "/appointments/{id}/documents"},
            {"HM08-2", "GET", "/appointments/{id}/documents"},
            {"HM08-3", "GET", "/documents/{id}"},
            {"HM08-4", "GET", "/documents/{id}/download"},
            {"HM09-1", "POST", "/appointments/{id}/prescription-documents"},
            {"HM09-2", "GET", "/appointments/{id}/prescription-documents"},
            {"HM09-3", "GET", "/prescription-documents/{id}"},
            {"HM09-4", "GET", "/prescription-documents/{id}/download"}
    };

    @Test
    @DisplayName("every documented endpoint is mapped by a controller")
    void allDocumentedEndpointsAreMapped() {
        Set<String> routes = new TreeSet<>();
        for (Class<?> controller : CONTROLLERS) {
            String base = firstPath(AnnotatedElementUtils.findMergedAnnotation(controller,
                    RequestMapping.class));
            for (Method method : controller.getDeclaredMethods()) {
                collect(method, base, routes);
            }
        }

        StringBuilder missing = new StringBuilder();
        for (String[] expected : EXPECTED) {
            String route = expected[1] + " " + expected[2];
            if (!routes.contains(route)) {
                missing.append("\n  ").append(expected[0]).append(" ").append(route);
            }
        }
        assertTrue(missing.isEmpty(), "endpoints without a route:" + missing);
    }

    private static void collect(Method method, String base, Set<String> routes) {
        record Mapping(String httpMethod, String[] paths) {
        }
        Mapping mapping = null;
        GetMapping get = AnnotatedElementUtils.findMergedAnnotation(method, GetMapping.class);
        if (get != null) {
            mapping = new Mapping("GET", paths(get.path(), get.value()));
        }
        PostMapping post = AnnotatedElementUtils.findMergedAnnotation(method, PostMapping.class);
        if (post != null) {
            mapping = new Mapping("POST", paths(post.path(), post.value()));
        }
        PutMapping put = AnnotatedElementUtils.findMergedAnnotation(method, PutMapping.class);
        if (put != null) {
            mapping = new Mapping("PUT", paths(put.path(), put.value()));
        }
        PatchMapping patch = AnnotatedElementUtils.findMergedAnnotation(method, PatchMapping.class);
        if (patch != null) {
            mapping = new Mapping("PATCH", paths(patch.path(), patch.value()));
        }
        DeleteMapping delete = AnnotatedElementUtils.findMergedAnnotation(method, DeleteMapping.class);
        if (delete != null) {
            mapping = new Mapping("DELETE", paths(delete.path(), delete.value()));
        }
        RequestMapping request = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
        if (mapping == null && request != null && request.method().length > 0) {
            mapping = new Mapping(request.method()[0].name(), paths(request.path(), request.value()));
        }
        if (mapping == null) {
            return;
        }
        String[] methodPaths = mapping.paths().length == 0 ? new String[]{""} : mapping.paths();
        for (String methodPath : methodPaths) {
            routes.add(mapping.httpMethod() + " " + (base + methodPath));
        }
    }

    private static String firstPath(RequestMapping mapping) {
        if (mapping == null) {
            return ""; // controllers without a class-level @RequestMapping
        }
        String[] candidates = paths(mapping.path(), mapping.value());
        return candidates.length == 0 ? "" : candidates[0];
    }

    private static String[] paths(String[] path, String[] value) {
        return path.length > 0 ? path : value;
    }
}
