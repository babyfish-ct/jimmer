package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.table.TableEx

class AssociationTableImpl<SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>>(
    statement: AbstractMutableStatementImpl,
    associationType: AssociationType
) : TableImpl<Association<SE, TE>>(
    statement,
    associationType,
    null,
    -1,
    false,
    null,
    null,
    JoinType.INNER,
    false
), TableEx<Association<SE, TE>>, org.babyfish.jimmer.sql.ast.table.AssociationTable<SE, ST, TE, TT>
