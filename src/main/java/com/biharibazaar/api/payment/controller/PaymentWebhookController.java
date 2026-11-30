package com.biharibazaar.api.payment.controller;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.payment.service.PaymentWebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Tag(name = "Payment webhooks", description = "Called by PayPal, not by our apps")
@RestController
@RequiredArgsConstructor
public class PaymentWebhookController {

    public static final String PAYPAL_PATH = ApiPaths.V1 + "/payments/webhook/paypal";
    private static final int MAX_BODY_BYTES = 256 * 1024;

    private final PaymentWebhookService webhookService;

    @Operation(summary = "Receive a PayPal webhook", description = "Public. Every event is verified with PayPal, stored "
            + "once and processed in the background. PayPal delivers it again after any other answer than 2xx.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    description = "The PayPal event", content = @io.swagger.v3.oas.annotations.media.Content(
                    mediaType = "application/json", schema = @Schema(type = "object"))))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stored, or already received"),
            @ApiResponse(responseCode = "400", description = "WEBHOOK_REJECTED: not verified by PayPal"),
            @ApiResponse(responseCode = "413", description = "Body larger than 256 KB"),
            @ApiResponse(responseCode = "503", description = "Could not be verified right now, or not configured")
    })
    @SecurityRequirements
    @PreAuthorize("permitAll()")
    @PostMapping(PAYPAL_PATH)
    public void paypal(@Parameter(hidden = true) HttpServletRequest request) throws IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw new BusinessRuleException(ErrorCode.PAYLOAD_TOO_LARGE, "The webhook is too large.");
        }
        Map<String, String> headers = new HashMap<>();
        request.getHeaderNames().asIterator().forEachRemaining(name ->
                headers.put(name.toLowerCase(Locale.ROOT), request.getHeader(name)));
        webhookService.receive(headers, body);
    }
}
