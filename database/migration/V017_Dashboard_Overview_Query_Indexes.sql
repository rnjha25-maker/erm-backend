-- Additive MySQL 8 indexes for the combined dashboard overview.
-- Apply through the normal migration process before deploying the backend change.
-- The overview uses these keys to find each risk's assessments/reviews and the latest
-- completed treatment/control period evaluation without repeatedly scanning history.

ALTER TABLE risk_assessment
    ADD INDEX idx_assessment_dashboard_latest
        (organization_id, company_id, risk_id, deleted, last_evaluation_date, created_at, id);

ALTER TABLE risk_reviews
    ADD INDEX idx_reviews_dashboard_latest
        (organization_id, company_id, risk_id, deleted, last_evaluation_date, created_at, id);

ALTER TABLE period_evaluation
    ADD INDEX idx_period_dashboard_latest_source
        (organization_id, company_id, module, source_id, state, period_end, effective_date, id);
