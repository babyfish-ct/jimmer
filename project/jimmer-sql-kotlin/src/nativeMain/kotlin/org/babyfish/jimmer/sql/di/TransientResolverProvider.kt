package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.sql.TransientResolver

interface TransientResolverProvider : StrategyProvider<TransientResolver<*, *>>
