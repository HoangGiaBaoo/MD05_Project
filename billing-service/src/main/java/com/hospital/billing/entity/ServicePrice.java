package com.hospital.billing.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "service_prices")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServicePrice {
    @Id
    private String code;
    private String name;
    private BigDecimal unitPrice;
    @Version
    private Long version;        // null = mới: thêm mã đã có thì báo trùng, không lặng lẽ ghi đè giá cũ

    public ServicePrice(String code, String name, BigDecimal unitPrice) {
        this.code = code;
        update(name, unitPrice);
    }

    public void update(String newName, BigDecimal newUnitPrice) {
        name = newName;
        unitPrice = newUnitPrice;
    }
}
