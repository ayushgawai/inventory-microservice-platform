package com.inventory.service;

import com.inventory.entity.IdempotencyRecord;
import com.inventory.repository.IdempotencyRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class IdempotencyService {

    private final IdempotencyRecordRepository idempotencyRecordRepository;

    public IdempotencyService(IdempotencyRecordRepository idempotencyRecordRepository) {
        this.idempotencyRecordRepository = idempotencyRecordRepository;
    }

    @Transactional(readOnly = true)
    public Optional<IdempotencyRecord> findByKey(String key) {
        return idempotencyRecordRepository.findByKey(key);
    }

    @Transactional(readOnly = true)
    public boolean isDuplicate(String key) {
        return idempotencyRecordRepository.existsByKey(key);
    }

    public IdempotencyRecord save(String key, String responseStatus, String responseBody) {
        return idempotencyRecordRepository.save(
            IdempotencyRecord.builder()
                .key(key)
                .responseStatus(responseStatus)
                .responseBody(responseBody)
                .build()
        );
    }
}
