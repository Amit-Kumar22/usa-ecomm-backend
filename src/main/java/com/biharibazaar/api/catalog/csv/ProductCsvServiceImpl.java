package com.biharibazaar.api.catalog.csv;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.domain.Category;
import com.biharibazaar.api.catalog.domain.NutritionFacts;
import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.domain.ProductStatus;
import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.dto.CsvImportReport;
import com.biharibazaar.api.catalog.dto.NutritionFactsDto;
import com.biharibazaar.api.catalog.dto.ProductRequest;
import com.biharibazaar.api.catalog.dto.VariantRequest;
import com.biharibazaar.api.catalog.repository.CategoryRepository;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.catalog.repository.ProductVariantRepository;
import com.biharibazaar.api.catalog.service.CatalogCacheInvalidator;
import com.biharibazaar.api.catalog.service.ProductCommands;
import com.biharibazaar.api.common.csv.CsvSafety;
import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.text.SlugGenerator;
import com.biharibazaar.api.security.Role;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class ProductCsvServiceImpl implements ProductCsvService {

    private static final String LIST_SEPARATOR = "|";
    private static final char BOM = '﻿';

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final CategoryRepository categoryRepository;
    private final ProductCommands commands;
    private final Validator validator;
    private final CatalogCacheInvalidator cacheInvalidator;
    private final PlatformTransactionManager transactionManager;

    // ------------------------------------------------------------------------------------- export

    @Override
    @Transactional(readOnly = true)
    public void exportProducts(Writer writer) {
        try (CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                .setHeader(ProductCsvColumns.ALL.toArray(String[]::new)).get())) {
            for (Product product : productRepository.findAllLiveOrderById()) {
                List<ProductVariant> variants = product.nonDeletedVariants();
                if (variants.isEmpty()) {
                    printer.printRecord(row(product, null));
                }
                for (ProductVariant variant : variants) {
                    printer.printRecord(row(product, variant));
                }
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not write CSV", ex);
        }
    }

    private List<String> row(Product p, ProductVariant v) {
        NutritionFacts n = p.getNutrition();
        List<String> cells = new ArrayList<>(List.of(
                p.getSlug(), p.getName(), p.getCategory().getSlug(), p.getStatus().name(), text(p.getBrand()),
                text(p.getShortDescription()), text(p.getDescription()), text(p.getOriginPlace()), text(p.getOriginStory()),
                Boolean.toString(p.isVeg()), String.join(LIST_SEPARATOR, new TreeSet<>(p.getTags())),
                p.getAllergens().stream().map(Enum::name).sorted().collect(Collectors.joining(LIST_SEPARATOR)),
                text(p.getIngredients()),
                n == null ? "" : text(n.getServingSize()), n == null ? "" : text(n.getServingsPerContainer()),
                n == null ? "" : num(n.getCaloriesKcal()), n == null ? "" : num(n.getTotalFatMg()),
                n == null ? "" : num(n.getSaturatedFatMg()), n == null ? "" : num(n.getTransFatMg()),
                n == null ? "" : num(n.getCholesterolMg()), n == null ? "" : num(n.getSodiumMg()),
                n == null ? "" : num(n.getTotalCarbohydrateMg()), n == null ? "" : num(n.getDietaryFiberMg()),
                n == null ? "" : num(n.getTotalSugarsMg()), n == null ? "" : num(n.getAddedSugarsMg()),
                n == null ? "" : num(n.getProteinMg()),
                num(p.getShelfLifeDays()), text(p.getStorageInstructions()), text(p.getHsCode()),
                Boolean.toString(p.isFragile()), text(p.getSeoTitle()), text(p.getSeoDescription())));
        if (v == null) {
            ProductCsvColumns.VARIANT_COLUMNS.forEach(column -> cells.add(""));
        } else {
            cells.addAll(List.of(v.getSku(), v.getName(), num(v.getNetWeightG()), num(v.getShippingWeightG()),
                    num(v.getLengthMm()), num(v.getWidthMm()), num(v.getHeightMm()), money(v.getPrice()),
                    money(v.getCompareAtPrice()), money(v.getCostPrice()), text(v.getBarcode()),
                    num(v.getMaxQtyPerOrder()), num(v.getSortOrder()), Boolean.toString(v.isActive())));
        }
        return cells.stream().map(ProductCsvServiceImpl::neutralizeFormula).toList();
    }

    // ------------------------------------------------------------------------------------- import

    @Override
    public CsvImportReport importProducts(InputStream csv, boolean dryRun) {
        List<CsvRow> rows = parse(csv);
        ImportRun run = new ImportRun(dryRun, rows.size());
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            importGroups(rows, run);
            if (dryRun || run.hasErrors()) {
                status.setRollbackOnly();
            }
        });
        boolean applied = !dryRun && !run.hasErrors();
        if (applied) {
            cacheInvalidator.invalidateNow();
        }
        log.info("CSV import: {} rows, dryRun={}, applied={}, rows with errors={}", rows.size(), dryRun, applied,
                run.errorsByRow.size());
        return run.report(applied);
    }

    private void importGroups(List<CsvRow> rows, ImportRun run) {
        Map<String, List<CsvRow>> groups = new LinkedHashMap<>();
        Set<String> skusInFile = new LinkedHashSet<>();
        for (CsvRow row : rows) {
            String slug = row.get(ProductCsvColumns.PRODUCT_SLUG);
            if (slug == null) {
                run.error(row, "product_slug is required");
                continue;
            }
            if (!SlugGenerator.isValid(slug)) {
                run.error(row, "product_slug must be lower-case letters, digits and single dashes");
                continue;
            }
            String sku = row.get(ProductCsvColumns.SKU);
            if (sku != null && !skusInFile.add(ProductCommands.normalizeSku(sku))) {
                run.error(row, "SKU " + sku + " appears more than once in the file");
            }
            groups.computeIfAbsent(slug, key -> new ArrayList<>()).add(row);
        }
        for (Map.Entry<String, List<CsvRow>> group : groups.entrySet()) {
            importProduct(group.getKey(), group.getValue(), run);
        }
    }

    private void importProduct(String slug, List<CsvRow> rows, ImportRun run) {
        CsvRow first = rows.getFirst();
        for (CsvRow other : rows.subList(1, rows.size())) {
            for (String column : ProductCsvColumns.PRODUCT_COLUMNS) {
                String value = other.get(column);
                if (value != null && !Objects.equals(value, first.get(column))) {
                    run.error(other, column + " differs from row " + first.number() + " of the same product");
                }
            }
        }
        Map<Integer, VariantRequest> variantRequests = new HashMap<>();
        for (CsvRow row : rows) {
            if (!(rows.size() == 1 && allVariantColumnsBlank(row))) {
                variantRequests.put(row.number(), variantRequest(row, run));
            }
        }
        Optional<ProductRequest> request = productRequest(slug, first, run);
        Optional<ProductStatus> requestedStatus = parseEnum(first, ProductCsvColumns.STATUS, ProductStatus.class, run);
        if (request.isEmpty() || rows.stream().anyMatch(run::hasError)) {
            return;
        }
        Product product;
        try {
            Optional<Product> existing = productRepository.findLiveBySlug(slug);
            if (existing.isEmpty() && productRepository.existsBySlug(slug)) {
                run.error(first, "The slug " + slug + " belongs to a deleted product");
                return;
            }
            if (existing.isPresent()) {
                product = existing.get();
                commands.updateProduct(product, request.get());
                run.productsUpdated++;
            } else {
                product = commands.createProduct(request.get());
                run.productsCreated++;
            }
        } catch (ApiException ex) {
            run.error(first, messages(ex));
            return;
        }

        for (CsvRow row : rows) {
            VariantRequest variant = variantRequests.get(row.number());
            if (variant != null) {
                importVariant(product, row, variant, run);
            }
        }
        if (requestedStatus.isPresent() && requestedStatus.get() != product.getStatus()
                && rows.stream().noneMatch(run::hasError)) {
            try {
                commands.changeStatus(product, requestedStatus.get());
            } catch (ApiException ex) {
                run.error(first, messages(ex));
            }
        }
    }

    private void importVariant(Product product, CsvRow row, VariantRequest request, ImportRun run) {
        String sku = ProductCommands.normalizeSku(request.sku());
        try {
            Optional<ProductVariant> existing = variantRepository.findBySku(sku);
            if (existing.isPresent()) {
                ProductVariant variant = existing.get();
                if (!variant.getProduct().equals(product)) {
                    run.error(row, "SKU " + sku + " belongs to product " + variant.getProduct().getSlug());
                    return;
                }
                if (variant.isDeleted()) {
                    run.error(row, "SKU " + sku + " belongs to a deleted variant");
                    return;
                }
                commands.updateVariant(variant, request);
                run.variantsUpdated++;
            } else {
                commands.addVariant(product, request);
                run.variantsCreated++;
            }
        } catch (ApiException ex) {
            run.error(row, messages(ex));
        }
    }

    private Optional<ProductRequest> productRequest(String slug, CsvRow row, ImportRun run) {
        String categorySlug = row.get(ProductCsvColumns.CATEGORY_SLUG);
        Optional<Category> category = categorySlug == null ? Optional.empty()
                : categoryRepository.findBySlugAndDeletedAtIsNull(categorySlug);
        if (category.isEmpty()) {
            run.error(row, "category_slug '" + Objects.toString(categorySlug, "") + "' does not exist");
        }
        NutritionFactsDto nutrition = new NutritionFactsDto(row.get(ProductCsvColumns.SERVING_SIZE),
                row.get(ProductCsvColumns.SERVINGS_PER_CONTAINER), integer(row, ProductCsvColumns.CALORIES_KCAL, run),
                integer(row, ProductCsvColumns.TOTAL_FAT_MG, run), integer(row, ProductCsvColumns.SATURATED_FAT_MG, run),
                integer(row, ProductCsvColumns.TRANS_FAT_MG, run), integer(row, ProductCsvColumns.CHOLESTEROL_MG, run),
                integer(row, ProductCsvColumns.SODIUM_MG, run), integer(row, ProductCsvColumns.TOTAL_CARBOHYDRATE_MG, run),
                integer(row, ProductCsvColumns.DIETARY_FIBER_MG, run), integer(row, ProductCsvColumns.TOTAL_SUGARS_MG, run),
                integer(row, ProductCsvColumns.ADDED_SUGARS_MG, run), integer(row, ProductCsvColumns.PROTEIN_MG, run));
        Set<Allergen> allergens = EnumSet.noneOf(Allergen.class);
        for (String value : list(row.get(ProductCsvColumns.ALLERGENS))) {
            try {
                allergens.add(Allergen.valueOf(value.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                run.error(row, "allergens: unknown allergen '" + value + "'. Allowed: " + Arrays.toString(Allergen.values()));
            }
        }
        ProductRequest request = new ProductRequest(row.get(ProductCsvColumns.PRODUCT_NAME), slug,
                category.map(Category::getPublicId).orElse(null), row.get(ProductCsvColumns.SHORT_DESCRIPTION),
                row.get(ProductCsvColumns.DESCRIPTION), row.get(ProductCsvColumns.ORIGIN_PLACE),
                row.get(ProductCsvColumns.ORIGIN_STORY), row.get(ProductCsvColumns.BRAND),
                bool(row, ProductCsvColumns.VEG, run), row.get(ProductCsvColumns.SEO_TITLE),
                row.get(ProductCsvColumns.SEO_DESCRIPTION), row.get(ProductCsvColumns.INGREDIENTS),
                isEmpty(nutrition) ? null : nutrition, integer(row, ProductCsvColumns.SHELF_LIFE_DAYS, run),
                row.get(ProductCsvColumns.STORAGE_INSTRUCTIONS), row.get(ProductCsvColumns.HS_CODE),
                bool(row, ProductCsvColumns.FRAGILE, run), new LinkedHashSet<>(list(row.get(ProductCsvColumns.TAGS))),
                allergens, null, null);
        validate(request, row, run, Map.of("categoryId", ProductCsvColumns.CATEGORY_SLUG, "name", ProductCsvColumns.PRODUCT_NAME));
        return category.isPresent() ? Optional.of(request) : Optional.empty();
    }

    private VariantRequest variantRequest(CsvRow row, ImportRun run) {
        VariantRequest request = new VariantRequest(row.get(ProductCsvColumns.SKU), row.get(ProductCsvColumns.VARIANT_NAME),
                integer(row, ProductCsvColumns.NET_WEIGHT_G, run), integer(row, ProductCsvColumns.SHIPPING_WEIGHT_G, run),
                integer(row, ProductCsvColumns.LENGTH_MM, run), integer(row, ProductCsvColumns.WIDTH_MM, run),
                integer(row, ProductCsvColumns.HEIGHT_MM, run), decimal(row, ProductCsvColumns.PRICE_USD, run),
                decimal(row, ProductCsvColumns.COMPARE_AT_USD, run), decimal(row, ProductCsvColumns.COST_INR, run),
                row.get(ProductCsvColumns.BARCODE), integer(row, ProductCsvColumns.MAX_QTY_PER_ORDER, run),
                integer(row, ProductCsvColumns.VARIANT_SORT_ORDER, run), bool(row, ProductCsvColumns.VARIANT_ACTIVE, run),
                null, null, null);
        validate(request, row, run, Map.of("name", ProductCsvColumns.VARIANT_NAME, "price", ProductCsvColumns.PRICE_USD,
                "compareAtPrice", ProductCsvColumns.COMPARE_AT_USD, "costPrice", ProductCsvColumns.COST_INR,
                "sortOrder", ProductCsvColumns.VARIANT_SORT_ORDER, "active", ProductCsvColumns.VARIANT_ACTIVE,
                "netWeightG", ProductCsvColumns.NET_WEIGHT_G, "shippingWeightG", ProductCsvColumns.SHIPPING_WEIGHT_G));
        return request;
    }

    private <T> void validate(T request, CsvRow row, ImportRun run, Map<String, String> columnByField) {
        for (ConstraintViolation<T> violation : validator.validate(request)) {
            String field = violation.getPropertyPath().toString();
            String root = field.contains(".") ? field.substring(0, field.indexOf('.')) : field;
            String column = columnByField.getOrDefault(root, toSnakeCase(field));
            run.error(row, column + ": " + violation.getMessage());
        }
    }

    // ------------------------------------------------------------------------------------- parsing

    private List<CsvRow> parse(InputStream input) {
        try {
            Reader reader = withoutBom(new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)));
            CSVParser parser = CSVFormat.DEFAULT.builder()
                    .setHeader().setSkipHeaderRecord(true).setIgnoreEmptyLines(true).setTrim(true)
                    .setIgnoreHeaderCase(true).get().parse(reader);
            Set<String> headers = parser.getHeaderNames().stream().map(h -> h.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet());
            List<String> missing = ProductCsvColumns.REQUIRED.stream().filter(h -> !headers.contains(h)).sorted().toList();
            List<String> unknown = headers.stream().filter(h -> !ProductCsvColumns.ALL.contains(h)).sorted().toList();
            if (!missing.isEmpty() || !unknown.isEmpty()) {
                List<com.biharibazaar.api.common.error.FieldErrorItem> errors = new ArrayList<>();
                if (!missing.isEmpty()) {
                    errors.add(new com.biharibazaar.api.common.error.FieldErrorItem("file",
                            "Missing columns: " + String.join(", ", missing), "CsvHeader"));
                }
                if (!unknown.isEmpty()) {
                    errors.add(new com.biharibazaar.api.common.error.FieldErrorItem("file",
                            "Unknown columns: " + String.join(", ", unknown), "CsvHeader"));
                }
                throw new ValidationException("The CSV header is not valid.", errors);
            }
            List<CsvRow> rows = new ArrayList<>();
            for (CSVRecord record : parser) {
                if (rows.size() >= MAX_ROWS) {
                    throw ValidationException.ofField("file", "At most " + MAX_ROWS + " rows per import", "CsvSize");
                }
                Map<String, String> values = new HashMap<>();
                record.toMap().forEach((key, value) -> values.put(key.toLowerCase(Locale.ROOT), restoreFormula(value)));
                rows.add(new CsvRow((int) record.getRecordNumber() + 1, values));
            }
            return rows;
        } catch (IOException | UncheckedIOException ex) {
            throw ValidationException.ofField("file", "The file is not valid UTF-8 CSV", "Csv");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw ValidationException.ofField("file", "The file is not valid CSV: " + ex.getMessage(), "Csv");
        }
    }

    private static Reader withoutBom(Reader reader) throws IOException {
        PushbackReader pushback = new PushbackReader(reader, 1);
        int first = pushback.read();
        if (first != -1 && first != BOM) {
            pushback.unread(first);
        }
        return pushback;
    }

    private static Integer integer(CsvRow row, String column, ImportRun run) {
        String value = row.get(column);
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException ex) {
            run.error(row, column + ": '" + value + "' is not a whole number");
            return null;
        }
    }

    private static BigDecimal decimal(CsvRow row, String column, ImportRun run) {
        String value = row.get(column);
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            run.error(row, column + ": '" + value + "' is not a number");
            return null;
        }
    }

    private static Boolean bool(CsvRow row, String column, ImportRun run) {
        String value = row.get(column);
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "y", "1" -> Boolean.TRUE;
            case "false", "no", "n", "0" -> Boolean.FALSE;
            default -> {
                run.error(row, column + ": '" + value + "' must be true or false");
                yield null;
            }
        };
    }

    private static <E extends Enum<E>> Optional<E> parseEnum(CsvRow row, String column, Class<E> type, ImportRun run) {
        String value = row.get(column);
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(Enum.valueOf(type, value.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            run.error(row, column + ": '" + value + "' must be one of " + Arrays.toString(type.getEnumConstants()));
            return Optional.empty();
        }
    }

    private static List<String> list(String value) {
        if (value == null) {
            return List.of();
        }
        return Arrays.stream(value.split("\\" + LIST_SEPARATOR)).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    private static boolean allVariantColumnsBlank(CsvRow row) {
        return ProductCsvColumns.VARIANT_COLUMNS.stream().allMatch(column -> row.get(column) == null);
    }

    private static boolean isEmpty(NutritionFactsDto n) {
        return n.servingSize() == null && n.servingsPerContainer() == null && n.caloriesKcal() == null
                && n.totalFatMg() == null && n.saturatedFatMg() == null && n.transFatMg() == null
                && n.cholesterolMg() == null && n.sodiumMg() == null && n.totalCarbohydrateMg() == null
                && n.dietaryFiberMg() == null && n.totalSugarsMg() == null && n.addedSugarsMg() == null
                && n.proteinMg() == null;
    }

    private static List<String> messages(ApiException ex) {
        if (ex instanceof ValidationException validation && !validation.getFieldErrors().isEmpty()) {
            return validation.getFieldErrors().stream().map(e -> toSnakeCase(e.field()) + ": " + e.message()).toList();
        }
        return List.of(ex.getMessage());
    }

    private static String toSnakeCase(String field) {
        return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    static String neutralizeFormula(String value) {
        return CsvSafety.neutralize(value);
    }

    static String restoreFormula(String value) {
        return CsvSafety.restore(value);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String num(Integer value) {
        return value == null ? "" : value.toString();
    }

    private static String money(Money money) {
        return money == null ? "" : money.toMajor().toPlainString();
    }

    // ------------------------------------------------------------------------------------- state

    record CsvRow(int number, Map<String, String> values) {

        String get(String column) {
            String value = values.get(column);
            return value == null || value.isBlank() ? null : value.strip();
        }
    }

    private static final class ImportRun {

        private final boolean dryRun;
        private final int totalRows;
        private final Map<Integer, CsvImportReport.RowError> errorsByRow = new LinkedHashMap<>();
        private int productsCreated;
        private int productsUpdated;
        private int variantsCreated;
        private int variantsUpdated;

        ImportRun(boolean dryRun, int totalRows) {
            this.dryRun = dryRun;
            this.totalRows = totalRows;
        }

        void error(CsvRow row, String message) {
            error(row, List.of(message));
        }

        void error(CsvRow row, List<String> messages) {
            CsvImportReport.RowError existing = errorsByRow.get(row.number());
            List<String> all = new ArrayList<>(existing == null ? List.of() : existing.messages());
            all.addAll(messages);
            errorsByRow.put(row.number(), new CsvImportReport.RowError(row.number(),
                    row.get(ProductCsvColumns.PRODUCT_SLUG), row.get(ProductCsvColumns.SKU), List.copyOf(all)));
        }

        boolean hasError(CsvRow row) {
            return errorsByRow.containsKey(row.number());
        }

        boolean hasErrors() {
            return !errorsByRow.isEmpty();
        }

        CsvImportReport report(boolean applied) {
            List<CsvImportReport.RowError> errors = errorsByRow.values().stream()
                    .sorted(java.util.Comparator.comparingInt(CsvImportReport.RowError::row)).toList();
            return new CsvImportReport(dryRun, applied, totalRows, productsCreated, productsUpdated, variantsCreated,
                    variantsUpdated, errors.size(), errors);
        }
    }
}
