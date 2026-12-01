package com.biharibazaar.api.issue.service;

import com.biharibazaar.api.issue.dto.CreateIssueRequest;
import com.biharibazaar.api.issue.dto.IssuePhotoResponse;
import com.biharibazaar.api.issue.dto.IssueResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Reports by the signed-in customer about their own orders.
 */
public interface IssueService {

    IssuePhotoResponse uploadPhoto(String userPublicId, String orderPublicId, MultipartFile file);

    PhotoFile photo(String userPublicId, String orderPublicId, String photoPublicId);

    IssueResponse create(String userPublicId, String orderPublicId, CreateIssueRequest request);

    List<IssueResponse> list(String userPublicId, String orderPublicId);
}
