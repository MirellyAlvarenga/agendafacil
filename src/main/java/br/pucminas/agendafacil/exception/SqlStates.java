package br.pucminas.agendafacil.exception;

import java.sql.SQLException;

/** Utilitário para identificar erros específicos do PostgreSQL pela cadeia de causas. */
public final class SqlStates {

	/** Violação de exclusion constraint (usada pela RN04 no banco). */
	public static final String EXCLUSION_VIOLATION = "23P01";

	private SqlStates() {
	}

	public static String de(Throwable ex) {
		for (Throwable t = ex; t != null; t = t.getCause()) {
			if (t instanceof SQLException sql && sql.getSQLState() != null) {
				return sql.getSQLState();
			}
		}
		return null;
	}

	public static boolean isConflitoDeHorario(Throwable ex) {
		return EXCLUSION_VIOLATION.equals(de(ex));
	}

}
