package com.parkease.repository;

import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.RateCard;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RateCardRepository extends JpaRepository<RateCard, VehicleType> {
}
