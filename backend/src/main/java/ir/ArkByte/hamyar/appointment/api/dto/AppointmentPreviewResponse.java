package ir.ArkByte.hamyar.appointment.api.dto;

import java.util.List;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;

/** Side-effect-free booking summary (API 3.5.1). */
public record AppointmentPreviewResponse(
        DoctorSummaryResponse doctor,
        SlotTimeResponse slot,
        ConsultationType sessionType,
        AttendanceResponse attendance,
        boolean assessmentShared,
        List<Integer> reminderOffsetsMinutes,
        boolean notifyFamily) {
}
