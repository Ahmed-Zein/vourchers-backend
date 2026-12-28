package com.custiva.hub.shared.infrastructure;

import java.sql.SQLException;

import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.support.SQLExceptionSubclassTranslator;
import org.springframework.jdbc.support.SQLExceptionTranslator;
import org.springframework.stereotype.Component;

/** The SQLite driver gives no SQL state, so Spring cannot tell a broken constraint from any other failure. */
@Component
class SqliteErrors implements SQLExceptionTranslator {

	private static final int BUSY = 5;

	private static final int LOCKED = 6;

	private static final int CONSTRAINT = 19;

	private final SQLExceptionTranslator fallback = new SQLExceptionSubclassTranslator();

	@Override
	public DataAccessException translate(String task, String sql, SQLException ex) {
		// The low byte is the primary result code, the rest is detail.
		return switch (ex.getErrorCode() & 0xff) {
			case CONSTRAINT -> new DataIntegrityViolationException(task, ex);
			case BUSY, LOCKED -> new CannotAcquireLockException(task, ex);
			default -> fallback.translate(task, sql, ex);
		};
	}

}
