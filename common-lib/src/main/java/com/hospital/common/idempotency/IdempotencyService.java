package com.hospital.common.idempotency;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Khóa nằm CÙNG transaction với nghiệp vụ. Hai request trùng khóa đến cùng lúc: request sau chờ ở INSERT cho tới khi
 * request trước commit (thấy kết quả cũ) hoặc rollback (được làm lại). Nghiệp vụ lỗi thì khóa cũng tự nhả.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class IdempotencyService {
    private final JdbcClient jdbc;

    /** Rỗng = lần đầu, hãy xử lý rồi gọi complete(). Có giá trị = đã xử lý, trả lại bản ghi có id này. */
    public Optional<UUID> claim(UUID userId, String operation, String key, String requestHash) {
        int inserted = jdbc.sql("""
                        insert into idempotency_keys(user_id, operation, idem_key, request_hash)
                        values (?, ?, ?, ?) on conflict do nothing""")
                .params(userId, operation, key, requestHash).update();
        return inserted == 1 ? Optional.empty() : find(userId, operation, key, requestHash);
    }

    /**
     * Chỉ xem, không giữ khóa. Gọi trước khi hỏi service khác: yêu cầu gửi lại phải nhận kết quả cũ kể cả khi service kia
     * đang chết hoặc giờ hẹn đã qua. Người quyết định cuối cùng vẫn là claim().
     */
    public Optional<UUID> find(UUID userId, String operation, String key, String requestHash) {
        record Row(String requestHash, UUID resourceId) {}
        var row = jdbc.sql("select request_hash, resource_id from idempotency_keys where user_id = ? and operation = ? and idem_key = ?")
                .params(userId, operation, key).query(Row.class).optional();
        if (row.isPresent() && !row.get().requestHash().equals(requestHash)) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED, "Mã chống gửi lặp đã dùng cho một yêu cầu khác");
        }
        return row.map(Row::resourceId);
    }

    public void complete(UUID userId, String operation, String key, UUID resourceId) {
        jdbc.sql("update idempotency_keys set resource_id = ? where user_id = ? and operation = ? and idem_key = ?")
                .params(resourceId, userId, operation, key).update();
    }
}
