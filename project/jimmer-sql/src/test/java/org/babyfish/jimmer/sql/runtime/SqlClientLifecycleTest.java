package org.babyfish.jimmer.sql.runtime;

import org.babyfish.jimmer.View;
import org.babyfish.jimmer.sql.JSqlClient;
import org.babyfish.jimmer.sql.dialect.H2Dialect;
import org.babyfish.jimmer.sql.fetcher.DtoMetadata;
import org.babyfish.jimmer.sql.model.ld.BoolKeyFile;
import org.babyfish.jimmer.sql.model.ld.BoolKeyFileFetcher;
import org.babyfish.jimmer.sql.model.ld.BoolKeyFileTable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;

public class SqlClientLifecycleTest {

    @Test
    public void testFiltersClientCanBeCollected() throws Exception {
        testDerivedClients(
                client -> client.filters(cfg -> cfg.setBehavior(BoolKeyFile.class, LogicalDeletedBehavior.IGNORED)),
                Arrays.asList(1L, 2L)
        );
    }

    @Test
    public void testCachesClientCanBeCollected() throws Exception {
        testDerivedClients(client -> client.caches(cfg -> cfg.disableAll()), Collections.singletonList(1L));
    }

    @Test
    public void testExecutorClientCanBeCollected() throws Exception {
        Executor executor = Executor.log(DefaultExecutor.INSTANCE);
        testDerivedClients(client -> client.executor(executor), Collections.singletonList(1L));
    }

    @Test
    public void testClientWithoutSlaveCanBeCollected() throws Exception {
        testDerivedClients(JSqlClientImplementor::disableSlaveConnectionManager, Collections.singletonList(1L));
    }

    private static void testDerivedClients(
            UnaryOperator<JSqlClientImplementor> derive,
            List<Long> expectedIds
    ) throws Exception {
        try (Connection con = DriverManager.getConnection("jdbc:h2:mem:client_lifecycle")) {
            try (Statement stmt = con.createStatement()) {
                stmt.execute("create table BOOL_KEY_FILE(ID bigint primary key, PATH varchar(50), NAME varchar(50), DELETED boolean)");
                stmt.execute("insert into BOOL_KEY_FILE values (1, '/active', 'active', false), (2, '/deleted', 'deleted', true)");
            }
            ConnectionManager connectionManager = ConnectionManager.singleConnectionManager(con);
            JSqlClientImplementor base = (JSqlClientImplementor) JSqlClient.newBuilder()
                    .setDialect(new H2Dialect())
                    .setConnectionManager(connectionManager)
                    .setSlaveConnectionManager(connectionManager)
                    .build();
            List<WeakReference<JSqlClientImplementor>> references = useDerivedClients(base, derive, expectedIds);
            for (int attempt = 0; attempt < 20 && liveCount(references) != 0; attempt++) {
                System.gc();
                Thread.sleep(50);
            }
            Assertions.assertEquals(0, liveCount(references), "Temporary SQL clients retained after GC");
            // Keep the base client alive and verify its configuration was not changed.
            query(base, Collections.singletonList(1L));
        }
    }

    private static List<WeakReference<JSqlClientImplementor>> useDerivedClients(
            JSqlClientImplementor base,
            UnaryOperator<JSqlClientImplementor> derive,
            List<Long> expectedIds
    ) {
        List<WeakReference<JSqlClientImplementor>> references = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            JSqlClientImplementor client = derive.apply(base);
            Assertions.assertNotSame(base, client);
            query(client, expectedIds);
            references.add(new WeakReference<>(client));
        }
        return references;
    }

    private static void query(JSqlClientImplementor client, List<Long> expectedIds) {
        BoolKeyFileTable table = BoolKeyFileTable.$;
        // Exercise property, entity type, and DTO reader caches.
        Assertions.assertEquals(expectedIds, client.createQuery(table).orderBy(table.id()).select(table.id()).execute());
        List<BoolKeyFile> entities = client.createQuery(table).orderBy(table.id()).select(table).execute();
        List<FileView> views = client.createQuery(table).orderBy(table.id()).select(table.fetch(FileView.class)).execute();
        Assertions.assertEquals(expectedIds.size(), entities.size());
        Assertions.assertEquals(expectedIds.size(), views.size());
        for (int i = 0; i < expectedIds.size(); i++) {
            Assertions.assertEquals(expectedIds.get(i).longValue(), entities.get(i).id());
            Assertions.assertEquals(entities.get(i), views.get(i).toEntity());
        }
    }

    private static long liveCount(List<WeakReference<JSqlClientImplementor>> references) {
        return references.stream().filter(ref -> ref.get() != null).count();
    }

    public static class FileView implements View<BoolKeyFile> {

        public static final DtoMetadata<BoolKeyFile, FileView> METADATA =
                new DtoMetadata<>(FileView.class, BoolKeyFileFetcher.$.allScalarFields(), FileView::new);

        private final BoolKeyFile file;

        public FileView(BoolKeyFile file) {
            this.file = file;
        }

        @Override
        public BoolKeyFile toEntity() {
            return file;
        }
    }
}
