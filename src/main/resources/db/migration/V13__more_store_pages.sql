-- Phase 15: FAQ, size guide, returns and exchanges and contact pages.

ALTER TABLE static_pages DROP CHECK ck_static_pages_slug;
ALTER TABLE static_pages
    ADD CONSTRAINT ck_static_pages_slug CHECK (slug IN
        ('about', 'shipping-policy', 'refund-policy', 'privacy-policy', 'terms', 'faq', 'size-guide',
         'returns-and-exchanges', 'contact'));
