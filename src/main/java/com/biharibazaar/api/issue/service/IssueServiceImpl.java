package com.biharibazaar.api.issue.service;

import com.biharibazaar.api.issue.domain.IssueType;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.issue.config.IssueProperties;
import com.biharibazaar.api.issue.domain.IssueStatus;
import com.biharibazaar.api.issue.domain.OrderIssue;
import com.biharibazaar.api.issue.domain.OrderIssueItem;
import com.biharibazaar.api.issue.domain.OrderIssuePhoto;
import com.biharibazaar.api.issue.dto.CreateIssueRequest;
import com.biharibazaar.api.issue.dto.IssuePhotoResponse;
import com.biharibazaar.api.issue.dto.IssueResponse;
import com.biharibazaar.api.issue.repository.OrderIssuePhotoRepository;
import com.biharibazaar.api.issue.repository.OrderIssueRepository;
import com.biharibazaar.api.media.config.MediaProperties;
import com.biharibazaar.api.media.domain.MediaContentType;
import com.biharibazaar.api.media.storage.PrivateFileStore;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.order.service.CustomerOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class IssueServiceImpl implements IssueService {

    private static final int MAX_UNUSED_PHOTOS = 10;
    private static final Duration KEEP_UNUSED_PHOTOS = Duration.ofDays(1);

    private final LockRetryTemplate transactions;
    private final CustomerOrderService orderService;
    private final CustomerOrderRepository orderRepository;
    private final OrderIssueRepository issueRepository;
    private final OrderIssuePhotoRepository photoRepository;
    private final PrivateFileStore files;
    private final IssueViews views;
    private final StorefrontCatalog catalog;
    private final IssueProperties properties;
    private final MediaProperties mediaProperties;
    private final Clock clock;

    @Override
    public IssuePhotoResponse uploadPhoto(String userPublicId, String orderPublicId, MultipartFile file) {
        Long orderId = orderService.requireOwn(userPublicId, orderPublicId);
        byte[] content = read(file);
        MediaContentType type = MediaContentType.detect(content).orElseThrow(() -> ValidationException.ofField("file",
                "must be a JPEG, PNG or WebP image", "ContentType"));
        // Checked before the file is stored, and again under the lock.
        transactions.execute(() -> requireReportable(orderRepository.findById(orderId).orElseThrow()));
        String key = files.save(content);
        List<String> unused = new ArrayList<>();
        boolean saved = false;
        try {
            IssuePhotoResponse response = transactions.execute(() -> {
                unused.clear();
                CustomerOrder order = requireReportable(orderRepository.findByIdForUpdate(orderId).orElseThrow());
                unused.addAll(removeUnused(orderId));
                return new IssuePhotoResponse(photoRepository.saveAndFlush(
                        new OrderIssuePhoto(order, key, type.mimeType(), content.length)).getPublicId());
            });
            saved = true;
            return response;
        } finally {
            (saved ? unused : List.of(key)).forEach(this::deleteQuietly);
        }
    }

    @Override
    public PhotoFile photo(String userPublicId, String orderPublicId, String photoPublicId) {
        OrderIssuePhoto photo = photoRepository.findByPublicIdAndOrderId(photoPublicId,
                        orderService.requireOwn(userPublicId, orderPublicId))
                .orElseThrow(() -> NotFoundException.of("Photo", photoPublicId));
        return new PhotoFile(photo.getContentType(), files.read(photo.getFileKey()));
    }

    @Override
    public IssueResponse create(String userPublicId, String orderPublicId, CreateIssueRequest request) {
        Long orderId = orderService.requireOwn(userPublicId, orderPublicId);
        return transactions.execute(() -> {
            CustomerOrder order = requireReportable(orderRepository.findByIdForUpdate(orderId).orElseThrow());
            List<OrderIssue.Line> lines = lines(order, request);
            List<OrderIssuePhoto> photos = photos(orderId, request);
            OrderIssue issue = issueRepository.saveAndFlush(
                    new OrderIssue(order, request.type(), request.description().strip(), lines));
            photos.forEach(photo -> photo.useIn(issue));
            photoRepository.flush();
            log.info("Issue {} ({}) reported for order {}", issue.getPublicId(), issue.getType(), order.getOrderNumber());
            return views.issue(issue);
        });
    }

    @Override
    public List<IssueResponse> list(String userPublicId, String orderPublicId) {
        Long orderId = orderService.requireOwn(userPublicId, orderPublicId);
        return transactions.execute(() -> views.issues(issueRepository.findByOrderIdOrderByIdDesc(orderId)));
    }

    private CustomerOrder requireReportable(CustomerOrder order) {
        if (properties.deadline(order).filter(deadline -> Instant.now(clock).isBefore(deadline)).isEmpty()) {
            throw new ConflictException(ErrorCode.ISSUE_NOT_ALLOWED,
                    "Problems can be reported for " + properties.reportWindow().toDays() + " days after delivery.");
        }
        return order;
    }

    /**
     * Units already in another report that was not rejected cannot be reported again.
     */
    private List<OrderIssue.Line> lines(CustomerOrder order, CreateIssueRequest request) {
        List<CreateIssueRequest.Item> requested = request.items();
        Map<Long, Integer> reported = issueRepository.findByOrderIdOrderByIdDesc(order.getId()).stream()
                .filter(issue -> issue.getStatus() != IssueStatus.REJECTED)
                .flatMap(issue -> issue.getItems().stream())
                .collect(Collectors.toMap(item -> item.getOrderItem().getId(), OrderIssueItem::getQuantity, Integer::sum));
        Map<OrderItem, Integer> quantities = new LinkedHashMap<>();
        List<OrderIssue.Line> lines = new ArrayList<>();
        for (int i = 0; i < requested.size(); i++) {
            CreateIssueRequest.Item line = requested.get(i);
            String field = "items[" + i + "]";
            OrderItem item = order.getItems().stream()
                    .filter(candidate -> candidate.getVariantPublicId().equals(line.variantId())).findFirst()
                    .orElseThrow(() -> ValidationException.ofField(field + ".variantId", "is not in this order", "Exists"));
            int left = item.getQuantity() - reported.getOrDefault(item.getId(), 0);
            if (line.quantity() > left) {
                throw ValidationException.ofField(field + ".quantity", "only " + left + " can still be reported", "Max");
            }
            if (quantities.put(item, line.quantity()) != null) {
                throw ValidationException.ofField(field + ".variantId", "is listed twice", "Unique");
            }
            lines.add(new OrderIssue.Line(item, line.quantity(), exchange(request.type(), order, item, line, field)));
        }
        return lines;
    }

    /**
     * The size wanted instead: another live size of the same clothing product that costs no more than
     * was paid, so nothing more has to be charged.
     */
    private OrderIssue.ExchangeVariant exchange(IssueType type, CustomerOrder order, OrderItem item,
                                                CreateIssueRequest.Item line, String field) {
        String wantedId = line.exchangeVariantId() == null || line.exchangeVariantId().isBlank() ? null
                : line.exchangeVariantId().strip();
        String wantedField = field + ".exchangeVariantId";
        if (type != IssueType.SIZE_EXCHANGE) {
            if (wantedId != null) {
                throw ValidationException.ofField(wantedField, "is only for SIZE_EXCHANGE", "Null");
            }
            return null;
        }
        if (wantedId == null) {
            throw ValidationException.ofField(wantedField, "choose the size you want instead", "NotBlank");
        }
        StorefrontVariant wanted = catalog.variantByPublicId(wantedId).filter(StorefrontVariant::purchasable)
                .orElseThrow(() -> ValidationException.ofField(wantedField, "is not a size that can be ordered", "Exists"));
        if (!wanted.apparel()) {
            throw ValidationException.ofField(field + ".variantId", "only clothing can be exchanged for another size",
                    "Apparel");
        }
        if (!wanted.productPublicId().equals(item.getProductPublicId())) {
            throw ValidationException.ofField(wantedField, "must be a size of the same product", "SameProduct");
        }
        if (wanted.publicId().equals(item.getVariantPublicId())) {
            throw ValidationException.ofField(wantedField, "must be a different size from the one ordered", "Different");
        }
        if (!wanted.price().currency().equals(order.getCurrency())
                || wanted.price().amountMinor() > item.getUnitPriceMinor()) {
            throw ValidationException.ofField(wantedField, "costs more than was paid; contact support", "Price");
        }
        return new OrderIssue.ExchangeVariant(wanted.id(), wanted.publicId(), wanted.sku(), wanted.variantName());
    }

    private List<OrderIssuePhoto> photos(Long orderId, CreateIssueRequest request) {
        Set<String> ids = request.photoIds() == null ? Set.of() : request.photoIds();
        if (request.type().needsPhotos() && ids.isEmpty()) {
            throw ValidationException.ofField("photoIds", "add at least one photo", "NotEmpty");
        }
        if (ids.size() > properties.maxPhotos()) {
            throw ValidationException.ofField("photoIds", "at most " + properties.maxPhotos() + " photos", "Size");
        }
        List<OrderIssuePhoto> photos = photoRepository.findByOrderIdAndIssueIdIsNullOrderByIdAsc(orderId).stream()
                .filter(photo -> ids.contains(photo.getPublicId())).toList();
        if (photos.size() != ids.size()) {
            throw ValidationException.ofField("photoIds", "contains an unknown or already used photo", "Exists");
        }
        return photos;
    }

    /**
     * Removes photos that were never used, so that they do not block new ones.
     *
     * @return the files to delete once the transaction has succeeded
     */
    private List<String> removeUnused(Long orderId) {
        Instant before = Instant.now(clock).minus(KEEP_UNUSED_PHOTOS);
        Map<Boolean, List<OrderIssuePhoto>> photos = photoRepository.findByOrderIdAndIssueIdIsNullOrderByIdAsc(orderId)
                .stream().collect(Collectors.partitioningBy(photo -> photo.getCreatedAt().isBefore(before)));
        if (photos.get(false).size() >= MAX_UNUSED_PHOTOS) {
            throw new ConflictException(ErrorCode.ISSUE_NOT_ALLOWED,
                    "Too many photos. Use the uploaded ones in a report first.");
        }
        photoRepository.deleteAll(photos.get(true));
        return photos.get(true).stream().map(OrderIssuePhoto::getFileKey).toList();
    }

    private byte[] read(MultipartFile file) {
        if (file.isEmpty()) {
            throw ValidationException.ofField("file", "must not be empty", "NotEmpty");
        }
        if (file.getSize() > mediaProperties.maxUploadBytes()) {
            throw ValidationException.ofField("file", "must be at most " + mediaProperties.maxUploadBytes() + " bytes", "Size");
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the uploaded file", ex);
        }
    }

    private void deleteQuietly(String key) {
        try {
            files.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Could not delete unused file {}", key, ex);
        }
    }
}
