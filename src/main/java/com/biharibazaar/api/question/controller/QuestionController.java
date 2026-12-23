package com.biharibazaar.api.question.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.question.dto.AskQuestionRequest;
import com.biharibazaar.api.question.dto.MyQuestionResponse;
import com.biharibazaar.api.question.dto.PublicQuestionResponse;
import com.biharibazaar.api.question.service.QuestionService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Product questions", description = "Shoppers ask, the store answers. Answered questions are public.")
@RestController
@Validated
@RequiredArgsConstructor
public class QuestionController {

    private final QuestionService service;

    @Operation(summary = "Answered questions of a product", description = "Newest answer first. Public")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A page of questions"),
            @ApiResponse(responseCode = "404", description = "Product not found")
    })
    @GetMapping(ApiPaths.PUBLIC + "/catalog/products/{slug}/questions")
    public PageResponse<PublicQuestionResponse> answered(@PathVariable String slug,
                                                         @RequestParam(defaultValue = "0") @Min(0) int page,
                                                         @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return service.answered(slug, page, size);
    }

    @Operation(summary = "Ask a question about a product", description = "Signed-in customers. It shows on the product "
            + "page once the store answers it; the asker is notified. Up to 10 questions a day")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Asked; status PENDING"),
            @ApiResponse(responseCode = "400", description = "Question shorter than 10 or longer than 500 characters"),
            @ApiResponse(responseCode = "401", description = "Not signed in"),
            @ApiResponse(responseCode = "404", description = "Product not found"),
            @ApiResponse(responseCode = "422", description = "Daily limit reached")
    })
    @PostMapping(ApiPaths.V1 + "/me/questions")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.CREATED)
    public MyQuestionResponse ask(@Valid @RequestBody AskQuestionRequest request) {
        return service.ask(CurrentUser.publicId(), request);
    }

    @Operation(summary = "My questions", description = "Every status, newest first")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A page of questions"),
            @ApiResponse(responseCode = "401", description = "Not signed in")
    })
    @GetMapping(ApiPaths.V1 + "/me/questions")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<MyQuestionResponse> mine(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                 @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.mine(CurrentUser.publicId(), page, size);
    }

    @Operation(summary = "Delete my question")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "401", description = "Not signed in"),
            @ApiResponse(responseCode = "404", description = "Not your question")
    })
    @DeleteMapping(ApiPaths.V1 + "/me/questions/{questionId}")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String questionId) {
        service.delete(CurrentUser.publicId(), questionId);
    }
}
