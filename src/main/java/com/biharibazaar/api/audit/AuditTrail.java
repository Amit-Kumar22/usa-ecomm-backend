package com.biharibazaar.api.audit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Changes to this entity made by staff are written to the audit log.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditTrail {

    /**
     * Fields never written to the log, in addition to the usual bookkeeping fields. Their change is
     * still recorded, with the values masked.
     */
    String[] masked() default {};
}
