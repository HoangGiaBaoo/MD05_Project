package com.hospital.billing.entity;

public enum InvoiceStatus {
    UNPAID, PAID, VOID;

    /** Đã thu tiền hoặc đã hủy là hết: không có hoàn tiền, không có mở lại. */
    public boolean canMoveTo(InvoiceStatus to) {
        return this == UNPAID && to != UNPAID;
    }
}
