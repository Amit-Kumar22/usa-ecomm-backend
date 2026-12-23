package com.biharibazaar.api.question.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.question.domain.QuestionStatus;
import com.biharibazaar.api.question.dto.AdminQuestionResponse;
import com.biharibazaar.api.question.dto.AnswerQuestionRequest;
import com.biharibazaar.api.question.dto.RejectQuestionRequest;
import com.biharibazaar.api.question.service.AdminQuestionService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: product questions", description = "Answer or reject shoppers' questions. ADMIN, SUPER_ADMIN and "
        + "SUPPORT.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/questions")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminQuestionController {

    private final AdminQuestionService service;

    @Operation(summary = "List questions", description = "PENDING questions are listed oldest first, others newest first")
    @ApiResponse(responseCode = "200", description = "A page of questions")
    @GetMapping
    public PageResponse<AdminQuestionResponse> list(
            @RequestParam(required = false) QuestionStatus status,
            @Parameter(description = "Product public id") @RequestParam(required = false) String productId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, productId, page, size);
    }

    @Operation(summary = "Get a question")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The question"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{questionId}")
    public AdminQuestionResponse get(@PathVariable String questionId) {
        return service.get(questionId);
    }

    @Operation(summary = "Answer a question", description = "Publishes it. Also edits an existing answer. The asker is "
            + "notified the first time")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Answered"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PostMapping("/{questionId}/answer")
    public AdminQuestionResponse answer(@PathVariable String questionId, @Valid @RequestBody AnswerQuestionRequest request) {
        return service.answer(questionId, request);
    }

    @Operation(summary = "Reject a question", description = "Hides it, also when it was answered. The asker sees the reason")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rejected"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PostMapping("/{questionId}/reject")
    public AdminQuestionResponse reject(@PathVariable String questionId, @Valid @RequestBody RejectQuestionRequest request) {
        return service.reject(questionId, request);
    }

    @Operation(summary = "Delete a question")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @DeleteMapping("/{questionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String questionId) {
        service.delete(questionId);
    }
}
