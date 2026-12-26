package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Where an AI-suggested value came from. LABEL and PHOTO values were read; NOTES came from the admin's
 * text; ESTIMATE is a guess the admin must confirm.
 */
@Schema(name = "DraftFieldSource", description = "LABEL: read from a pack label or clothing tag. PHOTO: seen in a "
        + "photo. NOTES: taken from the admin's notes. ESTIMATE: a guess; confirm it")
public enum DraftFieldSource {
    LABEL, PHOTO, NOTES, ESTIMATE
}
