/**
 * Audit log of changes made by staff. A Hibernate listener records every insert, update and delete of an
 * entity marked {@link com.biharibazaar.api.audit.AuditTrail} while a staff member is signed in, with the
 * changed fields before and after, in the same transaction as the change.
 */
package com.biharibazaar.api.audit;
