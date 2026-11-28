package com.parkease.repository;

import com.parkease.domain.entity.ParkingInvoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ParkingInvoiceRepository extends JpaRepository<ParkingInvoice, String> {
    Optional<ParkingInvoice> findByReservationId(String reservationId);
}
