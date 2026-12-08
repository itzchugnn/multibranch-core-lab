package com.lab.core.seeder;

import com.microsoft.sqlserver.jdbc.ISQLServerBulkData;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Base streaming adapter for {@link com.microsoft.sqlserver.jdbc.SQLServerBulkCopy}.
 * Implementations generate rows on demand without buffering millions of objects in heap memory.
 */
public abstract class AbstractBulkDataStream implements ISQLServerBulkData {

  private final List<ColumnDef> columns;
  private final Set<Integer> ordinals;

  protected AbstractBulkDataStream(List<ColumnDef> columns) {
    this.columns = List.copyOf(columns);
    Set<Integer> ordinalSet = new LinkedHashSet<>();
    for (int i = 1; i <= columns.size(); i++) {
      ordinalSet.add(i);
    }
    this.ordinals = Collections.unmodifiableSet(ordinalSet);
  }

  public List<ColumnDef> columns() {
    return columns;
  }

  @Override
  public Set<Integer> getColumnOrdinals() {
    return ordinals;
  }

  @Override
  public String getColumnName(int column) {
    return columns.get(column - 1).name();
  }

  @Override
  public int getColumnType(int column) {
    return columns.get(column - 1).sqlType();
  }

  @Override
  public int getPrecision(int column) {
    return columns.get(column - 1).precision();
  }

  @Override
  public int getScale(int column) {
    return columns.get(column - 1).scale();
  }

  /** Metadata for one SQL Server bulk-copy column. */
  public record ColumnDef(String name, int sqlType, int precision, int scale) {
    public static ColumnDef of(String name, int sqlType) {
      return new ColumnDef(name, sqlType, 0, 0);
    }

    public static ColumnDef sized(String name, int sqlType, int precision) {
      return new ColumnDef(name, sqlType, precision, 0);
    }

    public static ColumnDef decimal(String name, int sqlType, int precision, int scale) {
      return new ColumnDef(name, sqlType, precision, scale);
    }

    public static ColumnDef date(String name) {
      return new ColumnDef(name, java.sql.Types.VARCHAR, 10, 0);
    }

    public static ColumnDef datetime2(String name, int scale) {
      int precision = scale == 0 ? 19 : 20 + scale;
      return new ColumnDef(name, java.sql.Types.VARCHAR, precision, 0);
    }
  }
}
