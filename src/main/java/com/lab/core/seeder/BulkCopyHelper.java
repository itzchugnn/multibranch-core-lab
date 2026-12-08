package com.lab.core.seeder;

import com.microsoft.sqlserver.jdbc.SQLServerBulkCopy;
import com.microsoft.sqlserver.jdbc.SQLServerBulkCopyOptions;
import com.microsoft.sqlserver.jdbc.SQLServerConnection;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Reusable wrapper around {@link SQLServerBulkCopy} with consistent performance options. */
final class BulkCopyHelper {

  private static final Logger LOG = LoggerFactory.getLogger(BulkCopyHelper.class);

  private BulkCopyHelper() {}

  static void write(
      SQLServerConnection connection,
      String tableName,
      AbstractBulkDataStream stream,
      int batchSize,
      boolean keepIdentity)
      throws SQLException {
    long startNanos = System.nanoTime();
    SQLServerBulkCopyOptions options = new SQLServerBulkCopyOptions();
    options.setKeepIdentity(keepIdentity);
    options.setTableLock(true);
    options.setCheckConstraints(false);
    options.setBatchSize(batchSize);
    options.setBulkCopyTimeout(600);

    try (SQLServerBulkCopy bulkCopy = new SQLServerBulkCopy(connection)) {
      bulkCopy.setBulkCopyOptions(options);
      bulkCopy.setDestinationTableName(tableName);
      for (AbstractBulkDataStream.ColumnDef col : stream.columns()) {
        bulkCopy.addColumnMapping(col.name(), col.name());
      }
      bulkCopy.writeToServer(stream);
    }
    long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
    LOG.info("[seed] Bulk-loaded {} in {} ms", tableName, elapsedMs);
  }
}
