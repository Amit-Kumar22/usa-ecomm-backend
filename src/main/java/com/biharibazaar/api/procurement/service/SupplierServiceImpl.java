package com.biharibazaar.api.procurement.service;

import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.sequence.DocumentNumberService;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.procurement.domain.BankDetails;
import com.biharibazaar.api.procurement.domain.Supplier;
import com.biharibazaar.api.procurement.dto.BankDetailsRequest;
import com.biharibazaar.api.procurement.dto.BankDetailsResponse;
import com.biharibazaar.api.procurement.dto.SupplierRequest;
import com.biharibazaar.api.procurement.dto.SupplierResponse;
import com.biharibazaar.api.procurement.repository.SupplierRepository;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class SupplierServiceImpl implements SupplierService {

    private static final Set<String> SORTABLE = Set.of("name", "code", "createdAt", "rating");
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final SupplierRepository repository;
    private final DocumentNumberService documentNumbers;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SupplierResponse> search(String q, Boolean active, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORTABLE);
        String like = q == null || q.isBlank() ? null : "%" + q.strip().toLowerCase(Locale.ROOT) + "%";
        Specification<Supplier> spec = Specification.allOf(
                (root, query, cb) -> cb.isNull(root.get("deletedAt")),
                active == null ? null : (root, query, cb) -> cb.equal(root.get("active"), active),
                like == null ? null : (root, query, cb) -> cb.or(cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(root.get("code")), like), cb.like(cb.lower(root.get("city")), like)));
        return PageResponse.of(repository.findAll(spec, pageable), this::response);
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierResponse get(String supplierId) {
        return response(require(supplierId));
    }

    @Override
    @Transactional
    public SupplierResponse create(SupplierRequest request) {
        Supplier supplier = repository.save(new Supplier(documentNumbers.next(DocumentNumberService.DocumentType.SUPPLIER),
                details(request, null)));
        log.info("Supplier {} created", supplier.getCode());
        return response(supplier);
    }

    @Override
    @Transactional
    public SupplierResponse update(String supplierId, SupplierRequest request) {
        Supplier supplier = require(supplierId);
        supplier.update(details(request, supplier.getBankDetails()));
        return response(supplier);
    }

    @Override
    @Transactional
    public void delete(String supplierId) {
        require(supplierId).softDelete(Instant.now(clock));
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize(Role.HAS_SUPER_ADMIN)
    public BankDetailsResponse revealBankDetails(String supplierId) {
        Supplier supplier = require(supplierId);
        BankDetails bank = supplier.getBankDetails();
        if (bank == null) {
            throw NotFoundException.of("Bank details for supplier", supplierId);
        }
        log.warn("Bank details of supplier {} revealed to {}", supplier.getCode(), CurrentUser.publicId());
        return new BankDetailsResponse(bank.accountHolderName(), bank.bankName(), bank.accountNumber(), bank.ifsc(),
                bank.branch());
    }

    private Supplier.SupplierDetails details(SupplierRequest r, BankDetails current) {
        BankDetailsRequest b = r.bankDetails();
        BankDetails bank = b == null ? current
                : new BankDetails(b.accountHolderName().strip(), b.bankName().strip(), b.accountNumber(), b.ifsc(),
                b.branch() == null ? null : b.branch().strip());
        return new Supplier.SupplierDetails(r.name().strip(), r.contactPerson(), r.phone(),
                r.email() == null ? null : r.email().strip().toLowerCase(Locale.ROOT), r.addressLine1(), r.addressLine2(),
                r.city(), r.district(), r.state(), r.postalCode(), r.gstin(), r.fssaiLicenseNo(), r.fssaiValidUntil(), bank,
                r.rating(), r.notes(), r.active() == null || r.active());
    }

    private SupplierResponse response(Supplier s) {
        BankDetails bank = s.getBankDetails();
        LocalDate soon = LocalDate.now(clock.withZone(INDIA)).plusDays(30);
        return new SupplierResponse(s.getPublicId(), s.getCode(), s.getName(), s.getContactPerson(), s.getPhone(),
                s.getEmail(), s.getAddressLine1(), s.getAddressLine2(), s.getCity(), s.getDistrict(), s.getState(),
                s.getPostalCode(), s.getGstin(), s.getFssaiLicenseNo(), s.getFssaiValidUntil(),
                s.getFssaiValidUntil() != null && !s.getFssaiValidUntil().isAfter(soon),
                bank == null ? null : new BankDetailsResponse(bank.accountHolderName(), bank.bankName(),
                        bank.maskedAccountNumber(), bank.ifsc(), bank.branch()),
                s.getRating(), s.getNotes(), s.isActive(), s.getCreatedAt(), s.getUpdatedAt());
    }

    Supplier require(String supplierId) {
        return repository.findByPublicIdAndDeletedAtIsNull(supplierId)
                .orElseThrow(() -> NotFoundException.of("Supplier", supplierId));
    }
}
