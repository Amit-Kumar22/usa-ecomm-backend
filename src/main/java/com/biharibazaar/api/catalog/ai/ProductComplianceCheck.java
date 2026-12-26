package com.biharibazaar.api.catalog.ai;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse.ComplianceNote;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse.Severity;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * US import and labelling checks for an AI product draft. The AI only reports what it saw on the label
 * ({@code labelFacts}); the rules here are fixed so the same draft always gets the same notes. This is
 * advice for the admin, not legal clearance: nothing is blocked.
 */
final class ProductComplianceCheck {

    /** Ingredient words (English and common Hindi) that mean a major US allergen. */
    private static final Map<Allergen, Pattern> ALLERGEN_WORDS = new LinkedHashMap<>();

    static {
        ALLERGEN_WORDS.put(Allergen.MILK, words("milk", "ghee", "butter", "paneer", "khoa", "khoya", "mawa", "cream",
                "curd", "dahi", "yogurt", "yoghurt", "cheese", "whey", "casein", "lactose", "malai", "chhena", "rabri"));
        ALLERGEN_WORDS.put(Allergen.WHEAT, words("wheat", "atta", "maida", "suji", "sooji", "semolina", "rava", "rawa",
                "dalia", "daliya"));
        ALLERGEN_WORDS.put(Allergen.PEANUTS, words("peanut", "peanuts", "groundnut", "groundnuts", "moongphali",
                "mungfali"));
        ALLERGEN_WORDS.put(Allergen.TREE_NUTS, words("cashew", "cashews", "kaju", "almond", "almonds", "badam",
                "pistachio", "pistachios", "pista", "walnut", "walnuts", "akhrot", "chironji", "hazelnut", "pecan"));
        ALLERGEN_WORDS.put(Allergen.SESAME, words("sesame", "til", "gingelly"));
        ALLERGEN_WORDS.put(Allergen.SOY, words("soy", "soya", "soybean", "soybeans", "tofu"));
        ALLERGEN_WORDS.put(Allergen.EGG, words("egg", "eggs", "albumin"));
        ALLERGEN_WORDS.put(Allergen.FISH, words("fish", "anchovy", "tuna", "hilsa", "rohu"));
        ALLERGEN_WORDS.put(Allergen.CRUSTACEAN_SHELLFISH, words("shrimp", "prawn", "prawns", "crab", "lobster",
                "jhinga"));
    }

    private static final Pattern NOT_DAIRY = Pattern.compile(
            "\\b(coconut|almond|soy|soya|oat|rice|cashew) (milk|cream)\\b|\\b(peanut|cocoa|nut|shea) butter\\b");

    private static final Pattern US_UNITS = Pattern.compile("\\b(oz|ounces?|lbs?|pounds?|fl\\.? ?oz)\\b",
            Pattern.CASE_INSENSITIVE);

    private ProductComplianceCheck() {
    }

    /**
     * @param allergens the draft's allergens; allergens found in the ingredients but missing here are added
     */
    static List<ComplianceNote> check(JsonNode facts, boolean apparel, String ingredients, Set<Allergen> allergens,
                                      String fabricComposition, String careInstructions) {
        List<ComplianceNote> notes = new ArrayList<>();
        boolean labelVisible = facts.path("labelVisible").asBoolean(false);
        Boolean english = bool(facts.path("englishLabel"));
        Boolean origin = bool(facts.path("originStatement"));

        for (String concern : concerns(facts.path("importConcerns"))) {
            ComplianceNote note = concernNote(concern);
            if (note != null) {
                notes.add(note);
            }
        }

        if (apparel) {
            if (fabricComposition == null) {
                notes.add(note("FIBER_CONTENT_MISSING", Severity.HIGH, "Fiber content (for example \"100% silk\") "
                        + "was not found. The US Textile Act requires it on the label and on the product page."));
            }
            if (careInstructions == null) {
                notes.add(note("CARE_LABEL_MISSING", Severity.MEDIUM, "No care instructions were found. The FTC Care "
                        + "Labeling Rule requires a permanent care label on garments sold in the US."));
            }
            if (labelVisible && Boolean.FALSE.equals(origin)) {
                notes.add(note("ORIGIN_MISSING", Severity.MEDIUM, "The tag does not say \"Made in India\". US "
                        + "Customs and the Textile Act require the country of origin on the label."));
            }
            if (!labelVisible) {
                notes.add(note("NO_TAG_PHOTO", Severity.LOW, "No garment tag was seen. Add a photo of the tag so "
                        + "fiber content, care and origin can be checked."));
            }
            notes.add(note("TEXTILE_LABEL_RULES", Severity.LOW, "US garment labels need fiber content (%), country "
                    + "of origin and the maker's name or RN number."));
        } else {
            if (!labelVisible) {
                notes.add(note("NO_LABEL_PHOTO", Severity.MEDIUM, "No pack label was seen. US food labels need, in "
                        + "English: product name, net quantity, ingredients, allergens, Nutrition Facts, the maker or "
                        + "importer, and \"Product of India\". Add a label photo."));
            } else {
                if (Boolean.FALSE.equals(english)) {
                    notes.add(note("LABEL_NOT_ENGLISH", Severity.HIGH, "The label is not in English. The FDA requires "
                            + "an English label; add an English sticker before shipping."));
                }
                if (Boolean.FALSE.equals(origin)) {
                    notes.add(note("ORIGIN_MISSING", Severity.MEDIUM, "\"Product of India\" was not seen on the label. "
                            + "US Customs requires the country of origin on every pack."));
                }
                String quantity = facts.path("netQuantityText").isTextual()
                        ? facts.path("netQuantityText").asText().strip() : "";
                if (quantity.isEmpty() || "null".equalsIgnoreCase(quantity)) {
                    notes.add(note("NET_QUANTITY_MISSING", Severity.MEDIUM, "No net quantity was seen on the label. "
                            + "US labels need it in both metric and US units, for example \"500 g (17.6 oz)\"."));
                } else if (!US_UNITS.matcher(quantity).find()) {
                    notes.add(note("NET_QUANTITY_METRIC_ONLY", Severity.MEDIUM, "The label shows only metric units ("
                            + clip(quantity) + "). US labels also need oz or lb, for example \"500 g (17.6 oz)\"."));
                }
            }

            Set<Allergen> found = allergensIn(ingredients);
            found.removeAll(allergens);
            if (!found.isEmpty()) {
                allergens.addAll(found);
                notes.add(note("ALLERGEN_ADDED", Severity.HIGH, "The ingredients mention " + names(found)
                        + ", so they were added to the allergens. Check them against the label."));
            }
            if (!allergens.isEmpty() && labelVisible && Boolean.FALSE.equals(bool(facts.path("allergenStatement")))) {
                notes.add(note("ALLERGEN_STATEMENT_MISSING", Severity.HIGH, "The product contains " + names(allergens)
                        + " but no \"Contains:\" line was seen on the label. US law (FALCPA) requires one."));
            }
            notes.add(note("FDA_PRIOR_NOTICE", Severity.LOW, "Food shipped to the US needs an FDA-registered maker "
                    + "and a Prior Notice for each shipment; your courier or customs broker usually files it."));
        }
        notes.sort(Comparator.comparing(ComplianceNote::severity));
        return List.copyOf(notes);
    }

    static Set<Allergen> allergensIn(String ingredients) {
        Set<Allergen> found = EnumSet.noneOf(Allergen.class);
        if (ingredients == null || ingredients.isBlank()) {
            return found;
        }
        String text = ingredients.toLowerCase(Locale.ROOT);
        ALLERGEN_WORDS.forEach((allergen, pattern) -> {
            // "Coconut milk" or "peanut butter" is not dairy; "butter" alone is.
            String scanned = allergen == Allergen.MILK ? NOT_DAIRY.matcher(text).replaceAll(" ") : text;
            Matcher matcher = pattern.matcher(scanned);
            while (matcher.find()) {
                if (!negated(scanned, matcher.start(), matcher.end())) {
                    found.add(allergen);
                    break;
                }
            }
        });
        return found;
    }

    /** Only "egg-free", "egg free", "no egg" and "without egg" count; "sugar free, milk" still has milk. */
    private static boolean negated(String text, int start, int end) {
        String after = text.substring(end);
        String before = text.substring(0, start);
        return after.startsWith("-free") || after.startsWith(" free") || before.endsWith("no ")
                || before.endsWith("without ");
    }

    private static ComplianceNote concernNote(String concern) {
        return switch (concern) {
            case "MEAT" -> note("IMPORT_MEAT", Severity.HIGH, "Meat products from India are generally not allowed "
                    + "into the US by USDA. Check with your customs broker before listing.");
            case "POULTRY" -> note("IMPORT_POULTRY", Severity.HIGH, "Poultry products from India are generally not "
                    + "allowed into the US by USDA. Check with your customs broker before listing.");
            case "EGG" -> note("IMPORT_EGG", Severity.HIGH, "Egg products face USDA import limits. Check with your "
                    + "customs broker before listing.");
            case "DAIRY" -> note("IMPORT_DAIRY", Severity.MEDIUM, "Dairy items (paneer, khoa, milk sweets, ghee) can "
                    + "face FDA and USDA checks. Shelf-stable, sealed, labelled packs clear most easily.");
            case "FRESH_PRODUCE" -> note("IMPORT_FRESH_PRODUCE", Severity.HIGH, "Fresh fruit and vegetables need USDA "
                    + "permits and are usually refused in parcels.");
            case "SEEDS_OR_PLANTS" -> note("IMPORT_SEEDS", Severity.MEDIUM, "Whole seeds and plant parts can be "
                    + "stopped by USDA plant rules. Roasted, ground or processed forms are safer.");
            case "ALCOHOL" -> note("IMPORT_ALCOHOL", Severity.HIGH, "Alcohol needs TTB permits and cannot be sent in "
                    + "ordinary parcels.");
            case "BETEL_NUT" -> note("IMPORT_BETEL_NUT", Severity.HIGH, "Betel (areca) nut and supari mixes are often "
                    + "detained by the FDA. Check before listing.");
            case "HERBAL_OR_AYURVEDIC" -> note("IMPORT_HERBAL", Severity.MEDIUM, "Herbal or Ayurvedic products sold "
                    + "for health benefits are treated as supplements or drugs by the FDA. Avoid health claims.");
            case "HONEY" -> note("IMPORT_HONEY", Severity.LOW, "Honey is allowed but is often tested by the FDA. "
                    + "Keep the maker's details on the label.");
            case "LEATHER_OR_EXOTIC" -> note("IMPORT_EXOTIC", Severity.HIGH, "Exotic leather, feathers, shells or "
                    + "ivory-like material may need US Fish and Wildlife clearance.");
            case "SILK_OR_WOOL" -> note("IMPORT_SILK_WOOL", Severity.LOW, "Silk and wool garments must show the "
                    + "fiber percentage; wool items also follow the Wool Products Labeling Act.");
            default -> null;
        };
    }

    private static Set<String> concerns(JsonNode nodes) {
        Set<String> concerns = new LinkedHashSet<>();
        for (JsonNode node : nodes) {
            if (node.isTextual()) {
                concerns.add(node.asText().strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_'));
            }
        }
        return concerns;
    }

    private static Boolean bool(JsonNode node) {
        return node.isBoolean() ? node.asBoolean() : null;
    }

    private static String names(Set<Allergen> allergens) {
        return allergens.stream().map(Enum::name).collect(Collectors.joining(", "));
    }

    private static String clip(String text) {
        return text.length() > 40 ? text.substring(0, 40) : text;
    }

    private static ComplianceNote note(String code, Severity severity, String message) {
        return new ComplianceNote(code, severity, message);
    }

    private static Pattern words(String... words) {
        return Pattern.compile("\\b(" + String.join("|", words) + ")\\b");
    }
}
