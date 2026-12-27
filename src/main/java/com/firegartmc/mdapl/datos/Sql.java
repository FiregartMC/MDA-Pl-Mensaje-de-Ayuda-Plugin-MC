package com.firegartmc.mdapl.datos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Atajos de JDBC. Los valores van siempre como parámetros, nunca dentro del texto SQL. */
public final class Sql {

    @FunctionalInterface
    public interface Lector<T> {
        T leer(ResultSet fila) throws SQLException;
    }

    private Sql() {
    }

    /** Devuelve el número de filas afectadas. */
    public static int ejecutar(Connection conexion, String sql, Object... valores) throws SQLException {
        try (PreparedStatement sentencia = preparar(conexion, sql, valores)) {
            sentencia.execute();
            return Math.max(0, sentencia.getUpdateCount());
        }
    }

    public static <T> List<T> listar(Connection conexion, String sql, Lector<T> lector, Object... valores)
        throws SQLException {
        try (PreparedStatement sentencia = preparar(conexion, sql, valores);
             ResultSet filas = sentencia.executeQuery()) {
            List<T> resultado = new ArrayList<>();
            while (filas.next()) {
                resultado.add(lector.leer(filas));
            }
            return resultado;
        }
    }

    /** Primera fila. El lector no debe devolver null. */
    public static <T> Optional<T> uno(Connection conexion, String sql, Lector<T> lector, Object... valores)
        throws SQLException {
        List<T> filas = listar(conexion, sql, lector, valores);
        return filas.isEmpty() ? Optional.empty() : Optional.of(filas.getFirst());
    }

    public static int contar(Connection conexion, String sql, Object... valores) throws SQLException {
        return uno(conexion, sql, fila -> fila.getInt(1), valores).orElse(0);
    }

    private static PreparedStatement preparar(Connection conexion, String sql, Object... valores)
        throws SQLException {
        PreparedStatement sentencia = conexion.prepareStatement(sql);
        try {
            for (int i = 0; i < valores.length; i++) {
                sentencia.setObject(i + 1, valores[i]);
            }
            return sentencia;
        } catch (SQLException error) {
            sentencia.close();
            throw error;
        }
    }
}
