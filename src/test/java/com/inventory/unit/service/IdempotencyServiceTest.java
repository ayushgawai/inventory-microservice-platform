package com.inventory.unit.service;

import com.inventory.entity.IdempotencyRecord;
import com.inventory.repository.IdempotencyRecordRepository;
import com.inventory.service.IdempotencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;

    private IdempotencyService idempotencyService;

    @BeforeEach
    void setUp() {
        idempotencyService = new IdempotencyService(idempotencyRecordRepository);
    }

    @Test
    void isDuplicate_returnsFalseWhenNotPresent() {
        when(idempotencyRecordRepository.existsByKey("new-key")).thenReturn(false);
        assertThat(idempotencyService.isDuplicate("new-key")).isFalse();
    }

    @Test
    void isDuplicate_returnsTrueWhenPresent() {
        when(idempotencyRecordRepository.existsByKey("used-key")).thenReturn(true);
        assertThat(idempotencyService.isDuplicate("used-key")).isTrue();
    }

    @Test
    void findByKey_returnsRecord() {
        IdempotencyRecord record = IdempotencyRecord.builder().id(java.util.UUID.randomUUID()).key("k").build();
        when(idempotencyRecordRepository.findByKey("k")).thenReturn(Optional.of(record));
        assertThat(idempotencyService.findByKey("k")).contains(record);
    }

    @Test
    void save_persistsRecord() {
        when(idempotencyRecordRepository.save(any(IdempotencyRecord.class))).thenAnswer(i -> i.getArgument(0));
        IdempotencyRecord saved = idempotencyService.save("key-1", "200", "{}");
        assertThat(saved.getKey()).isEqualTo("key-1");
        verify(idempotencyRecordRepository).save(any());
    }
}
