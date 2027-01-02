package org.babyfish.jimmer.sql.db.jdbc

import org.babyfish.jimmer.sql.db.DbCloseable
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.db.DbException
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DbResultSetMetaData
import org.babyfish.jimmer.sql.db.DbStatement
import org.babyfish.jimmer.sql.db.DbTransaction
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.DbValueReader
import org.babyfish.jimmer.sql.db.DbValueWriter
import org.babyfish.jimmer.sql.db.SqlCommand
import java.math.BigDecimal
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Statement
import java.sql.Types
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.Date
import javax.sql.DataSource

private fun sqlFailure(message: String, ex: SQLException): DbException =
    DbException("$message: ${ex.message}", ex)

fun SQLException.asDbException(): DbException = DbException(message ?: "Database error", this)

open class JdbcDbConnection(val connection: Connection) : DbConnection {
    override fun createStatement(): DbStatement = try {
        JdbcDbStatement(connection.createStatement())
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot create JDBC statement", ex)
    }

    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement = try {
        val flags = if (generatedKeys) Statement.RETURN_GENERATED_KEYS else Statement.NO_GENERATED_KEYS
        JdbcDbPreparedStatement(connection.prepareStatement(sql, flags))
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot prepare JDBC statement for SQL: $sql", ex)
    }

    override fun commit() = try {
        connection.commit()
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot commit JDBC transaction", ex)
    }

    override fun rollback() = try {
        connection.rollback()
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot rollback JDBC transaction", ex)
    }

    override fun setAutoCommit(autoCommit: Boolean) = try {
        connection.autoCommit = autoCommit
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot set JDBC autoCommit=$autoCommit", ex)
    }

    override fun getAutoCommit(): Boolean = try {
        connection.autoCommit
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot read JDBC autoCommit", ex)
    }

    override fun isClosed(): Boolean = connection.isClosed

    override fun close() {
        try {
            connection.close()
        } catch (ex: SQLException) {
            throw sqlFailure("Cannot close JDBC connection", ex)
        }
    }
}

private open class JdbcDbStatement(val statement: Statement) : DbStatement {
    override fun execute(sql: String): Boolean = try {
        statement.execute(sql)
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot execute JDBC SQL: $sql", ex)
    }

    override fun executeUpdate(sql: String): Int = try {
        statement.executeUpdate(sql)
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot execute JDBC update: $sql", ex)
    }

    override fun setFetchSize(fetchSize: Int) {
        try {
            statement.fetchSize = fetchSize
        } catch (ex: SQLException) {
            throw sqlFailure("Cannot set JDBC fetch size $fetchSize", ex)
        }
    }

    override fun close() {
        try {
            statement.close()
        } catch (ex: SQLException) {
            throw sqlFailure("Cannot close JDBC statement", ex)
        }
    }
}

private class JdbcDbPreparedStatement(
    val preparedStatement: PreparedStatement
) : JdbcDbStatement(preparedStatement), DbPreparedStatement {

    override fun bind(index: Int, value: Any?, type: DbType?) {
        try {
            if (value == null) {
                preparedStatement.setNull(index, toJdbcType(type))
                return
            }
            when (type) {
                DbType.BOOLEAN -> preparedStatement.setBoolean(index, value as Boolean)
                DbType.BYTE -> preparedStatement.setByte(index, (value as Number).toByte())
                DbType.SHORT -> preparedStatement.setShort(index, (value as Number).toShort())
                DbType.INT -> preparedStatement.setInt(index, (value as Number).toInt())
                DbType.LONG -> preparedStatement.setLong(index, (value as Number).toLong())
                DbType.FLOAT -> preparedStatement.setFloat(index, (value as Number).toFloat())
                DbType.DOUBLE -> preparedStatement.setDouble(index, (value as Number).toDouble())
                DbType.DECIMAL -> preparedStatement.setBigDecimal(index, asBigDecimal(value))
                DbType.DATE -> preparedStatement.setDate(index, asSqlDate(value))
                DbType.TIME -> preparedStatement.setTime(index, asSqlTime(value))
                DbType.TIMESTAMP -> preparedStatement.setTimestamp(index, asSqlTimestamp(value))
                DbType.DATE_TIME -> preparedStatement.setObject(index, value)
                DbType.OFFSET_TIME -> preparedStatement.setObject(index, value)
                DbType.OFFSET_DATE_TIME -> preparedStatement.setObject(index, value)
                DbType.ZONED_DATE_TIME -> preparedStatement.setObject(index, value)
                DbType.UUID -> preparedStatement.setObject(index, value)
                DbType.JSON -> preparedStatement.setString(index, value.toString())
                DbType.BYTES -> preparedStatement.setBytes(index, value as ByteArray)
                DbType.STRING -> preparedStatement.setString(index, value.toString())
                else -> preparedStatement.setObject(index, value)
            }
        } catch (ex: SQLException) {
            throw sqlFailure("Cannot bind JDBC parameter #$index with type $type", ex)
        } catch (ex: ClassCastException) {
            throw DbException(
                "Cannot bind JDBC parameter #$index: value `$value` does not match type $type",
                ex
            )
        }
    }

    override fun addBatch() = try {
        preparedStatement.addBatch()
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot add JDBC batch", ex)
    }

    override fun clearParameters() = try {
        preparedStatement.clearParameters()
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot clear JDBC parameters", ex)
    }

    override fun executeQuery(): DbResultSet = try {
        JdbcDbResultSet(preparedStatement.executeQuery())
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot execute JDBC query", ex)
    }

    override fun executeUpdate(): Int = try {
        preparedStatement.executeUpdate()
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot execute JDBC prepared update", ex)
    }

    override fun executeBatch(): List<Int> = try {
        preparedStatement.executeBatch().toList()
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot execute JDBC batch", ex)
    }

    override fun getGeneratedKeys(): DbResultSet = try {
        JdbcDbResultSet(preparedStatement.generatedKeys)
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot read JDBC generated keys", ex)
    }
}

private class JdbcDbResultSet(val resultSet: ResultSet) : DbResultSet {
    private var lastWasNull: Boolean = false

    override fun next(): Boolean = try {
        resultSet.next()
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot advance JDBC result set", ex)
    }

    override fun get(index: Int): Any? = try {
        val value = resultSet.getObject(index)
        lastWasNull = value == null
        value
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot read JDBC column #$index", ex)
    }

    override fun get(name: String): Any? = try {
        val value = resultSet.getObject(name)
        lastWasNull = value == null
        value
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot read JDBC column `$name`", ex)
    }

    override fun wasNull(): Boolean = lastWasNull

    override fun getMetaData(): DbResultSetMetaData = try {
        JdbcDbResultSetMetaData(resultSet.metaData)
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot read JDBC result set metadata", ex)
    }

    override fun close() {
        try {
            resultSet.close()
        } catch (ex: SQLException) {
            throw sqlFailure("Cannot close JDBC result set", ex)
        }
    }
}

private class JdbcDbResultSetMetaData(
    private val metadata: java.sql.ResultSetMetaData
) : DbResultSetMetaData {
    override fun getColumnCount(): Int = try {
        metadata.columnCount
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot read JDBC column count", ex)
    }

    override fun getColumnLabel(index: Int): String = try {
        metadata.getColumnLabel(index)
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot read JDBC column label #$index", ex)
    }

    override fun getColumnType(index: Int): DbType = try {
        fromJdbcType(metadata.getColumnType(index))
    } catch (ex: SQLException) {
        throw sqlFailure("Cannot read JDBC column type #$index", ex)
    }
}

class JdbcDbExecutor : org.babyfish.jimmer.sql.db.DefaultDbExecutor()

class JdbcConnectionProvider(
    private val connectionSupplier: () -> Connection
) : DbConnectionProvider {
    override fun openConnection(): DbConnection = JdbcDbConnection(connectionSupplier())

    companion object {
        fun of(dataSource: DataSource): JdbcConnectionProvider =
            JdbcConnectionProvider { dataSource.connection }
    }
}

class JdbcDbTransaction(
    override val connection: DbConnection
) : DbTransaction {
    override fun commit() = connection.commit()
    override fun rollback() = connection.rollback()
    override fun close() = connection.close()
}

object JdbcDbValueReader : DbValueReader {
    override fun read(resultSet: DbResultSet, index: Int, type: DbType?): Any? = resultSet.get(index)
    override fun read(resultSet: DbResultSet, name: String, type: DbType?): Any? = resultSet.get(name)
}

object JdbcDbValueWriter : DbValueWriter {
    override fun write(statement: DbPreparedStatement, index: Int, value: Any?, type: DbType?) {
        statement.bind(index, value, type)
    }
}

private fun toJdbcType(type: DbType?): Int = when (type) {
    DbType.BOOLEAN -> Types.BOOLEAN
    DbType.BYTE -> Types.TINYINT
    DbType.SHORT -> Types.SMALLINT
    DbType.INT -> Types.INTEGER
    DbType.LONG -> Types.BIGINT
    DbType.FLOAT -> Types.REAL
    DbType.DOUBLE -> Types.DOUBLE
    DbType.DECIMAL -> Types.DECIMAL
    DbType.STRING -> Types.VARCHAR
    DbType.BYTES -> Types.VARBINARY
    DbType.DATE -> Types.DATE
    DbType.TIME -> Types.TIME
    DbType.TIMESTAMP -> Types.TIMESTAMP
    DbType.DATE_TIME -> Types.TIMESTAMP
    DbType.OFFSET_TIME -> Types.TIME_WITH_TIMEZONE
    DbType.OFFSET_DATE_TIME -> Types.TIMESTAMP_WITH_TIMEZONE
    DbType.ZONED_DATE_TIME -> Types.TIMESTAMP_WITH_TIMEZONE
    DbType.UUID -> Types.OTHER
    DbType.JSON -> Types.VARCHAR
    DbType.OTHER, null -> Types.OTHER
}

private fun fromJdbcType(type: Int): DbType = when (type) {
    Types.BOOLEAN, Types.BIT -> DbType.BOOLEAN
    Types.TINYINT -> DbType.BYTE
    Types.SMALLINT -> DbType.SHORT
    Types.INTEGER -> DbType.INT
    Types.BIGINT -> DbType.LONG
    Types.REAL, Types.FLOAT -> DbType.FLOAT
    Types.DOUBLE -> DbType.DOUBLE
    Types.DECIMAL, Types.NUMERIC -> DbType.DECIMAL
    Types.CHAR, Types.VARCHAR, Types.LONGVARCHAR, Types.NCHAR, Types.NVARCHAR, Types.LONGNVARCHAR -> DbType.STRING
    Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY -> DbType.BYTES
    Types.DATE -> DbType.DATE
    Types.TIME -> DbType.TIME
    Types.TIMESTAMP -> DbType.TIMESTAMP
    Types.TIME_WITH_TIMEZONE -> DbType.OFFSET_TIME
    Types.TIMESTAMP_WITH_TIMEZONE -> DbType.OFFSET_DATE_TIME
    else -> DbType.OTHER
}

private fun asBigDecimal(value: Any): BigDecimal = when (value) {
    is BigDecimal -> value
    is Number -> BigDecimal(value.toString())
    else -> BigDecimal(value.toString())
}

private fun asSqlDate(value: Any): java.sql.Date = when (value) {
    is java.sql.Date -> value
    is LocalDate -> java.sql.Date.valueOf(value)
    is Date -> java.sql.Date(value.time)
    else -> java.sql.Date.valueOf(value.toString())
}

private fun asSqlTime(value: Any): java.sql.Time = when (value) {
    is java.sql.Time -> value
    is LocalTime -> java.sql.Time.valueOf(value)
    is Date -> java.sql.Time(value.time)
    else -> java.sql.Time.valueOf(value.toString())
}

private fun asSqlTimestamp(value: Any): java.sql.Timestamp = when (value) {
    is java.sql.Timestamp -> value
    is LocalDateTime -> java.sql.Timestamp.valueOf(value)
    is OffsetDateTime -> java.sql.Timestamp.from(value.toInstant())
    is ZonedDateTime -> java.sql.Timestamp.from(value.toInstant())
    is java.util.Date -> java.sql.Timestamp(value.time)
    else -> java.sql.Timestamp.valueOf(value.toString())
}
