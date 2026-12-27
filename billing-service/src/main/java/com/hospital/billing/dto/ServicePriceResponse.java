package com.hospital.billing.dto;

import com.hospital.billing.entity.ServicePrice;

import java.math.BigDecimal;

public record ServicePriceResponse(String code, String name, BigDecimal unitPrice) {
    public static ServicePriceResponse of(ServicePrice p) {
        return new ServicePriceResponse(p.getCode(), p.getName(), p.getUnitPrice());
    }
}
