-- =============================================================================
-- Migration: V21__payment_refund_required_and_expired_statuses.sql
-- Description: Allows two payment statuses written by PaymentService:
--   REFUND_REQUIRED - money was captured but the order was cancelled, expired or already paid
--   EXPIRED         - payment window elapsed (previously rejected by the constraint)
-- =============================================================================

ALTER TABLE payments DROP CONSTRAINT IF EXISTS chk_payments_status;
ALTER TABLE payments ADD CONSTRAINT chk_payments_status CHECK (status IN (
    'INITIATED', 'PENDING_PROVIDER', 'AUTHORIZED', 'CAPTURED', 'FAILED', 'CANCELLED', 'EXPIRED', 'REFUND_REQUIRED', 'REFUNDED'
));
