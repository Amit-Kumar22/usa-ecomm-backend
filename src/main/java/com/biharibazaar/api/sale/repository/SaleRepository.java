package com.biharibazaar.api.sale.repository;

import com.biharibazaar.api.sale.domain.Sale;
import com.biharibazaar.api.sale.domain.SaleStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SaleRepository extends JpaRepository<Sale, Long> {

    Optional<Sale> findByPublicId(String publicId);

    boolean existsBySlug(String slug);

    Page<Sale> findByStatusIn(Collection<SaleStatus> statuses, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sale s where s.id = :id")
    Optional<Sale> findByIdForUpdate(@Param("id") Long id);

    @Query("select s.id from Sale s where s.status = 'SCHEDULED' and s.startsAt <= :now order by s.startsAt, s.id")
    List<Long> findDueToStart(@Param("now") Instant now);

    @Query("select s.id from Sale s where s.status = 'RUNNING' and s.endsAt <= :now order by s.endsAt, s.id")
    List<Long> findDueToEnd(@Param("now") Instant now);

    @Query("""
            select s from Sale s where (s.status = 'RUNNING')
               or (s.status = 'SCHEDULED' and s.startsAt <= :until and s.endsAt > :now)
            order by s.startsAt, s.id""")
    List<Sale> findStorefront(@Param("now") Instant now, @Param("until") Instant until);
}
