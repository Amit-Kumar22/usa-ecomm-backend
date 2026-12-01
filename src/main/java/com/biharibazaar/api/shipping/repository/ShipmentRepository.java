package com.biharibazaar.api.shipping.repository;

import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.shipping.domain.ShipmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    /** Only the order id, so that the shipment is first loaded under the order's lock. */
    @Query("select s.orderId from Shipment s where s.publicId = :publicId")
    Optional<Long> findOrderId(@Param("publicId") String publicId);

    Optional<Shipment> findByPublicId(String publicId);

    List<Shipment> findByOrderIdOrderByIdAsc(Long orderId);

    /**
     * Orders with work for the warehouse: the given statuses, plus orders with an open replacement parcel.
     */
    @Query("""
            select o from CustomerOrder o
            where o.status in :statuses
               or (:withReships = true and exists (
                    select 1 from Shipment s
                    where s.orderId = o.id and s.status in :open
                      and s.kind = com.biharibazaar.api.shipping.domain.ShipmentKind.RESHIP))
            order by o.paidAt, o.id""")
    Page<CustomerOrder> findWork(@Param("statuses") Collection<OrderStatus> statuses,
                                 @Param("withReships") boolean withReships,
                                 @Param("open") Collection<ShipmentStatus> open, Pageable pageable);
}
