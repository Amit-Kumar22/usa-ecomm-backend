package com.biharibazaar.api.catalog.ai;

import com.biharibazaar.api.catalog.domain.Category;
import com.biharibazaar.api.catalog.dto.AiDraftStatusResponse;
import com.biharibazaar.api.catalog.dto.DraftRewriteField;
import com.biharibazaar.api.catalog.dto.DraftRewriteRequest;
import com.biharibazaar.api.catalog.dto.DraftRewriteResponse;
import com.biharibazaar.api.catalog.dto.ProductDraftRequest;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse;
import com.biharibazaar.api.catalog.repository.CategoryRepository;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ServiceUnavailableException;
import com.biharibazaar.api.common.error.TooManyRequestsException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.media.domain.MediaAsset;
import com.biharibazaar.api.media.service.MediaService;
import com.biharibazaar.api.media.storage.MediaStorageService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Fills a product form from photos and notes using the configured AI service. Nothing is saved: the
 * admin reviews the suggestions and creates the product as usual. The AI call runs outside any
 * database transaction.
 */
@Slf4j
@Service
public class ProductDraftService {

    private final ProductDraftAiRegistry ais;
    private final AiDraftProperties properties;
    private final MediaService mediaService;
    private final MediaStorageService storage;
    private final CategoryRepository categories;
    private final TransactionTemplate readOnly;
    private final Clock clock;
    private final InventoryProperties inventory;
    private final DailyQuota quota = new DailyQuota();

    public ProductDraftService(ProductDraftAiRegistry ais, AiDraftProperties properties, MediaService mediaService,
                               MediaStorageService storage, CategoryRepository categories,
                               PlatformTransactionManager transactionManager, Clock clock, InventoryProperties inventory) {
        this.ais = ais;
        this.properties = properties;
        this.mediaService = mediaService;
        this.storage = storage;
        this.categories = categories;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
        this.clock = clock;
        this.inventory = inventory;
    }

    public boolean isEnabled() {
        return ais.isEnabled();
    }

    public AiDraftStatusResponse status() {
        List<AiDraftStatusResponse.Provider> providers = new ArrayList<>();
        for (AiProvider provider : ais.providers()) {
            providers.add(new AiDraftStatusResponse.Provider(provider, provider.displayName(),
                    ais.resolve(provider).map(ProductDraftAi::label).orElse(null)));
        }
        return new AiDraftStatusResponse(ais.isEnabled(), ais.defaultProvider().orElse(null), providers);
    }

    public ProductDraftResponse draft(ProductDraftRequest request) {
        ProductDraftAi ai = requireAi(request.provider());
        List<String> mediaIds = List.copyOf(new LinkedHashSet<>(request.mediaAssetIds()));
        if (mediaIds.size() > properties.maxImages()) {
            throw ValidationException.ofField("mediaAssetIds", "Send at most " + properties.maxImages() + " photos",
                    "Size");
        }
        List<ProductDraftAi.Image> images = new ArrayList<>();
        for (String mediaId : mediaIds) {
            MediaAsset asset = mediaService.requireReady(mediaId);
            images.add(new ProductDraftAi.Image(asset.getContentType(),
                    storage.readHead(asset.getStorageKey(), (int) asset.getSizeBytes())));
        }
        List<CategoryOption> options = readOnly.execute(status -> categoryOptions());
        Set<String> categoryIds = new LinkedHashSet<>();
        options.forEach(option -> categoryIds.add(option.id()));

        JsonNode answer = generate(ai, "product draft", ProductDraftSchema.INSTRUCTIONS, userText(request, options),
                images, ProductDraftSchema.schema());
        return ProductDraftSanitizer.sanitize(answer, request.productType(), categoryIds, mediaIds, ai.label());
    }

    /**
     * Rewrites one text field from what the form already holds. No photos are sent, so this is quick and
     * cheap, but it still counts towards the daily limit.
     */
    public DraftRewriteResponse rewrite(DraftRewriteRequest request) {
        ProductDraftAi ai = requireAi(request.provider());
        JsonNode answer = generate(ai, "field rewrite", ProductDraftSchema.REWRITE_INSTRUCTIONS, rewriteText(request),
                List.of(), ProductDraftSchema.rewriteSchema());
        return ProductDraftSanitizer.sanitizeRewrite(answer, request.field(), ai.label());
    }

    private ProductDraftAi requireAi(AiProvider provider) {
        if (!ais.isEnabled()) {
            throw new ServiceUnavailableException("AI product drafts are not set up on this server.");
        }
        return ais.resolve(provider).orElseThrow(() -> ValidationException.ofField("provider",
                (provider == null ? "The default AI" : provider.displayName())
                        + " is not set up on this server. Use one of " + ais.providers(),
                "AiProvider"));
    }

    private JsonNode generate(ProductDraftAi ai, String what, String instructions, String text,
                              List<ProductDraftAi.Image> images, java.util.Map<String, Object> schema) {
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(inventory.businessTimeZone()));
        if (!quota.tryAcquire(now.toLocalDate(), properties.dailyLimit())) {
            Duration untilMidnight = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.getZone()));
            throw new TooManyRequestsException("Today's limit of " + properties.dailyLimit() + " AI drafts is used up.",
                    untilMidnight);
        }
        long started = System.nanoTime();
        JsonNode answer;
        try {
            answer = ai.generate(instructions, text, images, schema);
        } catch (AiDraftException ex) {
            log.warn("AI {} failed after {} ms using {}: {}", what, (System.nanoTime() - started) / 1_000_000,
                    ai.label(), ex.getMessage());
            throw translate(ex, ai.label());
        }
        log.info("AI {} ready in {} ms using {} ({} photos)", what, (System.nanoTime() - started) / 1_000_000,
                ai.label(), images.size());
        return answer;
    }

    private static String rewriteText(DraftRewriteRequest request) {
        DraftRewriteField field = request.field();
        StringBuilder text = new StringBuilder();
        text.append("Field to rewrite: ").append(field.name()).append(" - ").append(field.shape()).append(".\n");
        if (request.productType() != null) {
            text.append("Product type: ").append(request.productType().name()).append(".\n");
        }
        text.append("Product name: ").append(orNone(request.productName())).append("\n\n");
        text.append("Admin's instruction:\n")
                .append(isBlank(request.instruction()) ? "(none) Write a clearer, more appealing version."
                        : request.instruction().strip()).append("\n\n");
        text.append("Current value:\n").append(orNone(request.currentValue())).append("\n\n");
        text.append("Other facts:\n").append(orNone(request.details())).append('\n');
        return text.toString();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String orNone(String value) {
        return isBlank(value) ? "(none)" : value.strip();
    }

    private List<CategoryOption> categoryOptions() {
        List<CategoryOption> options = new ArrayList<>();
        for (Category category : categories.findAllLive()) {
            if (category.isActive()) {
                options.add(new CategoryOption(category.getPublicId(), path(category)));
            }
        }
        return options;
    }

    private static String path(Category category) {
        StringBuilder path = new StringBuilder(category.getName());
        Category parent = category.getParent();
        for (int depth = 0; parent != null && depth < 5; depth++, parent = parent.getParent()) {
            path.insert(0, parent.getName() + " > ");
        }
        return path.toString();
    }

    private static String userText(ProductDraftRequest request, List<CategoryOption> options) {
        StringBuilder text = new StringBuilder();
        text.append("Admin notes:\n");
        String notes = request.notes() == null ? "" : request.notes().strip();
        text.append(notes.isEmpty() ? "(none)" : notes).append("\n\n");
        text.append(request.productType() == null ? "Product type: decide from the photos and notes.\n\n"
                : "Product type: " + request.productType().name() + " (fixed).\n\n");
        text.append("Categories (id: name):\n");
        for (CategoryOption option : options) {
            text.append(option.id()).append(": ").append(option.path()).append('\n');
        }
        return text.toString();
    }

    private static RuntimeException translate(AiDraftException ex, String label) {
        return switch (ex.reason()) {
            case BUSY -> new TooManyRequestsException(ErrorCode.TOO_MANY_REQUESTS,
                    "The AI service (" + label + ") is busy or its quota is used up. Try again in a minute or pick "
                            + "another AI.", Duration.ofMinutes(1));
            case BLOCKED -> ValidationException.ofField("mediaAssetIds",
                    "The AI service would not read these photos or notes. Try other photos.", "AiBlocked");
            case MISCONFIGURED -> new ServiceUnavailableException(
                    "The AI service (" + label + ") rejected the request. Check its API key, model and credits on "
                            + "the server.");
            case UNAVAILABLE -> new ServiceUnavailableException("The AI service (" + label + ") did not answer. Try "
                    + "again or pick another AI.");
        };
    }

    private record CategoryOption(String id, String path) {
    }

    /**
     * Drafts per day for the whole store, in the business time zone. Kept in memory: a restart resets it.
     */
    static final class DailyQuota {

        private LocalDate day;
        private int used;

        synchronized boolean tryAcquire(LocalDate today, int limit) {
            if (!today.equals(day)) {
                day = today;
                used = 0;
            }
            if (used >= limit) {
                return false;
            }
            used++;
            return true;
        }
    }
}
