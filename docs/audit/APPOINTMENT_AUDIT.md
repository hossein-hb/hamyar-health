# Appointment Audit Checkpoint

## Endpoints
- GET /appointments
- POST /appointments
- GET /appointments/{id}
- POST /appointments/preview
- PATCH /appointments/{id}/cancel
- PATCH /appointments/{id}/reschedule
- PATCH /appointments/{id}/complete
- POST /appointments/{id}/review
- GET /appointments/{id}/session
- PUT /appointments/{id}/session/link
- PUT /appointments/{id}/share-summary

## Status
All endpoints remain UNVERIFIED due to time constraints.

## Batch 1
- GET /appointments: PARTIAL (frontend service listMyAppointments; UI in MySchedulePage unverified)
- POST /appointments: PARTIAL (frontend service bookAppointment; UI in DoctorBookingPage unverified)
- GET /appointments/{id}: PARTIAL (frontend service getAppointment; UI call sites unverified)

## Batch 2
- POST /appointments/preview: PARTIAL (frontend service previewAppointment; UI call sites unverified)
- PATCH /appointments/{id}/cancel: PARTIAL (frontend service cancelAppointment; UI call sites unverified)
- PATCH /appointments/{id}/reschedule: PARTIAL (frontend service rescheduleAppointment; UI call sites unverified)

## Batch 3
- PATCH /appointments/{id}/complete: PARTIAL (frontend service completeAppointment; UI call sites unverified)
- POST /appointments/{id}/review: PARTIAL (frontend service createReview; UI call sites unverified)
- GET /appointments/{id}/session: PARTIAL (frontend service getSessionInfo; UI call sites unverified)

## Batch 4
- GET /appointments/{id}/session: PARTIAL (frontend service getSessionInfo; UI call sites unverified)
- PUT /appointments/{id}/session/link: PARTIAL (frontend service updateSessionLink; UI call sites unverified)
- PUT /appointments/{id}/share-summary: PARTIAL (frontend service shareAssessmentSummary; UI call sites unverified)

## UI Evidence Resolution
No user-accessible call chains verified beyond existing pages. All remain PARTIAL/MISSING.
