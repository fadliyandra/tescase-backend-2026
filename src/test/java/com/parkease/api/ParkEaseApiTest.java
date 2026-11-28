package com.parkease.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.parkease.api.controller.InvoiceController;
import com.parkease.api.controller.LotAvailabilityController;
import com.parkease.api.controller.ReservationController;
import com.parkease.api.dto.request.CancelReservationRequest;
import com.parkease.api.dto.request.CheckInRequest;
import com.parkease.api.dto.request.CheckOutRequest;
import com.parkease.api.dto.request.ExtendReservationRequest;
import com.parkease.api.dto.request.ReservationRequest;
import com.parkease.domain.ReservationStatus;
import com.parkease.domain.SlotStatus;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.domain.entity.ParkingLot;
import com.parkease.domain.entity.ParkingSlot;
import com.parkease.domain.entity.Reservation;
import com.parkease.exception.GlobalExceptionHandler;
import com.parkease.exception.InvalidReservationStateException;
import com.parkease.exception.ResourceNotFoundException;
import com.parkease.exception.SlotUnavailableException;
import com.parkease.service.ReservationService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@WebMvcTest(controllers = {
        LotAvailabilityController.class,
        ReservationController.class,
        InvoiceController.class
})
@Import({GlobalExceptionHandler.class, ParkEaseApiTest.TestClockConfig.class})
public class ParkEaseApiTest {

    @TestConfiguration
    static class TestClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2024-03-15T10:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ReservationService reservationService;

    @Test
    void getAvailability_returns200WithAvailableSlots() throws Exception {
        ParkingLot lot = new ParkingLot();
        lot.setLotId("LOT-JKT01");

        ParkingSlot slot = new ParkingSlot();
        slot.setLot(lot);
        slot.setSlotId("A-01");
        slot.setFloorLevel(0);
        slot.setVehicleType(VehicleType.CAR);
        slot.setStatus(SlotStatus.AVAILABLE);

        when(reservationService.findAvailableSlots(
                eq("LOT-JKT01"),
                eq(VehicleType.CAR),
                eq(LocalDateTime.of(2024, 3, 15, 9, 0, 0)),
                eq(LocalDateTime.of(2024, 3, 15, 11, 0, 0))
        )).thenReturn(List.of(slot));

        mockMvc.perform(get("/api/v1/lots/LOT-JKT01/availability")
                        .param("vehicleType", "CAR")
                        .param("startTime", "2024-03-15T09:00:00")
                        .param("endTime", "2024-03-15T11:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slotId").value("A-01"))
                .andExpect(jsonPath("$[0].floorLevel").value(0));
    }

    @Test
    void createReservation_validRequest_returns201Created() throws Exception {
        ReservationRequest request = new ReservationRequest(
                "LOT-JKT01",
                VehicleType.CAR,
                "B 1234 XYZ",
                "CUST-001",
                LocalDateTime.of(2024, 3, 15, 9, 0, 0),
                LocalDateTime.of(2024, 3, 15, 11, 0, 0)
        );

        Reservation created = sampleReservation("RES-101", ReservationStatus.PENDING, false);
        when(reservationService.createReservation(any())).thenReturn(created);
        when(reservationService.getSlotFloorLevel("LOT-JKT01", "A-01")).thenReturn(0);

        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationId").value("RES-101"))
                .andExpect(jsonPath("$.slotId").value("A-01"))
                .andExpect(jsonPath("$.floorLevel").value(0))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.plannedStartTime").value("2024-03-15T09:00:00"))
                .andExpect(jsonPath("$.plannedEndTime").value("2024-03-15T11:00:00"));
    }

    @Test
    void createReservation_invalidPayload_returns400BadRequestWithFieldErrors() throws Exception {
        String invalidJson = """
                {
                  "lotId": "invalid-lot",
                  "vehicleType": null,
                  "licensePlate": "",
                  "customerId": "",
                  "plannedStartTime": "2024-03-15T11:00:00",
                  "plannedEndTime": "2024-03-15T09:00:00"
                }
                """;

        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors[0].field").exists())
                .andExpect(jsonPath("$.errors[0].reason").exists());
    }

    @Test
    void createReservation_noAvailableSlot_returns409Conflict() throws Exception {
        ReservationRequest request = new ReservationRequest(
                "LOT-JKT01",
                VehicleType.CAR,
                "B 1234 XYZ",
                "CUST-001",
                LocalDateTime.of(2024, 3, 15, 9, 0, 0),
                LocalDateTime.of(2024, 3, 15, 11, 0, 0)
        );

        when(reservationService.createReservation(any()))
                .thenThrow(new SlotUnavailableException("No available slot"));

        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void checkIn_returns200Ok() throws Exception {
        Reservation active = sampleReservation("RES-101", ReservationStatus.ACTIVE, false);
        active.setActualStartTime(LocalDateTime.of(2024, 3, 15, 9, 5, 0));

        when(reservationService.checkIn(eq("RES-101"), any())).thenReturn(active);
        when(reservationService.getSlotFloorLevel("LOT-JKT01", "A-01")).thenReturn(0);

        CheckInRequest req = new CheckInRequest(LocalDateTime.of(2024, 3, 15, 9, 5, 0));

        mockMvc.perform(post("/api/v1/reservations/RES-101/check-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.actualStartTime").value("2024-03-15T09:05:00"));
    }

    @Test
    void checkOut_invalidState_returns422UnprocessableEntity() throws Exception {
        when(reservationService.checkOut(eq("RES-101"), any()))
                .thenThrow(new InvalidReservationStateException("Reservation is not ACTIVE"));

        CheckOutRequest req = new CheckOutRequest(LocalDateTime.of(2024, 3, 15, 12, 0, 0));

        mockMvc.perform(post("/api/v1/reservations/RES-101/check-out")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    void checkOut_success_returns200OkWithMonetaryStrings() throws Exception {
        Reservation completed = sampleReservation("RES-101", ReservationStatus.COMPLETED, false);
        completed.setActualStartTime(LocalDateTime.of(2024, 3, 15, 9, 0, 0));
        completed.setActualEndTime(LocalDateTime.of(2024, 3, 15, 12, 45, 0));

        ParkingInvoice invoice = new ParkingInvoice();
        invoice.assignGeneratedId("INV-101");
        invoice.setReservationId("RES-101");
        invoice.setCustomerId("CUST-001");
        invoice.setBilledDurationMinutes(210L);
        invoice.setBaseAmount(new BigDecimal("17500.00"));
        invoice.setOvernightSurchargeApplied(new BigDecimal("0.00"));
        invoice.setDiscountAmount(new BigDecimal("0.00"));
        invoice.setTotalAmount(new BigDecimal("17500.00"));
        invoice.setGeneratedAt(LocalDateTime.of(2024, 3, 15, 12, 45, 0));

        when(reservationService.checkOut(eq("RES-101"), any())).thenReturn(completed);
        when(reservationService.getSlotFloorLevel("LOT-JKT01", "A-01")).thenReturn(0);
        when(reservationService.getInvoiceByReservationId("RES-101")).thenReturn(invoice);

        CheckOutRequest req = new CheckOutRequest(LocalDateTime.of(2024, 3, 15, 12, 45, 0));

        mockMvc.perform(post("/api/v1/reservations/RES-101/check-out")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservation.status").value("COMPLETED"))
                .andExpect(jsonPath("$.invoice.totalAmount").value("17500.00"))
                .andExpect(jsonPath("$.invoice.baseAmount").value("17500.00"));
    }

    @Test
    void cancelReservation_returns200OkWithLateCancellationFlag() throws Exception {
        Reservation cancelled = sampleReservation("RES-101", ReservationStatus.CANCELLED, true);
        when(reservationService.cancelReservation("RES-101", "traffic")).thenReturn(cancelled);
        when(reservationService.getSlotFloorLevel("LOT-JKT01", "A-01")).thenReturn(0);

        CancelReservationRequest req = new CancelReservationRequest("traffic");

        mockMvc.perform(delete("/api/v1/reservations/RES-101")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.lateCancellation").value(true));
    }

    @Test
    void extendReservation_returns200OkWithUpdatedEndTime() throws Exception {
        LocalDateTime newEnd = LocalDateTime.of(2024, 3, 15, 13, 0, 0);
        Reservation extended = sampleReservation("RES-101", ReservationStatus.ACTIVE, false);
        extended.setPlannedEndTime(newEnd);

        when(reservationService.extendReservation("RES-101", newEnd)).thenReturn(extended);
        when(reservationService.getSlotFloorLevel("LOT-JKT01", "A-01")).thenReturn(0);

        ExtendReservationRequest req = new ExtendReservationRequest(newEnd);

        mockMvc.perform(put("/api/v1/reservations/RES-101/extend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plannedEndTime").value("2024-03-15T13:00:00"));
    }

    @Test
    void getInvoice_notFound_returns404NotFound() throws Exception {
        when(reservationService.getInvoiceByReservationId("RES-UNKNOWN"))
                .thenThrow(new ResourceNotFoundException("Invoice not found"));

        mockMvc.perform(get("/api/v1/invoices/RES-UNKNOWN"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    private Reservation sampleReservation(String id, ReservationStatus status, boolean lateCancel) {
        Reservation res = new Reservation();
        res.assignGeneratedId(id);
        res.setLotId("LOT-JKT01");
        res.setSlotId("A-01");
        res.setVehicleType(VehicleType.CAR);
        res.setLicensePlate("B 1234 XYZ");
        res.setCustomerId("CUST-001");
        res.setPlannedStartTime(LocalDateTime.of(2024, 3, 15, 9, 0, 0));
        res.setPlannedEndTime(LocalDateTime.of(2024, 3, 15, 11, 0, 0));
        res.setStatus(status);
        res.setLateCancellation(lateCancel);
        return res;
    }
}
