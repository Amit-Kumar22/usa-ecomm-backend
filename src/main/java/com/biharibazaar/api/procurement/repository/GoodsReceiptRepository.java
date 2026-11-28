package com.biharibazaar.api.procurement.repository;

import com.biharibazaar.api.procurement.domain.GoodsReceipt;
import com.biharibazaar.api.procurement.domain.PurchaseOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt, Long> {

    List<GoodsReceipt> findByPurchaseOrderOrderByIdAsc(PurchaseOrder purchaseOrder);
}
