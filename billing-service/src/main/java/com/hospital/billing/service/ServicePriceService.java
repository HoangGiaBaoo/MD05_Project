package com.hospital.billing.service;

import com.hospital.billing.dto.CreateServicePriceRequest;
import com.hospital.billing.dto.ServicePriceResponse;
import com.hospital.billing.dto.UpdateServicePriceRequest;
import com.hospital.billing.entity.ServicePrice;
import com.hospital.billing.repository.ServicePriceRepository;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ServicePriceService {
    private final ServicePriceRepository prices;

    @Transactional(readOnly = true)
    public List<ServicePriceResponse> all() {
        return prices.findAll(Sort.by("name")).stream().map(ServicePriceResponse::of).toList();
    }

    @Transactional
    public ServicePriceResponse create(CreateServicePriceRequest r) {
        try {
            return ServicePriceResponse.of(prices.saveAndFlush(new ServicePrice(r.code(), r.name().strip(), r.unitPrice())));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Mã dịch vụ này đã có, vui lòng chọn mã khác");
        }
    }

    /** Chỉ hóa đơn lập từ lúc này trở đi dùng giá mới (BR-10). Không có xóa: kết quả khám cũ có thể còn chờ lập hóa đơn. */
    @Transactional
    public ServicePriceResponse update(String code, UpdateServicePriceRequest r) {
        var price = prices.findById(code)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy dịch vụ"));
        price.update(r.name().strip(), r.unitPrice());
        return ServicePriceResponse.of(price);
    }
}
