package com.biharibazaar.api.catalog.ai;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * An AI service that reads product photos and notes and answers with JSON matching a schema.
 */
public interface ProductDraftAi {

    boolean isEnabled();

    /**
     * Name shown to admins and in logs, e.g. "gemini / gemini-3.6-flash".
     */
    String label();

    /**
     * @param instructions system instructions
     * @param text         the admin's notes and the category list
     * @param images       product photos, in order
     * @param schema       JSON Schema the answer must follow
     * @throws AiDraftException when the service fails or refuses
     */
    JsonNode generate(String instructions, String text, List<Image> images, Map<String, Object> schema);

    record Image(String mimeType, byte[] data) {
    }

    static ProductDraftAi disabled() {
        return new ProductDraftAi() {
            @Override
            public boolean isEnabled() {
                return false;
            }

            @Override
            public String label() {
                return "none";
            }

            @Override
            public JsonNode generate(String instructions, String text, List<Image> images, Map<String, Object> schema) {
                throw new IllegalStateException("AI drafts are off");
            }
        };
    }
}
