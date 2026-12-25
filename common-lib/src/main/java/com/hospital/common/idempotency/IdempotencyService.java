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
        if (inserted == 1) return Optional.empty();
        record Row(String requestHash, UUID resourceId) {}
        var row = jdbc.sql("select request_hash, resource_id from idempotency_keys where user_id = ? and operation = ? and idem_key = ?")
                .params(userId, operation, key).query(Row.class).single();
        if (!row.requestHash().equals(requestHash)) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED, "Mã chống gửi lặp đã dùng cho một yêu cầu khác");
        }
        return Optional.of(row.resourceId());
    }

    public void complete(UUID userId, String operation, String key, UUID resourceId) {
        jdbc.sql("update idempotency_keys set resource_id = ? where user_id = ? and operation = ? and idem_key = ?")
                .params(resourceId, userId, operation, key).update();
    }
}
