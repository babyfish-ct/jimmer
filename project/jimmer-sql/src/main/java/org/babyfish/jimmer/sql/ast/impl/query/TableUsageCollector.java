package org.babyfish.jimmer.sql.ast.impl.query;

import org.babyfish.jimmer.meta.ImmutableProp;
import org.babyfish.jimmer.meta.ImmutableType;
import org.babyfish.jimmer.sql.ast.Selection;
import org.babyfish.jimmer.sql.ast.impl.AstContext;
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor;
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner;
import org.babyfish.jimmer.sql.ast.impl.table.RealTable;
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor;
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor;
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies;
import org.babyfish.jimmer.sql.ast.table.Table;
import org.babyfish.jimmer.sql.fetcher.Fetcher;
import org.babyfish.jimmer.sql.fetcher.Field;
import org.babyfish.jimmer.sql.meta.EmbeddedColumns;
import org.babyfish.jimmer.sql.meta.JoinTemplate;
import org.babyfish.jimmer.sql.meta.Storage;
import org.babyfish.jimmer.sql.runtime.TableUsedState;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class TableUsageCollector extends TableUsageVisitor {

    @Nullable
    private Set<BaseTableOwner> propagatingBaseTableOwners;

    private final List<RealTable> rootTables = new ArrayList<>();

    private final Map<RealTable, TableUsedState> tableStateMap = new IdentityHashMap<>(1);

    @Nullable
    private Map<TableImplementor<?>, Set<ImmutableType>> joinedTypeBranchTableRequirements;

    private final BaseQueryExportUsages.Builder baseQueryExportUsagesBuilder =
            new BaseQueryExportUsages.Builder();

    public TableUsageCollector(AstContext ctx) {
        super(ctx);
    }

    public TableUsageCollector(AstContext ctx, QueryAnalysis queryAnalysis) {
        super(ctx, queryAnalysis);
    }

    public TableUsages toTableUsages() {
        return new TableUsages(rootTables, tableStateMap);
    }

    public BaseQueryExportUsages toBaseQueryExportUsages() {
        return baseQueryExportUsagesBuilder.build();
    }

    public JoinedTypeBranchTableUsages toJoinedTypeBranchTableUsages() {
        Map<TableImplementor<?>, Set<ImmutableType>> requirements = joinedTypeBranchTableRequirements;
        return requirements != null ?
                new JoinedTypeBranchTableUsages(requirements) :
                JoinedTypeBranchTableUsages.EMPTY;
    }

    /**
     * Mutation statements are rendered without query analysis, so the additional
     * JOINED-inheritance stage tables required by joined (non-root) tables are
     * exported to the AST context, where the renderer can find them.
     * The stage tables of the mutation root table are rendered by the mutation itself.
     */
    public void applyJoinedTypeStageTablesTo(AstContext astContext) {
        Map<TableImplementor<?>, Set<ImmutableType>> requirements = joinedTypeBranchTableRequirements;
        if (requirements == null) {
            return;
        }
        for (Map.Entry<TableImplementor<?>, Set<ImmutableType>> e : requirements.entrySet()) {
            if (e.getKey().getParent() != null) {
                for (ImmutableType stageType : e.getValue()) {
                    astContext.useJoinedTypeStageTable(e.getKey(), stageType);
                }
            }
        }
    }

    public boolean isJoinedTypeBranchTableRequired(TableImplementor<?> table) {
        Map<TableImplementor<?>, Set<ImmutableType>> requirements = joinedTypeBranchTableRequirements;
        return requirements != null && requirements.containsKey(table);
    }

    @Override
    public void visitTableReference(RealTable table, @Nullable ImmutableProp prop, boolean rawId) {
        collectJoinedTypeBranchTableRequirement(table, prop);
        collectJoinedTypeBranchJoinSourceRequirement(table);
        super.visitTableReference(table, prop, rawId);
    }

    @Override
    protected void addRootTable(RealTable table) {
        rootTables.add(table);
    }

    @Override
    protected void useTableId(RealTable table) {
        tableStateMap.putIfAbsent(table, TableUsedState.ID_ONLY);
    }

    @Override
    protected void useTable(RealTable table) {
        tableStateMap.put(table, TableUsedState.USED);
    }

    @Override
    public void visitTableFetcherField(RealTable table, Field field) {
        collectJoinedTypeBranchTableRequirement(table, field.getProp());
        BaseTableOwner baseTableOwner = table.getBaseTableOwner();
        if (baseTableOwner == null) {
            super.visitTableFetcherField(table, field);
            return;
        }
        ImmutableProp prop = field.getProp();
        Storage storage = prop.getStorage(getAstContext().getSqlClient().getMetadataStrategy());
        if (storage instanceof EmbeddedColumns && field.getChildFetcher() != null) {
            use(table);
            baseQueryExportUsagesBuilder.requireTableColumns(
                    canonicalTableOwner(baseTableOwner),
                    table,
                    prop,
                    embeddedColumnNames((EmbeddedColumns) storage, field.getChildFetcher())
            );
            useResolvedBaseTable(baseTableOwner);
            return;
        }
        baseQueryExportUsagesBuilder.requireTableReference(canonicalTableOwner(baseTableOwner), table, prop, false);
        useResolvedBaseTable(baseTableOwner);
    }

    @Override
    protected void visitBaseTableReference(
            BaseTableOwner baseTableOwner,
            RealTable table,
            @Nullable ImmutableProp prop,
            boolean rawId
    ) {
        if (prop == null) {
            baseQueryExportUsagesBuilder.requireFullRowExport(canonicalTableOwner(baseTableOwner));
        } else {
            baseQueryExportUsagesBuilder.requireTableReference(canonicalTableOwner(baseTableOwner), table, prop, rawId);
        }
        Selection<?> selection = baseTableOwner.getBaseTable()
                .getQuery().getSelections().get(baseTableOwner.getIndex());
        if (selection instanceof Table<?> && BaseTableOwner.of((Table<?>) selection) != null) {
            BaseTableImplementor baseTable = getAstContext().resolveBaseTable(baseTableOwner.getBaseTable());
            Table<?> selectedTable = (Table<?>) baseTable.getSelections().get(baseTableOwner.getIndex());
            RealTable selectedRealTable = realTableForAnalysis(TableProxies.resolve(selectedTable, getAstContext()));
            if (propagatingBaseTableOwners == null) {
                propagatingBaseTableOwners = new HashSet<>();
            }
            if (!propagatingBaseTableOwners.add(baseTableOwner)) {
                return;
            }
            try {
                baseTableOwner.visitOwnerStatementChain(getAstContext(), () -> {
                    TableImplementor<?> sourceTable = TableProxies.resolve((Table<?>) selection, getAstContext());
                    propagateBaseTableReference(table, selectedRealTable, sourceTable, prop, rawId);
                });
            } finally {
                propagatingBaseTableOwners.remove(baseTableOwner);
            }
        }
    }

    private void propagateBaseTableReference(
            RealTable table,
            RealTable selectedTable,
            TableImplementor<?> sourceTable,
            @Nullable ImmutableProp prop,
            boolean rawId
    ) {
        if (table == selectedTable) {
            visitTableReference(realTableForAnalysis(sourceTable), prop, rawId);
            return;
        }
        for (RealTable child = table; child != null; child = child.getParent()) {
            if (child.getParent() != selectedTable || !(child.getTableLikeImplementor() instanceof TableImplementor<?>)) {
                continue;
            }
            TableImplementor<?> childTable = (TableImplementor<?>) child.getTableLikeImplementor();
            ImmutableProp joinProp = childTable.getJoinProp();
            if (joinProp != null && !(joinProp.getSqlTemplate() instanceof JoinTemplate)) {
                ImmutableProp sourceProp = childTable.isInverse() || joinProp.isMiddleTableDefinition() ?
                        sourceTable.getImmutableType().getIdProp() : joinProp;
                visitTableReference(realTableForAnalysis(sourceTable), sourceProp, false);
            }
            return;
        }
    }

    @Override
    public void visitBaseTableExpression(BaseTableOwner baseTableOwner) {
        baseQueryExportUsagesBuilder.requireExpressionExport(canonicalTableOwner(baseTableOwner));
        useResolvedBaseTable(baseTableOwner);
    }

    protected final TableUsedState getTableUsedState(RealTable table) {
        TableUsedState state = tableStateMap.get(table);
        return state != null ? state : TableUsedState.NONE;
    }

    private void collectJoinedTypeBranchTableRequirement(RealTable table, @Nullable ImmutableProp prop) {
        TableLikeImplementor<?> implementor = table.getTableLikeImplementor();
        if (implementor instanceof TableImplementor<?>) {
            TableImplementor<?> tableImplementor = (TableImplementor<?>) implementor;
            ImmutableType stageType = tableImplementor.joinedTypeAdditionalTableType(prop);
            if (stageType != null) {
                joinedTypeBranchTableRequirements()
                        .computeIfAbsent(tableImplementor, it -> new LinkedHashSet<>())
                        .add(stageType);
            }
        }
    }

    // A JOINED-inheritance foreign key can live in a physical stage other
    // than the source path's main table. A join that reads the source FK
    // column directly must therefore require the stage that owns that column.
    // The exclusions below mirror the plain-column join conditions of
    // RealTableImpl.renderJoin: skip inverse, middle-table and SQL-template joins,
    // which never read a raw parent foreign key column.
    private void collectJoinedTypeBranchJoinSourceRequirement(RealTable table) {
        for (RealTable current = table; current != null; current = current.getParent()) {
            TableLikeImplementor<?> implementor = current.getTableLikeImplementor();
            if (!(implementor instanceof TableImplementor<?>)) {
                return;
            }
            TableImplementor<?> tableImplementor = (TableImplementor<?>) implementor;
            ImmutableProp joinProp = tableImplementor.getJoinProp();
            if (joinProp == null ||
                    tableImplementor.isInverse() ||
                    joinProp.isMiddleTableDefinition() ||
                    joinProp.getSqlTemplate() instanceof JoinTemplate) {
                continue;
            }
            RealTable parent = current.getParent();
            if (parent != null) {
                collectJoinedTypeBranchTableRequirement(parent, joinProp);
            }
        }
    }

    private Map<TableImplementor<?>, Set<ImmutableType>> joinedTypeBranchTableRequirements() {
        Map<TableImplementor<?>, Set<ImmutableType>> requirements = joinedTypeBranchTableRequirements;
        if (requirements == null) {
            requirements = joinedTypeBranchTableRequirements = new IdentityHashMap<>();
        }
        return requirements;
    }

    private BaseTableOwner canonicalTableOwner(BaseTableOwner baseTableOwner) {
        BaseTableOwner canonicalOwner = getAstContext().resolveBaseTableOwner(baseTableOwner);
        baseQueryExportUsagesBuilder.registerCanonicalOwner(baseTableOwner, canonicalOwner);
        return canonicalOwner;
    }

    private void useResolvedBaseTable(BaseTableOwner baseTableOwner) {
        BaseTableImplementor baseTable = getAstContext().resolveBaseTable(baseTableOwner.getBaseTable());
        if (baseTable != null) {
            use(realTable(baseTable));
        }
    }

    private static Collection<String> embeddedColumnNames(EmbeddedColumns columns, Fetcher<?> fetcher) {
        List<String> columnNames = new ArrayList<>();
        collectEmbeddedColumnNames(columns, fetcher, "", columnNames);
        return columnNames;
    }

    private static void collectEmbeddedColumnNames(
            EmbeddedColumns columns,
            Fetcher<?> fetcher,
            String path,
            List<String> columnNames
    ) {
        for (Field field : fetcher.getFieldMap().values()) {
            String propName = field.getProp().getName();
            String childPath = path.isEmpty() ? propName : path + '.' + propName;
            Fetcher<?> childFetcher = field.getChildFetcher();
            if (childFetcher == null) {
                EmbeddedColumns.Partial partial = columns.partial(childPath);
                int size = partial.size();
                for (int i = 0; i < size; i++) {
                    columnNames.add(partial.name(i));
                }
            } else {
                collectEmbeddedColumnNames(columns, childFetcher, childPath, columnNames);
            }
        }
    }
}
