package com.lifevault.repository;

import com.lifevault.entity.DocumentStatus;
import com.lifevault.entity.ExpiryReminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExpiryReminderRepository extends JpaRepository<ExpiryReminder, String> {

    List<ExpiryReminder> findAllByUserIdOrderByDocumentIdAscDaysBeforeExpiryAsc(String userId);

    List<ExpiryReminder> findAllByUserIdAndDocumentIdOrderByDaysBeforeExpiryAsc(
            String userId,
            String documentId
    );

    Optional<ExpiryReminder> findByIdAndUserId(String id, String userId);

    boolean existsByUserIdAndDocumentIdAndDaysBeforeExpiry(String userId, String documentId, short daysBeforeExpiry);

    @Query(value = """
            select r.*
            from expiry_reminders r
            join documents d on d.id = r.document_id and d.owner_id = r.user_id
            where d.document_status = 'ACTIVE'
              and date_sub(d.expiry_date, interval r.days_before_expiry day) <= :today
              and r.enabled = true
              and r.last_sent_at is null
            """, nativeQuery = true)
    List<ExpiryReminder> findDue(@Param("today") LocalDate today);
}
