package com.hospital.billing.repository;

import com.hospital.billing.entity.ServicePrice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServicePriceRepository extends JpaRepository<ServicePrice, String> {}
