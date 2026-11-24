package com.example.JEE.dao;

import com.example.JEE.entity.InvoiceLineItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceLineItemDao extends JpaRepository<InvoiceLineItem, UUID> {
    List<InvoiceLineItem> findAllByTenant_IdAndInvoice_IdOrderByCreatedAtAsc(UUID tenantId, UUID invoiceId);
}
