# Engineering Trade-Offs Log

> Captures concrete technical trade-offs made across LAB 1 for architectural review and interviews.

1. **Spring JDBC (`JdbcClient`) vs Spring Data JPA:** Chosen pure Spring JDBC to maintain 1-to-1 visibility into T-SQL locking hints (`UPDLOCK`, `ROWLOCK`), execution plans, and Keyset Pagination without Hibernate proxy/cache side effects.
2. **RCSI (`READ_COMMITTED_SNAPSHOT ON`) vs Default SQL Server `READ COMMITTED`:** Enabled RCSI so analytical reads (`Q1`–`Q4`) do not acquire shared locks that block check-in/booking writes, while hot write transactions opt into explicit row update locks.
3. **Explicit `version INT` vs SQL Server `ROWVERSION`:** Chosen `INT` for transparent debugging, clean JSON/JDBC assertions in tests, and portability without binary byte-array conversions.
4. **Java `SQLServerBulkCopy` vs Python + `bcp`:** Chosen in-repo Java BulkCopy to keep a single runtime toolchain and stream ~4.8M deterministic rows directly into SQL Server without multi-GB intermediate CSV files.
