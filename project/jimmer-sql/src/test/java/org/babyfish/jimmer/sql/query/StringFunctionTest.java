package org.babyfish.jimmer.sql.query;

import org.babyfish.jimmer.meta.ImmutableProp;
import org.babyfish.jimmer.sql.JSqlClient;
import org.babyfish.jimmer.sql.ast.query.TypedRootQuery;
import org.babyfish.jimmer.sql.ast.tuple.Tuple2;
import org.babyfish.jimmer.sql.ast.tuple.Tuple4;
import org.babyfish.jimmer.sql.common.AbstractQueryTest;
import org.babyfish.jimmer.sql.common.NativeDatabases;
import org.babyfish.jimmer.sql.dialect.H2Dialect;
import org.babyfish.jimmer.sql.dialect.MySqlDialect;
import org.babyfish.jimmer.sql.dialect.OracleDialect;
import org.babyfish.jimmer.sql.dialect.PostgresDialect;
import org.babyfish.jimmer.sql.dialect.SQLiteDialect;
import org.babyfish.jimmer.sql.model.BookStoreTable;
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose;
import org.babyfish.jimmer.sql.runtime.Executor;
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.util.Collections;

public class StringFunctionTest extends AbstractQueryTest {

    private static final String POSITION_ROWS =
            "[{\"_1\":3,\"_2\":6,\"_3\":0,\"_4\":0}]";

    private static final String LEFT_RIGHT_ROWS =
            "[{\"_1\":\"MAN\",\"_2\":\"ING\"}]";

    @Test
    public void testPositionByH2() {
        executeAndExpect(
                positionQuery(getSqlClient(it -> it.setDialect(new H2Dialect()))),
                ctx -> {
                    ctx.sql(
                            "select locate(?, tb_1_.NAME), " +
                                    "locate(?, tb_1_.NAME, ?), " +
                                    "locate(?, tb_1_.NAME, ?), " +
                                    "locate(?, tb_1_.NAME, ?) " +
                                    "from BOOK_STORE tb_1_ where tb_1_.NAME = ?"
                    ).variables("NN", "N", 5, "M", 2, "G", 8, "MANNING");
                    ctx.rows(POSITION_ROWS);
                }
        );
    }

    @Test
    public void testPositionBySQLite() {
        jdbc(NativeDatabases.SQLITE_DATA_SOURCE, false, con -> initDatabase(con, "database-sqlite.sql"));
        String positionFromStart =
                "case when ? > length(tb_1_.NAME) then 0 " +
                        "when instr(substr(tb_1_.NAME, ?), ?) = 0 then 0 " +
                        "else instr(substr(tb_1_.NAME, ?), ?) + ? - 1 end";
        executeAndExpect(
                NativeDatabases.SQLITE_DATA_SOURCE,
                positionQuery(getSqlClient(it -> it.setDialect(new SQLiteDialect()))),
                ctx -> {
                    ctx.sql(
                            "select instr(tb_1_.NAME, ?), " +
                                    positionFromStart + ", " +
                                    positionFromStart + ", " +
                                    positionFromStart + " " +
                                    "from BOOK_STORE tb_1_ where tb_1_.NAME = ?"
                    );
                    ctx.rows(POSITION_ROWS);
                }
        );
    }

    @Test
    public void testPositionByMySql() {
        NativeDatabases.assumeNativeDatabase();
        executeAndExpect(
                NativeDatabases.MYSQL_DATA_SOURCE,
                positionQuery(getSqlClient(it -> it.setDialect(new MySqlDialect()))),
                ctx -> {
                    ctx.sql(
                            "select position(? in tb_1_.NAME), " +
                                    "locate(?, tb_1_.NAME, ?), " +
                                    "locate(?, tb_1_.NAME, ?), " +
                                    "locate(?, tb_1_.NAME, ?) " +
                                    "from BOOK_STORE tb_1_ where tb_1_.NAME = ?"
                    );
                    ctx.rows(POSITION_ROWS);
                }
        );
    }

    @Test
    public void testPositionByPostgres() {
        NativeDatabases.assumeNativeDatabase();
        String positionFromStart =
                "case when ? > length(tb_1_.NAME) then 0 " +
                        "when strpos(substring(tb_1_.NAME from ?), ?) = 0 then 0 " +
                        "else strpos(substring(tb_1_.NAME from ?), ?) + ? - 1 end";
        executeAndExpect(
                NativeDatabases.POSTGRES_DATA_SOURCE,
                positionQuery(getSqlClient(it -> it.setDialect(new PostgresDialect()))),
                ctx -> {
                    ctx.sql(
                            "select position(? in tb_1_.NAME), " +
                                    positionFromStart + ", " +
                                    positionFromStart + ", " +
                                    positionFromStart + " " +
                                    "from BOOK_STORE tb_1_ where tb_1_.NAME = ?"
                    );
                    ctx.rows(POSITION_ROWS);
                }
        );
    }

    @Test
    public void testLeftAndRightByH2() {
        executeAndExpect(
                leftRightQuery(getSqlClient(it -> it.setDialect(new H2Dialect()))),
                ctx -> {
                    ctx.sql(
                            "select left(tb_1_.NAME, ?), right(tb_1_.NAME, ?) " +
                                    "from BOOK_STORE tb_1_ where tb_1_.NAME = ?"
                    );
                    ctx.rows(LEFT_RIGHT_ROWS);
                }
        );
    }

    @Test
    public void testLeftAndRightBySQLite() {
        jdbc(NativeDatabases.SQLITE_DATA_SOURCE, false, con -> initDatabase(con, "database-sqlite.sql"));
        executeAndExpect(
                NativeDatabases.SQLITE_DATA_SOURCE,
                leftRightQuery(getSqlClient(it -> it.setDialect(new SQLiteDialect()))),
                ctx -> {
                    ctx.sql(CASE_LEFT_RIGHT_SQL);
                    ctx.rows(LEFT_RIGHT_ROWS);
                }
        );
    }

    @Test
    public void testLeftAndRightByOracle() {
        executeAndExpect(
                leftRightQuery(sqlOnlyOracleClient()),
                ctx -> {
                    ctx.sql(CASE_LEFT_RIGHT_SQL);
                }
        );
    }

    private static final String CASE_LEFT_RIGHT_SQL =
            "select case when ? <= 0 then '' " +
                    "when ? >= length(tb_1_.NAME) then tb_1_.NAME " +
                    "else substr(tb_1_.NAME, 1, ?) end, " +
                    "case when ? <= 0 then '' " +
                    "when ? >= length(tb_1_.NAME) then tb_1_.NAME " +
                    "else substr(tb_1_.NAME, -?) end " +
                    "from BOOK_STORE tb_1_ where tb_1_.NAME = ?";

    private static TypedRootQuery<Tuple4<Integer, Integer, Integer, Integer>> positionQuery(JSqlClient sqlClient) {
        BookStoreTable table = BookStoreTable.$;
        return sqlClient
                .createQuery(table)
                .where(table.name().eq("MANNING"))
                .select(
                        table.name().position("NN"),
                        table.name().position("N", 5),
                        table.name().position("M", 2),
                        table.name().position("G", 8)
                );
    }

    private static TypedRootQuery<Tuple2<String, String>> leftRightQuery(JSqlClient sqlClient) {
        BookStoreTable table = BookStoreTable.$;
        return sqlClient
                .createQuery(table)
                .where(table.name().eq("MANNING"))
                .select(
                        table.name().left(3),
                        table.name().right(3)
                );
    }

    private JSqlClient sqlOnlyOracleClient() {
        return getSqlClient(it -> {
            it.setDialect(new OracleDialect());
            it.setExecutor(new Executor() {
                @Override
                @SuppressWarnings("unchecked")
                public <R> R execute(@NotNull Args<R> args) {
                    getExecutions().add(Execution.simple(args.sql, args.purpose, args.variables));
                    return (R) Collections.emptyList();
                }

                @Override
                public BatchContext executeBatch(
                        @NotNull Connection con,
                        @NotNull String sql,
                        @Nullable ImmutableProp generatedIdProp,
                        @NotNull ExecutionPurpose purpose,
                        @NotNull JSqlClientImplementor sqlClient,
                        boolean constraintViolationTranslatable
                ) {
                    throw new AssertionError("Batch execution is not expected");
                }
            });
        });
    }
}
