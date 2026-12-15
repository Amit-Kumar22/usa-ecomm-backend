package com.biharibazaar.api.issue.service;

import com.biharibazaar.api.issue.domain.OrderIssue;
import com.biharibazaar.api.issue.domain.OrderIssuePhoto;
import com.biharibazaar.api.issue.dto.IssueResponse;
import com.biharibazaar.api.issue.repository.OrderIssuePhotoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class IssueViews {

    private final OrderIssuePhotoRepository photoRepository;

    public IssueResponse issue(OrderIssue issue) {
        return issues(List.of(issue)).getFirst();
    }

    public List<IssueResponse> issues(List<OrderIssue> issues) {
        Map<Long, List<String>> photos = issues.isEmpty() ? Map.of()
                : photoRepository.findByIssueIdInOrderByIdAsc(issues.stream().map(OrderIssue::getId).toList()).stream()
                .collect(Collectors.groupingBy(OrderIssuePhoto::getIssueId,
                        Collectors.mapping(OrderIssuePhoto::getPublicId, Collectors.toList())));
        return issues.stream().map(issue -> new IssueResponse(issue.getPublicId(), issue.getType(),
                issue.getDescription(), issue.getStatus(),
                issue.getItems().stream().map(item -> new IssueResponse.Item(item.getOrderItem().getVariantPublicId(),
                        item.getOrderItem().getSku(), item.getOrderItem().getProductName(),
                        item.getOrderItem().getVariantName(), item.getQuantity(),
                        item.getExchangeVariantPublicId() == null ? null : new IssueResponse.Exchange(
                                item.getExchangeVariantPublicId(), item.getExchangeSku(), item.getExchangeVariantName())))
                        .toList(),
                photos.getOrDefault(issue.getId(), List.of()), issue.getResolutionNote(), issue.getDecidedAt(),
                issue.getCreatedAt())).toList();
    }
}
