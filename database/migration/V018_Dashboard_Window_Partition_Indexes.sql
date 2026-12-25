-- Dashboard overview window-function partition indexes (V018)
--
-- EXPLAIN showed that V017's idx_assessment_dashboard_latest
-- (organization_id, company_id, risk_id, ...) was not chosen for the
-- risk-partitioned assessment/review reads. These indexes prioritize the
-- organization and risk keys used by those reads. The window ORDER BY uses
-- COALESCE(date, DATE(created_at)); verify the execution plan after applying
-- the indexes rather than assuming that they eliminate its sort.
--
-- These indexes are additive and do not replace V017.
--
-- Apply once per database, like V017. Check INFORMATION_SCHEMA.STATISTICS first
-- if any of these indexes may already have been created manually.

ALTER TABLE risk_assessment
    ADD INDEX idx_ra_window_partition
        (organization_id, risk_id, deleted, last_evaluation_date, created_at, id);

ALTER TABLE risk_reviews
    ADD INDEX idx_rr_window_partition
        (organization_id, risk_id, deleted, last_evaluation_date, created_at, id);

-- Approval table: the DRAFT-visibility correlated subquery uses
-- (approver_id, deleted, organization_id).  idx_approval_approver_status_due_deleted
-- already covers approver_id; this lighter covering index avoids a secondary
-- lookup when the query short-circuits after finding the first matching row.
ALTER TABLE approval
    ADD INDEX idx_approval_draft_visibility
        (organization_id, approver_id, deleted, source_module(32), source_record_id(40));
