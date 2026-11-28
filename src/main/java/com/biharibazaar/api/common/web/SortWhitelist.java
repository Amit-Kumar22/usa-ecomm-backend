package com.biharibazaar.api.common.web;

import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.ValidationException;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;

/**
 * Rejects sort properties a listing endpoint does not explicitly support, so clients cannot sort on
 * unindexed or sensitive columns.
 */
public final class SortWhitelist {

    private SortWhitelist() {
    }

    public static void require(Sort sort, Set<String> allowedProperties) {
        List<FieldErrorItem> errors = sort.stream()
                .map(Sort.Order::getProperty)
                .filter(property -> !allowedProperties.contains(property))
                .map(property -> new FieldErrorItem("sort",
                        "Unsupported sort property '" + property + "'. Allowed: " + String.join(", ",
                                allowedProperties.stream().sorted().toList()), "Sort"))
                .toList();
        if (!errors.isEmpty()) {
            throw new ValidationException("Unsupported sort property.", errors);
        }
    }
}
