package com.hospital.examination.dto;

import com.hospital.examination.entity.Examination;

import java.util.List;

public record ExaminationDetailResponse(ExaminationResponse examination, String symptoms, String diagnosis, String conclusion,
                                        List<Item> items) {
    public record Item(String code, int quantity) {}

    public static ExaminationDetailResponse of(Examination e) {
        return new ExaminationDetailResponse(ExaminationResponse.of(e), e.getSymptoms(), e.getDiagnosis(), e.getConclusion(),
                e.getItems().stream().map(i -> new Item(i.code(), i.quantity())).toList());
    }
}
