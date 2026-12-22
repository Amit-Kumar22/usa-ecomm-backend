package com.biharibazaar.api.catalog.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.client.RestClient;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Calls the real Gemini API once with the production schema. Runs only when GEMINI_API_KEY is set in the
 * environment (never in CI), e.g. {@code GEMINI_API_KEY=... ./mvnw test -Dtest=GeminiLiveCheckTest}.
 */
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
class GeminiLiveCheckTest {

    @Test
    void theConfiguredModelAcceptsAPhotoAndAnswersWithTheSchema() throws IOException {
        String model = System.getenv().getOrDefault("GEMINI_MODEL", "gemini-3.6-flash");
        AiDraftProperties.Gemini properties = new AiDraftProperties.Gemini(System.getenv("GEMINI_API_KEY"), model, null, "low",
                "https://generativelanguage.googleapis.com", Duration.ofSeconds(10), Duration.ofSeconds(90));
        ObjectMapper json = new ObjectMapper();
        GeminiProductDraftAi ai = new GeminiProductDraftAi(RestClient.builder().baseUrl(properties.apiUrl()).build(),
                properties, json);

        JsonNode answer = ai.generate(ProductDraftSchema.INSTRUCTIONS, """
                Admin notes:
                Maroon silk kurta for men, sizes M and L, dry clean only, 100% silk.

                Product type: decide from the photos and notes.

                Categories (id: name):
                cat-kurta: Clothing > Kurta
                cat-sweets: Food > Sweets
                """, List.of(new ProductDraftAi.Image("image/png", maroonSquare())), ProductDraftSchema.schema());

        System.out.println("Gemini answer (" + model + "): " + answer.toPrettyString());
        var draft = ProductDraftSanitizer.sanitize(answer, null, Set.of("cat-kurta", "cat-sweets"), List.of("m1"), model);
        assertThat(draft.productType().name()).isEqualTo("APPAREL");
        assertThat(draft.name()).isNotBlank();
        assertThat(draft.variants()).isNotEmpty();
    }

    private static byte[] maroonSquare() throws IOException {
        BufferedImage image = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(0x8B1A2B));
        g.fillRect(0, 0, 256, 256);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
