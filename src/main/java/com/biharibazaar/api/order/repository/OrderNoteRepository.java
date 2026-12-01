package com.biharibazaar.api.order.repository;

import com.biharibazaar.api.order.domain.OrderNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderNoteRepository extends JpaRepository<OrderNote, Long> {

    List<OrderNote> findByOrderIdOrderByIdAsc(Long orderId);
}
