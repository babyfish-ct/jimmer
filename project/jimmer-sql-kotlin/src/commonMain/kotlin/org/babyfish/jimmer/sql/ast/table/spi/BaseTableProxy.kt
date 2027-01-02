package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.ast.table.BaseTable

interface BaseTableProxy {

    fun __unwrap(): BaseTable
}
