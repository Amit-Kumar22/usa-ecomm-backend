package com.biharibazaar.api.issue.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "IssuePhoto")
public record IssuePhotoResponse(@Schema(description = "Send it in photoIds when reporting the issue") String photoId) {
}
