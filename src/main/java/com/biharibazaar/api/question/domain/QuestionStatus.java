package com.biharibazaar.api.question.domain;

public enum QuestionStatus {
    /** Waiting for an answer; only the asker sees it. */
    PENDING,
    /** Answered and public. */
    ANSWERED,
    /** Not published (spam, off topic, personal data). */
    REJECTED
}
