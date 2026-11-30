package org.babyfish.jimmer.sql.mutation.inheritance.joinedtable;

import org.babyfish.jimmer.sql.ast.mutation.SaveMode;
import org.babyfish.jimmer.sql.common.AbstractMutationTest;
import org.babyfish.jimmer.sql.dialect.H2Dialect;
import org.babyfish.jimmer.sql.exception.SaveException;
import org.babyfish.jimmer.sql.meta.impl.IdentityIdGenerator;
import org.babyfish.jimmer.sql.model.inheritance.joinedtable.Organization;
import org.babyfish.jimmer.sql.model.inheritance.joinedtable.OrganizationDraft;
import org.babyfish.jimmer.sql.model.inheritance.joinedtable.inverse.PassportDraft;
import org.babyfish.jimmer.sql.model.inheritance.joinedtable.inverse.PassportProps;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

public class JoinedInheritanceConstraintViolationTest extends AbstractMutationTest {

    @Test
    public void childNotNullViolation() {
        jdbc(con -> {
            RuntimeException ex = assertThrows(RuntimeException.class, () ->
                    getSqlClient().saveCommand(invalidOrganization(300L))
                            .setMode(SaveMode.INSERT_ONLY).execute(con)
            );
            assertSqlState(ex, "23502");
            assertEquals(3, getExecutions().size());
            assertEquals("select ID from JOINED_ORGANIZATION where ID = ?", getExecutions().get(2).getSql());
        });
    }

    @Test
    public void childNotNullViolationInBatch() {
        jdbc(con -> {
            RuntimeException ex = assertThrows(RuntimeException.class, () ->
                    getSqlClient().saveEntitiesCommand(Arrays.asList(
                            invalidOrganization(300L), invalidOrganization(301L)
                    )).setMode(SaveMode.INSERT_ONLY).execute(con)
            );
            assertSqlState(ex, "23502");
        });
    }

    @Test
    public void childNotNullViolationWithUnreliableBatchCounts() {
        jdbc(con -> {
            RuntimeException ex = assertThrows(RuntimeException.class, () ->
                    getSqlClient(it -> it.setDialect(new H2Dialect() {
                        @Override
                        public boolean isBatchUpdateExceptionUnreliable() {
                            return true;
                        }
                    })).saveEntitiesCommand(Arrays.asList(
                            invalidOrganization(300L), invalidOrganization(301L)
                    )).setMode(SaveMode.INSERT_ONLY).execute(con)
            );
            assertSqlState(ex, "23502");
        });
    }

    @Test
    public void childForeignKeyViolation() {
        jdbc(con -> assertThrows(SaveException.IllegalTargetId.class, () ->
                getSqlClient().saveCommand(PassportDraft.$.produce(draft -> {
                    draft.setId(300L);
                    draft.setName("Invalid citizen");
                    draft.setCitizenId(99999L);
                })).setMode(SaveMode.INSERT_ONLY).execute(con)
        ));
    }

    @Test
    public void childUniqueViolationIdentifiesTheConflictingProperty() {
        jdbc(con -> {
            SaveException.NotUnique ex = assertThrows(SaveException.NotUnique.class, () ->
                    getSqlClient().saveCommand(PassportDraft.$.produce(draft -> {
                        draft.setId(300L);
                        draft.setName("Duplicate citizen");
                        draft.setCitizenId(700L);
                    })).setKeyProps(PassportProps.CITIZEN)
                            .setMode(SaveMode.INSERT_ONLY).execute(con)
            );
            assertTrue(ex.isMatched(PassportProps.CITIZEN));
        });
    }

    @Test
    public void childForeignKeyViolationOnUpdate() {
        jdbc(con -> assertThrows(SaveException.IllegalTargetId.class, () ->
                getSqlClient().saveCommand(PassportDraft.$.produce(draft -> {
                    draft.setId(701L);
                    draft.setCitizenId(99999L);
                })).setMode(SaveMode.UPDATE_ONLY).execute(con)
        ));
    }

    @Test
    public void childNotNullViolationWithGeneratedId() {
        jdbc(con -> {
            RuntimeException ex = assertThrows(RuntimeException.class, () ->
                    getSqlClient(it -> it.setIdGenerator(IdentityIdGenerator.INSTANCE))
                            .saveCommand(OrganizationDraft.$.produce(draft ->
                            draft.setName("Missing tax code")
                    )).setMode(SaveMode.INSERT_ONLY).execute(con)
            );
            assertSqlState(ex, "23502");
        });
    }

    @Test
    public void rootIdConflictWithSameSubtype() {
        assertIdConflict(200L);
    }

    @Test
    public void rootIdConflictWithDifferentSubtype() {
        assertIdConflict(201L);
    }

    private void assertIdConflict(long id) {
        jdbc(con -> assertThrows(SaveException.NotUnique.class, () ->
                getSqlClient().saveCommand(OrganizationDraft.$.produce(draft -> {
                    draft.setId(id);
                    draft.setName("Duplicate");
                    draft.setTaxCode("NEW-CODE");
                })).setMode(SaveMode.INSERT_ONLY).execute(con)
        ));
    }

    private static Organization invalidOrganization(long id) {
        return OrganizationDraft.$.produce(draft -> {
            draft.setId(id);
            draft.setName("Missing tax code");
        });
    }

    private static void assertSqlState(Throwable ex, String sqlState) {
        assertFalse(ex instanceof SaveException.NotUnique, ex.toString());
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException) {
                assertEquals(sqlState, ((SQLException) cause).getSQLState());
                return;
            }
        }
        fail("Missing original SQL exception", ex);
    }
}
