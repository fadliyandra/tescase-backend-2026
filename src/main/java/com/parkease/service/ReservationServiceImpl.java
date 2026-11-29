package com.parkease.service;

import com.parkease.api.dto.request.ReservationRequest;
import com.parkease.domain.DomainGuard;
import com.parkease.domain.ReservationStatus;
import com.parkease.domain.SlotStatus;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.OperatingHours;
import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.domain.entity.ParkingLot;
import com.parkease.domain.entity.ParkingSlot;
import com.parkease.domain.entity.RateCard;
import com.parkease.domain.entity.Reservation;
import com.parkease.exception.InvalidReservationStateException;
import com.parkease.exception.ResourceNotFoundException;
import com.parkease.exception.SlotUnavailableException;
import com.parkease.repository.LotLockManager;
import com.parkease.repository.ParkingInvoiceRepository;
import com.parkease.repository.ParkingLotRepository;
import com.parkease.repository.ParkingSlotRepository;
import com.parkease.repository.RateCardRepository;
import com.parkease.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

@Service
//@RequiredArgsConstructor
public class ReservationServiceImpl implements ReservationService{
    private static final long CHECK_IN_GRACE_MINUTES = 30L;
    private static final long LATE_CANCELLATION_THRESHOLD_MINUTES = 30L;
    private static final EnumSet<ReservationStatus> BLOCKING_STATUSES =
            EnumSet.of(ReservationStatus.PENDING, ReservationStatus.ACTIVE);

    private final ParkingLotRepository lotRepository;
    private final ParkingSlotRepository slotRepository;
    private final ReservationRepository reservationRepository;
    private final RateCardRepository rateCardRepository;
    private final ParkingInvoiceRepository invoiceRepository;
    private final LotLockManager lockManager;
    private final BillingService billingService;
    private final Clock clock;


    public ReservationServiceImpl(
            ParkingLotRepository lotRepository,
            ParkingSlotRepository slotRepository,
            ReservationRepository reservationRepository,
            RateCardRepository rateCardRepository,
            ParkingInvoiceRepository invoiceRepository,
            LotLockManager lockManager,
            BillingService billingService,
            Clock clock
    ) {
        this.lotRepository = lotRepository;
        this.slotRepository = slotRepository;
        this.reservationRepository = reservationRepository;
        this.rateCardRepository = rateCardRepository;
        this.invoiceRepository = invoiceRepository;
        this.lockManager = lockManager;
        this.billingService = billingService;
        this.clock = clock;
    }


    @Override
    @Transactional(readOnly = true)
    public Optional<ParkingSlot> findAvailableSlot(
            String lotId,
            VehicleType vehicleType,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        DomainGuard.requireValidLotId(lotId);
        if (vehicleType == null) {
            throw new IllegalArgumentException("vehicleType must not be null");
        }
        DomainGuard.requireValidTimeWindow(startTime, endTime);

        ParkingLot lot = getLotOrThrow(lotId);
        if (!isWithinOperatingHoursList(lot.getOperatingHours(), startTime, endTime)) {
            return Optional.empty();
        }

        return findFirstFreeSlot(lotId, vehicleType, startTime, endTime);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ParkingSlot> findAvailableSlots(
            String lotId,
            VehicleType vehicleType,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        DomainGuard.requireValidLotId(lotId);
        if (vehicleType == null) {
            throw new IllegalArgumentException("vehicleType must not be null");
        }
        DomainGuard.requireValidTimeWindow(startTime, endTime);

        ParkingLot lot = getLotOrThrow(lotId);
        if (!isWithinOperatingHoursList(lot.getOperatingHours(), startTime, endTime)) {
            return List.of();
        }

        return slotRepository.findCandidateSlotsOrdered(lotId, vehicleType, SlotStatus.MAINTENANCE)
                .stream()
                //A slot may not have two PENDING or ACTIVE reservations with overlapping time windows ,
                .filter(slot -> reservationRepository.findOverlappingReservations(
                        lotId,
                        slot.getSlotId(),
                        BLOCKING_STATUSES,
                        startTime,
                        endTime
                ).isEmpty())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public int getSlotFloorLevel(String lotId, String slotId) {
        return getSlotOrThrow(lotId, slotId).getFloorLevel();
    }

    @Override
    @Transactional(readOnly = true)
    public ParkingInvoice getInvoiceByReservationId(String reservationId) {
        DomainGuard.requireNonBlank(reservationId, "reservationId");
        return invoiceRepository.findByReservationId(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found for reservationId: " + reservationId
                ));
    }

    @Override
    @Transactional
    public Reservation createReservation(ReservationRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request must not be null");
        }
        DomainGuard.requireValidLotId(request.lotId());
        DomainGuard.requireNonBlank(request.licensePlate(), "licensePlate");
        DomainGuard.requireNonBlank(request.customerId(), "customerId");
        DomainGuard.requireValidTimeWindow(request.plannedStartTime(), request.plannedEndTime());

        ParkingLot lot = getLotOrThrow(request.lotId());
        if (!isWithinOperatingHoursList(lot.getOperatingHours(), request.plannedStartTime(), request.plannedEndTime())) {
            throw new SlotUnavailableException(
                    "Requested time window is outside operating hours for lot " + request.lotId()
            );
        }

        ReentrantLock lock = lockManager.getLock(request.lotId());
        lock.lock();
        try {
            ParkingSlot selectedSlot = findFirstFreeSlot(
                    request.lotId(),
                    request.vehicleType(),
                    request.plannedStartTime(),
                    request.plannedEndTime()
            ).orElseThrow(() -> new SlotUnavailableException(
                    "No available " + request.vehicleType() + " slot in lot " + request.lotId()
                            + " for requested time window"
            ));

            Reservation reservation = new Reservation();
            reservation.assignGeneratedId("RES-" + UUID.randomUUID());
            reservation.setLotId(lot.getLotId());
            reservation.setSlotId(selectedSlot.getSlotId());
            reservation.setVehicleType(request.vehicleType());
            reservation.setLicensePlate(request.licensePlate().trim());
            reservation.setCustomerId(request.customerId().trim());
            reservation.setPlannedStartTime(request.plannedStartTime());
            reservation.setPlannedEndTime(request.plannedEndTime());
            reservation.setStatus(ReservationStatus.PENDING);
            reservation.setLateCancellation(false);

            selectedSlot.setStatus(SlotStatus.RESERVED);
            slotRepository.save(selectedSlot);

            return reservationRepository.save(reservation);
        } finally {
            lock.unlock();
        }
    }

    @Override
    @Transactional
    public Reservation checkIn(String reservationId, LocalDateTime actualStartTime) {
        DomainGuard.requireNonBlank(reservationId, "reservationId");
        if (actualStartTime == null) {
            throw new IllegalArgumentException("actualStartTime must not be null");
        }

        Reservation reservation = getReservationOrThrow(reservationId);
        ReentrantLock lock = lockManager.getLock(reservation.getLotId());
        lock.lock();
        try {
            if (!reservation.getStatus().canCheckIn()) {
                throw new InvalidReservationStateException(
                        "Reservation " + reservationId + " cannot check in from status " + reservation.getStatus()
                );
            }

            ParkingSlot slot = getSlotOrThrow(reservation.getLotId(), reservation.getSlotId());
            //A reservation can only be checked in within 30 minutes of plannedStartTime; otherwise it becomes NO_SHOW
            long minutesLate = Duration.between(reservation.getPlannedStartTime(), actualStartTime).toMinutes();

            if (minutesLate > CHECK_IN_GRACE_MINUTES) {
                reservation.setStatus(ReservationStatus.NO_SHOW);
                slot.setStatus(SlotStatus.AVAILABLE);
                slotRepository.save(slot);
                return reservationRepository.save(reservation);
            }

            reservation.setActualStartTime(actualStartTime);
            reservation.setStatus(ReservationStatus.ACTIVE);
            slot.setStatus(SlotStatus.OCCUPIED);
            slotRepository.save(slot);

            return reservationRepository.save(reservation);
        } finally {
            lock.unlock();
        }
    }

    @Override
    @Transactional
    public Reservation checkOut(String reservationId, LocalDateTime actualEndTime) {
        DomainGuard.requireNonBlank(reservationId, "reservationId");
        if (actualEndTime == null) {
            throw new IllegalArgumentException("actualEndTime must not be null");
        }

        Reservation reservation = getReservationOrThrow(reservationId);
        ReentrantLock lock = lockManager.getLock(reservation.getLotId());
        lock.lock();
        try {
            if (!reservation.getStatus().canCheckOut()) {
                throw new InvalidReservationStateException(
                        "Reservation " + reservationId + " cannot check out from status " + reservation.getStatus()
                );
            }
            if (reservation.getActualStartTime() != null && actualEndTime.isBefore(reservation.getActualStartTime())) {
                throw new IllegalArgumentException("actualEndTime must not be before actualStartTime");
            }

            ParkingSlot slot = getSlotOrThrow(reservation.getLotId(), reservation.getSlotId());

            reservation.setActualEndTime(actualEndTime);
            reservation.setStatus(ReservationStatus.COMPLETED);
            slot.setStatus(SlotStatus.AVAILABLE);
            slotRepository.save(slot);

            Reservation saved = reservationRepository.save(reservation);

            RateCard rateCard = rateCardRepository.findById(reservation.getVehicleType())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "RateCard not found for vehicleType " + reservation.getVehicleType()
                    ));

            ParkingInvoice invoice = billingService.generateInvoice(saved, rateCard);
            invoiceRepository.save(invoice);

            return saved;
        } finally {
            lock.unlock();
        }
    }

    @Override
    @Transactional
    public Reservation cancelReservation(String reservationId, String reason) {
        DomainGuard.requireNonBlank(reservationId, "reservationId");

        Reservation reservation = getReservationOrThrow(reservationId);
        ReentrantLock lock = lockManager.getLock(reservation.getLotId());
        lock.lock();
        try {
            // A reservation can only be cancelled if status is PENDING or ACTIVE
            if (!reservation.getStatus().canBeCancelled()) {
                throw new InvalidReservationStateException(
                        "Reservation " + reservationId + " cannot be cancelled from status " + reservation.getStatus()
                );
            }
            //Cancellation within 30 minutes of plannedStartTime incurs a late-cancellation flag (set a boolean on the result)
            LocalDateTime now = LocalDateTime.now(clock);
            long minutesUntilStart = Duration.between(now, reservation.getPlannedStartTime()).toMinutes();
            boolean isLateCancellation = minutesUntilStart <= LATE_CANCELLATION_THRESHOLD_MINUTES;

            ParkingSlot slot = getSlotOrThrow(reservation.getLotId(), reservation.getSlotId());

            reservation.setLateCancellation(isLateCancellation);
            reservation.setStatus(ReservationStatus.CANCELLED);
            slot.setStatus(SlotStatus.AVAILABLE);
            slotRepository.save(slot);

            return reservationRepository.save(reservation);
        } finally {
            lock.unlock();
        }
    }

    @Override
    @Transactional
    public Reservation extendReservation(String reservationId, LocalDateTime newEndTime) {
        DomainGuard.requireNonBlank(reservationId, "reservationId");
        if (newEndTime == null) {
            throw new IllegalArgumentException("newEndTime must not be null");
        }

        Reservation reservation = getReservationOrThrow(reservationId);
        ReentrantLock lock = lockManager.getLock(reservation.getLotId());
        lock.lock();
        try {
            if (!reservation.getStatus().canExtend()) {
                throw new InvalidReservationStateException(
                        "Reservation " + reservationId + " cannot be extended from status " + reservation.getStatus()
                );
            }
            if (!newEndTime.isAfter(reservation.getPlannedEndTime())) {
                throw new IllegalArgumentException("newEndTime must be after current plannedEndTime");
            }

            ParkingLot lot = getLotOrThrow(reservation.getLotId());
            if (!isWithinOperatingHoursList(lot.getOperatingHours(), reservation.getPlannedStartTime(), newEndTime)) {
                throw new SlotUnavailableException(
                        "Extended time window exceeds operating hours for lot " + reservation.getLotId()
                );
            }
            //Extending a reservation must verify no conflict exists with the new end time:
            List<Reservation> conflicts = reservationRepository.findOverlappingReservationsExcluding(
                    reservation.getLotId(),
                    reservation.getSlotId(),
                    reservation.getReservationId(),
                    BLOCKING_STATUSES,
                    reservation.getPlannedEndTime(),
                    newEndTime
            );

            if (!conflicts.isEmpty()) {
                throw new SlotUnavailableException(
                        "Slot " + reservation.getSlotId() + " is already booked during requested extension window"
                );
            }

            reservation.setPlannedEndTime(newEndTime);
            return reservationRepository.save(reservation);
        } finally {
            lock.unlock();
        }
    }

    private Optional<ParkingSlot> findFirstFreeSlot(
            String lotId,
            VehicleType vehicleType,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        List<ParkingSlot> candidates = slotRepository.findCandidateSlotsOrdered(
                lotId,
                vehicleType,
                SlotStatus.MAINTENANCE
        );

        for (ParkingSlot slot : candidates) {
            List<Reservation> overlaps = reservationRepository.findOverlappingReservations(
                    lotId,
                    slot.getSlotId(),
                    BLOCKING_STATUSES,
                    startTime,
                    endTime
            );
            if (overlaps.isEmpty()) {
                return Optional.of(slot);
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean isWithinOperatingHours(
            OperatingHours operatingHours,
            LocalDateTime start,
            LocalDateTime end
    ) {
        return isWithinOperatingHoursList(List.of(operatingHours), start, end);
    }

    private boolean isWithinOperatingHoursList(
            List<OperatingHours> hoursList,
            LocalDateTime start,
            LocalDateTime end
    ) {
        if (hoursList == null || hoursList.isEmpty()) {
            return true;
        }
        LocalDate currentDate = start.toLocalDate();
        LocalDate endDate = end.toLocalDate();

        while (!currentDate.isAfter(endDate)) {
            final LocalDate dayDate = currentDate;
            Optional<OperatingHours> matchingDay = hoursList.stream()
                    .filter(oh -> oh != null && oh.getDayOfWeek() == dayDate.getDayOfWeek())
                    .findFirst();

            if (matchingDay.isPresent()) {
                OperatingHours oh = matchingDay.get();
                if (!oh.isTwentyFourHours()) {
                    LocalTime open = oh.getOpenTime();
                    LocalTime close = oh.getCloseTime();
                    if (open == null || close == null) {
                        return false;
                    }
                    LocalTime windowStart = dayDate.equals(start.toLocalDate()) ? start.toLocalTime() : LocalTime.MIDNIGHT;
                    LocalTime windowEnd = dayDate.equals(end.toLocalDate()) ? end.toLocalTime() : LocalTime.MAX;
                    if (windowStart.isBefore(open) || windowEnd.isAfter(close)) {
                        return false;
                    }
                }
            }
            currentDate = currentDate.plusDays(1);
        }
        return true;
    }

    @Override
    public boolean isOverlapping(
            LocalDateTime existingStart,
            LocalDateTime existingEnd,
            LocalDateTime newStart,
            LocalDateTime newEnd
    ) {
        return existingStart.isBefore(newEnd) && existingEnd.isAfter(newStart);
    }

    private ParkingLot getLotOrThrow(String lotId) {
        return lotRepository.findById(lotId)
                .orElseThrow(() -> new ResourceNotFoundException("ParkingLot not found: " + lotId));
    }

    private Reservation getReservationOrThrow(String reservationId) {
        return reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found: " + reservationId));
    }

    private ParkingSlot getSlotOrThrow(String lotId, String slotId) {
        return slotRepository.findByLot_LotIdAndSlotId(lotId, slotId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ParkingSlot " + slotId + " not found in lot " + lotId
                ));
    }
}
