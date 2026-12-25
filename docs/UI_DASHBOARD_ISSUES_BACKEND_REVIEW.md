# ERM dashboard issues: backend findings for UI team

## Backend changes made

- Category field responses now sort by `fieldOrder` with null orders last and field ID as a stable tie-breaker. This applies to both the category list and category detail responses.
- Dropdown options for category fields are now fetched in one batch query per table instead of one query per distinct dropdown field. This removes avoidable query fan-out when loading field metadata.

## Risk status and `UNKNOWN`

The overview API maps `risk_status` to `DRAFT`, `SUBMITTED`, `UNDER_REVIEW`, `APPROVED`, or `REJECTED`. The existing risk update endpoint persists rejection as `REJECT`, so the overview now normalizes both `REJECT` and `REJECTED` to a `REJECTED` bucket. Other values, including blank/null, remain `UNKNOWN`. The risk model stores status as free text and creation accepts caller-supplied values, so any remaining unknown values need to be checked against their raw values before adding more mappings.

Please keep the `REJECTED` and `UNKNOWN` buckets visible (or label `UNKNOWN` as “Other / Unmapped”). If unknown counts remain, provide the raw `risk_status` values and desired mappings. The separate rating-wise lifecycle chart uses `OPEN`, `IN_PROGRESS`, and `CLOSED`; its `UNKNOWN` bucket may include approval statuses because approval and treatment lifecycle are separate concepts.

## Risk Title column position

The backend returns each category field's configured `fieldOrder`; that value controls the ordering. The supplied response excerpt was truncated before the Risk Title field, so its configured order cannot be confirmed from the sample. Please check the full response:

- If Risk Title has `fieldOrder: 1` but renders in column 8, the UI should sort visible columns by `fieldOrder` and exclude internal fields such as `systemFieldName: "id"` from the displayed grid.
- If Risk Title has `fieldOrder: 8` (or another unintended value), update that category's field configuration/order in Category Management. The backend now returns the configured order deterministically; it should not hard-code a Risk Identification-specific order for every organization.

## Page load speed

The UI currently starts dropdown, dynamic-field, maturity, seven paged data-list, and summary requests during dashboard initialization. The backend optimization above reduces field-option metadata query count. No current QA/live timings were collected, so the 30+ second load cannot yet be attributed to one endpoint or assigned solely to backend/UI.

For `/dashboard/overview`, the backend also removes a redundant `DISTINCT` from its scoped-risk CTE and logs any individual overview SQL query taking at least one second (query name, duration, and row count only). The three index definitions in `database/migration/V017_Dashboard_Overview_Query_Indexes.sql` were confirmed present in QA. Read-only `EXPLAIN` checks selected existing `risk_id` indexes for assessment/review lookups, and there was no matching sample row for the period-evaluation lookup, so a runtime speedup has not been established. Keep the indexes, but verify using representative QA load timings before claiming improvement.

Please capture a browser Network waterfall for one slow page load and share the slowest request URLs, duration/TTFB, response sizes, and status codes. If individual requests have high TTFB, backend logs and query plans should be checked for those exact endpoints. If each request is quick but the page remains slow, review UI request fan-out and render work. Avoid hiding or serializing the requests without measuring their dependency and impact.

## Message to share with UI developer

Hi team,

I reviewed the backend response and made two metadata fixes: category fields now return in deterministic `fieldOrder`, and dropdown options are fetched in a batch to reduce metadata API query overhead.

For the Risk Title column, please verify that the grid sorts visible columns by the returned `fieldOrder` and does not render internal fields such as `systemFieldName: "id"`. If the full API response gives Risk Title an incorrect `fieldOrder`, please send that field object and we will correct the category configuration rather than hard-code a global order.

The overview now maps the existing persisted rejection value `REJECT` to a `REJECTED` bucket. Any remaining `riskByStatus.UNKNOWN` count comes from values outside `DRAFT`, `SUBMITTED`, `UNDER_REVIEW`, `APPROVED`, and `REJECTED`; please keep “Unknown / Other” visible and share the remaining raw values so we can normalize them safely. The rating-wise chart uses treatment lifecycle (`OPEN`, `IN_PROGRESS`, `CLOSED`); approval statuses should not be interpreted as lifecycle statuses.

The dashboard initializes several requests in parallel. I have reduced category dropdown lookups, but need a Network waterfall from the slow page load to identify which API is consuming the time. Please share each slow request's URL, duration/TTFB, and response size; then we can target the remaining backend query or UI render bottleneck. For the UI, keep the combined overview request for the initial visible dashboard, defer below-the-fold panels until needed, and retain pagination/small page sizes for tables. Please avoid requesting legacy summary/data endpoints in parallel when the combined response already provides the same data.

Thanks.
