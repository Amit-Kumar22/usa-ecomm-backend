package com.biharibazaar.api.issue.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.domain.IssueStatus;
import com.biharibazaar.api.issue.dto.AdminIssueResponse;
import com.biharibazaar.api.issue.dto.IssueRefundRequest;

public interface AdminIssueService {

    /**
     * @param status null for all, newest first; otherwise oldest first
     */
    PageResponse<AdminIssueResponse> list(IssueStatus status, int page, int size);

    AdminIssueResponse get(String issuePublicId);

    PhotoFile photo(String issuePublicId, String photoPublicId);

    AdminIssueResponse refund(String staffId, String issuePublicId, IssueRefundRequest request);

    /**
     * Holds stock for the reported items and gives the warehouse a replacement parcel to pick.
     */
    AdminIssueResponse reship(String staffId, String issuePublicId, String note);

    AdminIssueResponse reject(String staffId, String issuePublicId, String note);
}
