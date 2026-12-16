package com.dsg.nexusmod.certificado.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import com.dsg.nexusmod.osgi.DataAccessException;
import com.dsg.nexusmod.osgi.UnitOfWork;

/**
 * UnitOfWork em SQLite em memória para testes.
 */
public class TestUnitOfWork implements UnitOfWork, AutoCloseable {

	private final Connection connection;

	public TestUnitOfWork() {
		try {
			this.connection = DriverManager.getConnection("jdbc:sqlite::memory:");
		} catch (SQLException e) {
			throw new IllegalStateException("Não foi possível abrir SQLite em memória", e);
		}
	}

	@Override
	public void begin() {
		try {
			connection.setAutoCommit(false);
		} catch (SQLException e) {
			throw new DataAccessException("Erro ao iniciar transação", e);
		}
	}

	@Override
	public void commit() {
		try {
			connection.commit();
			connection.setAutoCommit(true);
		} catch (SQLException e) {
			throw new DataAccessException("Erro ao confirmar transação", e);
		}
	}

	@Override
	public void rollback() {
		try {
			connection.rollback();
			connection.setAutoCommit(true);
		} catch (SQLException e) {
			throw new DataAccessException("Erro ao reverter transação", e);
		}
	}

	@Override
	public int update(String sql, Object... params) {
		try (PreparedStatement stmt = connection.prepareStatement(sql)) {
			vincular(stmt, params);
			return stmt.executeUpdate();
		} catch (SQLException e) {
			throw new DataAccessException("Erro ao executar update", e);
		}
	}

	@Override
	public <T> List<T> queryRows(String sql, RowMapper<T> mapper, Object... params) {
		try (PreparedStatement stmt = connection.prepareStatement(sql)) {
			vincular(stmt, params);
			try (ResultSet rs = stmt.executeQuery()) {
				List<T> result = new ArrayList<>();
				while (rs.next()) {
					result.add(mapper.map(new Reader(rs)));
				}
				return result;
			}
		} catch (SQLException e) {
			throw new DataAccessException("Erro ao executar consulta", e);
		}
	}

	private static void vincular(PreparedStatement stmt, Object... params) throws SQLException {
		if (params == null) {
			return;
		}
		for (int i = 0; i < params.length; i++) {
			stmt.setObject(i + 1, params[i]);
		}
	}

	@Override
	public void close() {
		try {
			connection.close();
		} catch (SQLException e) {
			// ignora no teste
		}
	}

	private static final class Reader implements RowReader {
		private final ResultSet rs;

		private Reader(ResultSet rs) {
			this.rs = rs;
		}

		@Override
		public String string(String column) {
			try {
				return rs.getString(column);
			} catch (SQLException e) {
				throw new DataAccessException("Erro ao ler " + column, e);
			}
		}

		@Override
		public Long longValue(String column) {
			try {
				long value = rs.getLong(column);
				return rs.wasNull() ? null : value;
			} catch (SQLException e) {
				throw new DataAccessException("Erro ao ler " + column, e);
			}
		}

		@Override
		public boolean isNull(String column) {
			try {
				rs.getObject(column);
				return rs.wasNull();
			} catch (SQLException e) {
				throw new DataAccessException("Erro ao ler " + column, e);
			}
		}
	}
}
