package com.lubyshev.shoppinglist;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Реализация Db поверх JDBC SQLite — для проверки хранилища в обычной JVM. */
public class JdbcDb implements Db {

    private final Connection conn;

    public JdbcDb(Connection conn) {
        this.conn = conn;
    }

    private static void bind(PreparedStatement ps, Object[] args) throws SQLException {
        if (args == null) {
            return;
        }
        for (int i = 0; i < args.length; i++) {
            ps.setObject(i + 1, args[i]);
        }
    }

    @Override
    public long insert(String table, Map<String, Object> values) {
        List<String> cols = new ArrayList<String>(values.keySet());
        StringBuilder sb = new StringBuilder("INSERT INTO " + table + " (");
        for (int i = 0; i < cols.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(cols.get(i));
        }
        sb.append(") VALUES (");
        for (int i = 0; i < cols.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append("?");
        }
        sb.append(")");
        try {
            PreparedStatement ps = conn.prepareStatement(sb.toString(), Statement.RETURN_GENERATED_KEYS);
            try {
                int i = 1;
                for (String c : cols) {
                    Object v = values.get(c);
                    if (v == null) {
                        ps.setNull(i++, Types.NULL);
                    } else {
                        ps.setObject(i++, v);
                    }
                }
                ps.executeUpdate();
                ResultSet keys = ps.getGeneratedKeys();
                try {
                    if (keys.next()) {
                        return keys.getLong(1);
                    }
                } finally {
                    keys.close();
                }
                return -1L;
            } finally {
                ps.close();
            }
        } catch (SQLException e) {
            throw new RuntimeException("insert " + table, e);
        }
    }

    @Override
    public int update(String table, Map<String, Object> values, String whereClause, Object[] args) {
        List<String> cols = new ArrayList<String>(values.keySet());
        StringBuilder sb = new StringBuilder("UPDATE " + table + " SET ");
        for (int i = 0; i < cols.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(cols.get(i)).append(" = ?");
        }
        if (whereClause != null && !whereClause.isEmpty()) {
            sb.append(" WHERE ").append(whereClause);
        }
        try {
            PreparedStatement ps = conn.prepareStatement(sb.toString());
            try {
                int i = 1;
                for (String c : cols) {
                    Object v = values.get(c);
                    if (v == null) {
                        ps.setNull(i++, Types.NULL);
                    } else {
                        ps.setObject(i++, v);
                    }
                }
                if (args != null) {
                    for (int j = 0; j < args.length; j++) {
                        ps.setObject(cols.size() + 1 + j, args[j]);
                    }
                }
                return ps.executeUpdate();
            } finally {
                ps.close();
            }
        } catch (SQLException e) {
            throw new RuntimeException("update " + table, e);
        }
    }

    @Override
    public int delete(String table, String whereClause, Object[] args) {
        String sql = "DELETE FROM " + table;
        if (whereClause != null && !whereClause.isEmpty()) {
            sql += " WHERE " + whereClause;
        }
        try {
            PreparedStatement ps = conn.prepareStatement(sql);
            try {
                bind(ps, args);
                return ps.executeUpdate();
            } finally {
                ps.close();
            }
        } catch (SQLException e) {
            throw new RuntimeException("delete " + table, e);
        }
    }

    @Override
    public List<Map<String, Object>> query(String sql, Object[] args) {
        try {
            PreparedStatement ps = conn.prepareStatement(sql);
            try {
                bind(ps, args);
                ResultSet rs = ps.executeQuery();
                try {
                    ResultSetMetaData md = rs.getMetaData();
                    List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<String, Object>();
                        for (int i = 1; i <= md.getColumnCount(); i++) {
                            Object v = rs.getObject(i);
                            if (v instanceof Integer) {
                                v = Long.valueOf(((Integer) v).longValue());
                            }
                            row.put(md.getColumnLabel(i), v);
                        }
                        out.add(row);
                    }
                    return out;
                } finally {
                    rs.close();
                }
            } finally {
                ps.close();
            }
        } catch (SQLException e) {
            throw new RuntimeException("query " + sql, e);
        }
    }

    @Override
    public void exec(String sql) {
        try {
            Statement st = conn.createStatement();
            try {
                st.execute(sql);
            } finally {
                st.close();
            }
        } catch (SQLException e) {
            throw new RuntimeException("exec " + sql, e);
        }
    }

    @Override
    public void begin() {
        try {
            conn.setAutoCommit(false);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void commit() {
        try {
            conn.commit();
            conn.setAutoCommit(true);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void rollback() {
        try {
            conn.rollback();
            conn.setAutoCommit(true);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void close() {
        try {
            conn.close();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }
}
