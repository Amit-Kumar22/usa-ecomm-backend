/**
 * Pre-orders: selling a variant with no stock, then allocating stock to those orders when it arrives.
 * Works by wrapping the inventory's availability and reservation services, so checkout and payment are unchanged.
 */
package com.biharibazaar.api.preorder;
