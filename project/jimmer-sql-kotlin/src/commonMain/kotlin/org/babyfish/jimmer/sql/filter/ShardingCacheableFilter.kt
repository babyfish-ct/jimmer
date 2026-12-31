package org.babyfish.jimmer.sql.filter

import org.babyfish.jimmer.sql.ast.table.Props

interface ShardingCacheableFilter<P : Props> : CacheableFilter<P>, ShardingFilter<P>
