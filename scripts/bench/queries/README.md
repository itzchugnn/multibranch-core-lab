# SQL Benchmark Queries (`Q1`–`Q4`)

Place individual parameterized T-SQL benchmark files here in Phase 2/3:

- `q1_revenue.sql` — Multi-branch revenue & package count by date range.
- `q2_peak_hours.sql` — Check-in density by hour of day for a branch over the last 90 days.
- `q3_expiring_members.sql` — Members nearing expiration or low remaining sessions by branch.
- `q4_deep_pagination_offset.sql` — Baseline deep pagination (`OFFSET 500000 FETCH NEXT 50 ROWS ONLY`).
- `q4_deep_pagination_keyset.sql` — Optimized Keyset/Cursor pagination on the same filter & page depth.
