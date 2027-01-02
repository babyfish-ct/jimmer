package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx

interface TableExProxy<E, T : Table<E>> : TableProxy<E>, TableEx<E>
